# ADDITIONAL_VAULT_SECRET_TOKEN

## Name

`ADDITIONAL_VAULT_SECRET_TOKEN`

## Type

**Secret (char[])** — non-empty Vault token, stored in `SecretManagerModule` and never
logged.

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

Vault authentication token used by `VaultServerAdapterModule.fetchSecrets(...)` when
`AdditionalSecrets_Loader` retrieves the document at `ADDITIONAL_VAULT_SECRET_PATH`. The
document must contain the keys `MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER` and
`MONGO_DB_AUTH_PWD` under its `/data/data` node; those values are then stored as the
MongoDB credentials. This is the Vault-side counterpart of supplying `MONGO_DB_AUTH_*`
directly as environment variables — when `VAULT_USE=true` the environment loader for
`MONGO_DB_AUTH_*` is skipped entirely.

## Example

```bash
export ADDITIONAL_VAULT_SECRET_TOKEN=hvs.xxxxxxxxxxxxxxxx
```

## Used by

| Class | Method |
|-------|--------|
| `AdditionalVaultSecrets_EnvLoader` | `tryToLoad()` — env source, via `LxEnvironmentInt.parseCharArray` |
| `AdditionalSecrets_Loader` | `processing()` — existence check, then `VaultServerAdapterModule.fetchSecrets(client, secretManager, "ADDITIONAL_VAULT_SECRET_PATH", "ADDITIONAL_VAULT_SECRET_TOKEN")` |
| `AdditionalSecrets_Loader` | `processing()` — `secretManager.remove(...)` after successful fetch |

## Stored in

`SecretManagerModule` under key `"ADDITIONAL_VAULT_SECRET_TOKEN"` (until consumed by the
remote loader).

## Related variables

- [ADDITIONAL_VAULT_SECRET_PATH.md](ADDITIONAL_VAULT_SECRET_PATH.md)
- [MONGO_DB_AUTH_DATA_BASE.md](MONGO_DB_AUTH_DATA_BASE.md), [MONGO_DB_AUTH_USER.md](MONGO_DB_AUTH_USER.md), [MONGO_DB_AUTH_PWD.md](MONGO_DB_AUTH_PWD.md)
- `../mongodb/MONGO_DB_AUTH.md`; core-owned `VAULT_USE`, `VAULT_HOST`, `VAULT_PORT`, `VAULT_PROTOCOL` (see [../core/README.md](../core/README.md))
