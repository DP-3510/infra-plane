# MONGO_DB_AUTH_USER

## Name

`MONGO_DB_AUTH_USER`

## Type

**Secret (char[])** — non-empty MongoDB username, stored in `SecretManagerModule` and never
logged.

## Category

Secrets (MongoDB authentication)

## Required when

Required when `MONGO_DB_USE=true` and `MONGO_DB_AUTH=true`. The source depends on Vault:

- `VAULT_USE=false` — supplied as an environment variable and loaded by
  `MongoDBSecrets_EnvLoader`.
- `VAULT_USE=true` — **not** read from the environment; fetched from Vault by
  `AdditionalSecrets_Loader` (the loader skips the environment path entirely when Vault is
  enabled, and does not overwrite secrets that already exist).

Removed from the secret store after a successful boot (`SpringRuntimeModule.clearSecrets`).

## Default

None — secrets never have defaults.

## Purpose

MongoDB username used as the credential user name in `MongoCredential.createCredential(...)`
when the `MongoClient` bean is built (`MongoDBSetter.mongoClient()` → `buildMongoCredential()`).
With `MONGO_DB_AUTH=true` all three `MONGO_DB_AUTH_*` secrets are **required**: if any is
missing the `mongoClient` bean returns `null` with a `SECURITY` error and the service runs
degraded (no silent unauthenticated client).

## Example

```bash
export MONGO_DB_AUTH_USER=infra-plane
```

## Used by

| Class | Method |
|-------|--------|
| `MongoDBSecrets_EnvLoader` | `tryToLoad()` — env source, via `LxEnvironmentInt.parseCharArray` |
| `AdditionalSecrets_Loader` | `putSecrets()` — Vault source, key `"MONGO_DB_AUTH_USER"` in the `/data/data` response node |
| `MongoDBSetter` | `buildMongoCredential()` — via `LxSecretStoreInt.use(...)` |
| `SpringRuntimeModule` | `clearSecrets()` — removed after Spring Boot start, after every `$ spring-start`/`$ spring-restart` relaunch, and twice per `$ rb-modules` rebuild (around the reseed) |

## Stored in

`SecretManagerModule` under key `"MONGO_DB_AUTH_USER"` (until cleared post-boot).

## Related variables

- [MONGO_DB_AUTH_DATA_BASE.md](MONGO_DB_AUTH_DATA_BASE.md), [MONGO_DB_AUTH_PWD.md](MONGO_DB_AUTH_PWD.md)
- [ADDITIONAL_VAULT_SECRET_PATH.md](ADDITIONAL_VAULT_SECRET_PATH.md), [ADDITIONAL_VAULT_SECRET_TOKEN.md](ADDITIONAL_VAULT_SECRET_TOKEN.md)
- `../mongodb/MONGO_DB_USE.md`, `../mongodb/MONGO_DB_AUTH.md`
