// fIPTV: Ersatz für @netlify/blobs auf Cloudflare D1 (gleiche Schnittstelle, soweit der
// Sync-Server sie nutzt: get, getWithMetadata, setJSON (inkl. onlyIfNew/onlyIfMatch),
// delete, list). Große Werte werden in Teilen gespeichert (D1-Zeilen max. 2 MB).
"use strict";

const PART_SIZE = 600_000; // Zeichen je Teil – auch bei Umlauten sicher unter der D1-Grenze von 2 MB je Wert

function db() {
  const env = globalThis.__FIPTV_ENV;
  if (!env || !env.DB) throw new Error("D1-Datenbank (DB) ist nicht verbunden");
  return env.DB;
}

function newEtag() {
  return `"${crypto.randomUUID().replace(/-/g, "")}"`;
}

function split(text) {
  const parts = [];
  for (let i = 0; i < text.length; i += PART_SIZE) parts.push(text.slice(i, i + PART_SIZE));
  return parts.length ? parts : [""];
}

async function readValue(store, key) {
  // Eine einzige Abfrage: ein Lesen darf nie den neuen Kopf mit alten Teilen mischen, während ein anderes Gerät speichert.
  const { results } = await db().prepare(
    "SELECT b.etag, CASE WHEN COALESCE(p.part, 0) = 0 THEN b.metadata END AS metadata, p.data FROM blobs b " +
    "LEFT JOIN blob_parts p ON p.store = b.store AND p.key = b.key WHERE b.store = ?1 AND b.key = ?2 ORDER BY p.part"
  ).bind(store, key).all();
  const head = results && results[0];
  if (!head) return null;
  const text = results.map((row) => row.data ?? "").join("");
  let metadata = {};
  try { metadata = head.metadata ? JSON.parse(head.metadata) : {}; } catch { metadata = {}; }
  return { text, etag: head.etag, metadata };
}

function convert(text, type) {
  if (text == null) return null;
  if (type === "json") {
    try { return JSON.parse(text); } catch { return null; }
  }
  if (type === "arrayBuffer") return new TextEncoder().encode(text).buffer;
  if (type === "blob") return new Blob([text]);
  if (type === "stream") return new Blob([text]).stream();
  return text;
}

async function write(store, key, text, options = {}) {
  const etag = newEtag();
  const metadata = JSON.stringify(options.metadata || {});
  const now = Date.now();
  const parts = split(text);
  let head;
  if (options.onlyIfNew) {
    head = db().prepare(
      "INSERT INTO blobs (store, key, etag, metadata, parts, updated_at) VALUES (?1, ?2, ?3, ?4, ?5, ?6) ON CONFLICT(store, key) DO NOTHING"
    ).bind(store, key, etag, metadata, parts.length, now);
  } else if (options.onlyIfMatch) {
    head = db().prepare(
      "UPDATE blobs SET etag = ?3, metadata = ?4, parts = ?5, updated_at = ?6 WHERE store = ?1 AND key = ?2 AND etag = ?7"
    ).bind(store, key, etag, metadata, parts.length, now, options.onlyIfMatch);
  } else {
    head = db().prepare(
      "INSERT INTO blobs (store, key, etag, metadata, parts, updated_at) VALUES (?1, ?2, ?3, ?4, ?5, ?6) " +
      "ON CONFLICT(store, key) DO UPDATE SET etag = excluded.etag, metadata = excluded.metadata, parts = excluded.parts, updated_at = excluded.updated_at"
    ).bind(store, key, etag, metadata, parts.length, now);
  }
  // Kopf und Teile in einer Transaktion. Hat die Bedingung nicht gegriffen, steht dort nicht unser etag
  // und auch die Teile bleiben unberührt.
  const ours = "EXISTS (SELECT 1 FROM blobs WHERE store = ?1 AND key = ?2 AND etag = ?3)";
  const [claimed] = await db().batch([
    head,
    db().prepare(`DELETE FROM blob_parts WHERE store = ?1 AND key = ?2 AND ${ours}`).bind(store, key, etag),
    ...parts.map((data, part) => db().prepare(
      `INSERT INTO blob_parts (store, key, part, data) SELECT ?1, ?2, ?4, ?5 WHERE ${ours}`
    ).bind(store, key, etag, part, data)),
  ]);
  return (claimed.meta && claimed.meta.changes) > 0 ? { modified: true, etag } : { modified: false };
}

function makeStore(name) {
  if (!name) throw new Error("Blob-Store braucht einen Namen");
  return {
    async get(key, options = {}) {
      const value = await readValue(name, key);
      return value ? convert(value.text, options.type) : null;
    },
    async getWithMetadata(key, options = {}) {
      const value = await readValue(name, key);
      if (!value) return null;
      return { data: convert(value.text, options.type), etag: value.etag, metadata: value.metadata };
    },
    async getMetadata(key) {
      const head = await db().prepare("SELECT etag, metadata FROM blobs WHERE store = ?1 AND key = ?2").bind(name, key).first();
      if (!head) return null;
      let metadata = {};
      try { metadata = head.metadata ? JSON.parse(head.metadata) : {}; } catch { metadata = {}; }
      return { etag: head.etag, metadata };
    },
    async set(key, value, options = {}) {
      const text = typeof value === "string" ? value : value instanceof ArrayBuffer ? new TextDecoder().decode(value) : await new Response(value).text();
      return write(name, key, text, options);
    },
    async setJSON(key, value, options = {}) {
      return write(name, key, JSON.stringify(value), options);
    },
    async delete(key) {
      await db().batch([
        db().prepare("DELETE FROM blobs WHERE store = ?1 AND key = ?2").bind(name, key),
        db().prepare("DELETE FROM blob_parts WHERE store = ?1 AND key = ?2").bind(name, key),
      ]);
    },
    list(options = {}) {
      const prefix = options.prefix || "";
      const pageSize = 1000;
      const page = async (cursor) => {
        const rows = await db().prepare(
          "SELECT key, etag FROM blobs WHERE store = ?1 AND key >= ?2 AND key < ?3 AND key > ?4 ORDER BY key LIMIT ?5"
        ).bind(name, prefix, prefix + "￿", cursor || "", pageSize + 1).all();
        const list = rows.results || [];
        const more = list.length > pageSize;
        const blobs = list.slice(0, pageSize).map((r) => ({ key: r.key, etag: r.etag }));
        return { blobs, directories: [], cursor: more ? blobs[blobs.length - 1].key : undefined };
      };
      if (options.paginate) {
        return (async function* () {
          let cursor = options.cursor;
          do {
            const result = await page(cursor);
            yield result;
            cursor = result.cursor;
          } while (cursor);
        })();
      }
      return page(options.cursor);
    },
  };
}

function getStore(input) {
  const name = typeof input === "string" ? input : input && input.name;
  return makeStore(name);
}

// Netlify-spezifisch, hier ohne Wirkung
function connectLambda() {}
function getDeployStore(input) { return getStore(typeof input === "string" ? `deploy:${input}` : { ...input, name: `deploy:${input && input.name}` }); }

module.exports = { getStore, getDeployStore, connectLambda };
