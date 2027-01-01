# ADDITIONAL_VAULT_SECRET_PATH

## Name

`ADDITIONAL_VAULT_SECRET_PATH`

## Type

**Secret (char[])** — non-empty Vault KV v2 path, stored in `SecretManagerModule`.

## Category

Secrets (Vault coordinates)

## Required when

Required only when `VAULT_USE=true` **and** `MongoDBModule.config().getMongoDbAuth() == true`. Both
`ADDITIONAL_VAULT_SECRET_PATH` and `ADDITIONAL_VAULT_SECRET_TOKEN` must be present
together; `AdditionalSecrets_Loader` fails with `LogStatus.SECURITY` when either is missing.

Consumed by the remote secrets loader and removed from the secret store after a successful
load; `SpringRuntimeModule.clearSecrets` does not need to remove it because `AdditionalSecrets_Loader`
already does.

## Default

None — secrets never have defaults.

## Purpose

Path inside Vault where the MongoDB authentication secrets live (KV v2 style, e.g.
`secret/data/apps/infra-plane`). Read from the environment by `AdditionalVaultSecrets_EnvLoader`
into the secret store, then consumed by `AdditionalSecrets_Loader` /
`VaultServerAdapterModule.fetchSecrets(...)` to locate the document holding
`MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER` and `MONGO_DB_AUTH_PWD`. This is the
Vault-side counterpart of supplying `MONGO_DB_AUTH_*` directly as environment variables —
when `VAULT_USE=true` the environment loader for `MONGO_DB_AUTH_*` is skipped entirely.

## Example

```bash
export ADDITIONAL_VAULT_SECRET_PATH=secret/data/apps/infra-plane
```

## Used by

| Class | Method |
|-------|--------|
| `AdditionalVaultSecrets_EnvLoader` | `tryToLoad()` — env source, via `LxEnvironmentInt.parseCharArray` |
| `AdditionalSecrets_Loader` | `processing()` — existence check, then `VaultServerAdapterModule.fetchSecrets(client, secretManager, "ADDITIONAL_VAULT_SECRET_PATH", "ADDITIONAL_VAULT_SECRET_TOKEN")` |
| `AdditionalSecrets_Loader` | `processing()` — `secretManager.remove(...)` after successful fetch |

## Stored in

`SecretManagerModule` under key `"ADDITIONAL_VAULT_SECRET_PATH"` (until consumed by the
remote loader).

## Related variables

- [ADDITIONAL_VAULT_SECRET_TOKEN.md](ADDITIONAL_VAULT_SECRET_TOKEN.md)
- [MONGO_DB_AUTH_DATA_BASE.md](MONGO_DB_AUTH_DATA_BASE.md), [MONGO_DB_AUTH_USER.md](MONGO_DB_AUTH_USER.md), [MONGO_DB_AUTH_PWD.md](MONGO_DB_AUTH_PWD.md)
- `../mongodb/MONGO_DB_AUTH.md`; core-owned `VAULT_USE`, `VAULT_HOST`, `VAULT_PORT`, `VAULT_PROTOCOL` (see [../core/README.md](../core/README.md))
