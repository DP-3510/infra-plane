# secrets.env — infra-plane secrets

Consumed by `MongoDBSecrets_EnvLoader` / `AdditionalVaultSecrets_EnvLoader`.
**Placeholders only — replace before enabling the feature; never commit
real values.**

| Variable | Value | Why |
|---|---|---|
| `MONGO_DB_AUTH_DATA_BASE` / `MONGO_DB_AUTH_USER` / `MONGO_DB_AUTH_PWD` | `REPLACE_ME_*` | MongoDB auth database / user / password — **unused while `MONGO_DB_AUTH=false`** (`mongodb.env`) **or while `VAULT_USE=true`** (credentials then come from the Vault document); the placeholders are pre-positioned so flipping auth on only needs real values here, not file edits elsewhere. |
| `ADDITIONAL_VAULT_SECRET_PATH` / `ADDITIONAL_VAULT_SECRET_TOKEN` | commented | Vault coordinates for the infra-plane secret payload — required only when `VAULT_USE=true` AND `MONGO_DB_AUTH=true`; the path must contain the KV-v2 `/data/` segment and the document must expose the three `MONGO_DB_AUTH_*` keys. Uncomment together with `VAULT_USE=true` in `core-env/vault.env`. |
