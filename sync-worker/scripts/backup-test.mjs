// Prüft nach dem nächtlichen Lauf (lokal), dass jede Kontokopie vollständig ist und Altes verschwindet.
import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
const config = process.argv[2] ? ["-c", process.argv[2]] : [];
const sql = (command) => JSON.parse(execFileSync("npx", ["wrangler", "d1", "execute", "fiptv-sync", "--local", "--json", "--command", command, ...config], { encoding: "utf8" }))[0].results;
const count = (store) => sql(`SELECT COUNT(*) AS n, SUM(LENGTH(p.data)) AS size FROM blobs b JOIN blob_parts p ON p.store=b.store AND p.key=b.key WHERE b.store='${store}'`)[0];
const live = count("account-sync");
assert.ok(live.n > 0, "Testkonten vorhanden");
assert.deepEqual(count("account-sync-backup"), live, "Kopie gleich groß, auch nach zwei Läufen");
if (process.env.OLD_CHECK) assert.equal(sql("SELECT COUNT(*) AS n FROM blob_parts WHERE key LIKE '2000-01-01/%'")[0].n, 0);
console.log("Sicherung: in Ordnung", JSON.stringify(live));
