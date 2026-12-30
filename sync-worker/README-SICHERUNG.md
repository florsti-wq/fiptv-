# Sicherung der Konten

Jede Nacht um 03:17 UTC kopiert der Worker alle Konten (`account-sync`) nach `account-sync-backup`, Schlüssel `JJJJ-MM-TT/<Schlüssel>`. Kopien bleiben 14 Tage. Belegung ansehen: Workflow „fIPTV Sync-Speicher“.

Zurückholen eines Kontos (D1-Konsole oder `wrangler d1 execute fiptv-sync --remote --command`), Reihenfolge einhalten. `TAG` und `KEY` ersetzen; vorher alle Geräte schließen, sonst laden sie ihren Stand wieder hoch:

```sql
DELETE FROM blob_parts WHERE store='account-sync' AND key='KEY';
INSERT INTO blob_parts (store,key,part,data) SELECT 'account-sync','KEY',part,data FROM blob_parts WHERE store='account-sync-backup' AND key='TAG/KEY';
INSERT OR REPLACE INTO blobs (store,key,etag,metadata,parts,updated_at) SELECT 'account-sync','KEY',lower(hex(randomblob(16))),metadata,parts,updated_at FROM blobs WHERE store='account-sync-backup' AND key='TAG/KEY';
```
