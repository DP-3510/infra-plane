# app-env/secrets.env — infra-plane MongoDB credentials & Vault coordinates

Consumed by `MongoDBSecrets_EnvLoader` (env mode) and
`AdditionalVaultSecrets_EnvLoader` (Vault mode) during the L2 secret
stages. **Placeholders only — replace before deploy; never commit real
values.**

| Variable | Value | Why |
|---|---|---|
| `MONGO_DB_AUTH_DATA_BASE` | `REPLACE_ME_MONGO_AUTH_DATABASE` | Auth database for the MongoDB user — `admin` on a stock deployment. Required only when `MONGO_DB_AUTH=true` and `VAULT_USE=false`. |
| `MONGO_DB_AUTH_USER` / `MONGO_DB_AUTH_PWD` | `REPLACE_ME_*` | MongoDB credentials (env mode). Stored as `char[]` in `SecretManagerModule` and wiped after Spring Boot starts — still, never commit real values. |
| `ADDITIONAL_VAULT_SECRET_PATH` / `ADDITIONAL_VAULT_SECRET_TOKEN` | commented | **Vault alternative:** set `VAULT_USE=true` in `core-env/vault.env`, uncomment these, and put the three `MONGO_DB_AUTH_*` keys into the KV-v2 document (path must contain the `/data/` segment, e.g. `secret/data/infra-plane/mongodb-auth`). Then the env `MONGO_DB_AUTH_*` values above are ignored. |
