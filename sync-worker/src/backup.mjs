// fIPTV: tägliche Sicherung der Konten (Bereich „account-sync“) in derselben Datenbank, 14 Tage lang.
// Schlüssel: „JJJJ-MM-TT/<ursprünglicher Schlüssel>“ im Bereich „account-sync-backup“.
// Zurückholen (Tag und Schlüssel anpassen): siehe sync-worker/README-SICHERUNG.md
export const BACKUP_STORE = "account-sync-backup";
const KEEP_DAYS = 14;

export async function backupAccounts(db, now = Date.now()) {
  const day = new Date(now).toISOString().slice(0, 10);
  // Alles in einer Transaktion: Kopf und Teile passen immer zusammen, und Altes geht nur, wenn Neues da ist.
  const fresh = "EXISTS (SELECT 1 FROM blobs WHERE store = ?1 AND updated_at >= ?2)";
  const [saved] = await db.batch([
    db.prepare("INSERT OR REPLACE INTO blobs (store, key, etag, metadata, parts, updated_at) SELECT ?1, ?2 || '/' || key, etag, metadata, parts, ?3 FROM blobs WHERE store = 'account-sync'")
      .bind(BACKUP_STORE, day, now),
    db.prepare("DELETE FROM blob_parts WHERE store = ?1 AND key LIKE ?2 || '/%'").bind(BACKUP_STORE, day),
    db.prepare("INSERT INTO blob_parts (store, key, part, data) SELECT ?1, ?2 || '/' || key, part, data FROM blob_parts WHERE store = 'account-sync'")
      .bind(BACKUP_STORE, day),
    db.prepare(`DELETE FROM blobs WHERE store = ?1 AND updated_at < ?3 AND ${fresh}`).bind(BACKUP_STORE, now, now - (KEEP_DAYS - 0.5) * 86_400_000),
    db.prepare("DELETE FROM blob_parts WHERE store = ?1 AND NOT EXISTS (SELECT 1 FROM blobs b WHERE b.store = blob_parts.store AND b.key = blob_parts.key)").bind(BACKUP_STORE),
  ]);
  return { day, accounts: saved?.meta?.changes ?? 0 };
}
