# secrets.env — infra-plane secret loaders

Consumed by `MongoDBSecrets_EnvLoader` and `AdditionalVaultSecrets_EnvLoader`
(`infra-plane/loaders/env/`). **Placeholders only — replace before deploy;
never commit real values.**

| Variable | Value | Why |
|---|---|---|
| `MONGO_DB_AUTH_DATA_BASE` | `REPLACE_ME_MONGO_AUTH_DATABASE` | MongoDB auth database for the service account — mandatory while `MONGO_DB_AUTH=true`. Missing secrets fail the load with "Secret [...] is missing."; `admin` is typical for a stock MongoDB. |
| `MONGO_DB_AUTH_USER` / `MONGO_DB_AUTH_PWD` | `REPLACE_ME_*` | MongoDB credentials — same gating as above; held as `char[]` and wiped after boot. |
| `ADDITIONAL_VAULT_SECRET_PATH` / `ADDITIONAL_VAULT_SECRET_TOKEN` | commented | Vault document/token that supplies the MongoDB secrets — only parsed when `VAULT_USE=true` **and** `MONGO_DB_AUTH=true`. The path must already contain the `/data/` segment; both values are removed from the secret manager after a successful fetch. Uncomment together with the Vault endpoint in `core-env/vault.env` when migrating secrets to Vault. |
