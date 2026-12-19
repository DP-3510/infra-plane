# vault.env — Core VaultModule

Consumed by `VaultModuleBuilder`.

| Variable | Value | Why |
|---|---|---|
| `VAULT_MODULE_IS_CUSTOM` | `true` | Honor the values below. |
| `VAULT_USE` | `false` | Default posture for this preset: secrets come from env vars (`core-env/secrets.env`, `app-env/secrets.env` placeholders), no Vault dependency at deploy time. |
| `VAULT_PROTOCOL` / `VAULT_HOST` / `VAULT_PORT` | commented `https` / `REPLACE_ME_VAULT_HOST` / `8200` | `VAULT_PROTOCOL` and `VAULT_PORT` are parsed whenever `VAULT_MODULE_IS_CUSTOM=true`; `VAULT_HOST` becomes required only when `VAULT_USE=true` (protocol must be `http`/`https`, port must parse). Uncomment and fill when migrating secrets to Vault — then also uncomment the `*_VAULT_SECRET_*` blocks in the secrets files. |
