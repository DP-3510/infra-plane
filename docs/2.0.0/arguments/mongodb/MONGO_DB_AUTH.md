# MONGO_DB_AUTH

## Name

`MONGO_DB_AUTH`

## Type

**Boolean** — `true` or `false`.

## Category

MongoDB connection configuration

## Required when

Required when `MONGO_DB_USE=true`. Not parsed at all when `MONGO_DB_USE=false`.

## Default

None.

## Purpose

Declares whether the MongoDB instance requires authentication. When `true`, the
secrets loaders require `MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER` and
`MONGO_DB_AUTH_PWD` (from environment variables or the configured vault secret),
and `MongoDBSetter` builds an authenticated `MongoClient` — if any of the three
secrets is missing at client-build time the bean returns `null` with a
`SECURITY` error and the service runs degraded rather than connecting
unauthenticated. When `false`, no `MONGO_DB_AUTH_*` secrets are needed and the
client connects without credentials.

## Example

```bash
export MONGO_DB_AUTH=false
```

## Used by

| Class | Method |
|-------|--------|
| `MongoDBModule_EnvLoader` | `tryToLoad()` — via `LxEnvironmentInt.parseBoolean()` |
| `MongoDBModule_EnvLoader` | `validate()` — null check after load |
| `MongoDBSetter` | `mongoClient()` — decides whether to apply `MONGO_DB_AUTH_*` credentials |
| `MongoDBSecrets_EnvLoader` / `AdditionalVaultSecrets_EnvLoader` / `AdditionalSecrets_Loader` | gate the `MONGO_DB_AUTH_*` secret loading |

## Stored in

`MongoDBModule.config().getMongoDbAuth()`

## Related variables

- [MONGO_DB_USE.md](MONGO_DB_USE.md), [MONGO_DB_HOST.md](MONGO_DB_HOST.md), [MONGO_DB_PORT.md](MONGO_DB_PORT.md)
- Secrets: `MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER`, `MONGO_DB_AUTH_PWD` (see the `secrets/` group of this index)
