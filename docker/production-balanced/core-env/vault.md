# vault.env — Core VaultModule

Consumed by `VaultModuleBuilder`.

| Variable | Value | Why |
|---|---|---|
| `VAULT_MODULE_IS_CUSTOM` | `true` | Honor the values below. |
| `VAULT_USE` | `false` | Default posture for this preset: MongoDB credentials come from env vars (`app-env/secrets.env` placeholders) — no Vault dependency at deploy time. |
| `VAULT_PROTOCOL` / `VAULT_HOST` / `VAULT_PORT` | commented `https` / `REPLACE_ME_VAULT_HOST` / `8200` | `VAULT_PROTOCOL` and `VAULT_PORT` are parsed whenever `VAULT_MODULE_IS_CUSTOM=true`; `VAULT_HOST` becomes required only when `VAULT_USE=true`. Uncomment and fill when migrating secrets to Vault — then also uncomment the `ADDITIONAL_VAULT_SECRET_*` block in `app-env/secrets.env` (the document must expose `MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER`, `MONGO_DB_AUTH_PWD`). |
