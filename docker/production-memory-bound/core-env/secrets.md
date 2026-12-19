# secrets.env — Core secret loaders

Consumed by the env-secret loader and (when `VAULT_USE=true`) the
Vault secret loader. **Placeholders only — replace before deploy; never
commit real values.**

| Variable | Value | Why |
|---|---|---|
| `NTW_VAULT_SECRET_PATH` / `NTW_VAULT_SECRET_TOKEN` | commented | Network-layer Vault document — only parsed in Vault mode. Uncomment together with `VAULT_USE=true` and the endpoint in `vault.env`. For MongoDB credentials the app-level pair lives in `app-env/secrets.env` instead. |
| `INFR_VAULT_SECRET_PATH` / `INFR_VAULT_SECRET_TOKEN` | commented | Infrastructure-layer Vault document — same enablement path as the NTW pair (kept for parity with the ecosystem preset convention). |
| `KEY_STORE_PWD` / `TRUST_STORE_PWD` | `REPLACE_ME` | Environment store passwords — loaded only when Vault is disabled (`VAULT_USE=false`) **and** `SSL_ENABLED=true`; while SSL is off they are not read, so the placeholders are inert. Replace them when enabling server-side TLS (uncomment the SSL block in `network.env`). |
