# MONGO_DB_USE

## Name

`MONGO_DB_USE`

## Type

**Boolean** — `true` or `false`.

## Category

MongoDB connection configuration

## Required when

Always. The variable has **no default**: it must be set explicitly. An unset or
unparsable value fails the environment load (`Failed to load MONGO_DB_USE
configuration.`) and the service does not boot.

## Default

None.

## Purpose

Master switch for the whole MongoDB persistence group. When `true`, the loader
requires and parses `MONGO_DB_HOST`, `MONGO_DB_PORT`, `MONGO_DB_AUTH` and the five
database/collection name variables, and `MongoDBSetter` builds the `MongoClient`.
When `false`, the loader accepts the value, skips the rest of the group and clears
all dependent `MongoDBModule` fields.

> `MONGO_DB_USE=false` is accepted by the configuration loader and runs the
> service in **degraded mode**: `MongoDBSetter.mongoClient()` returns `null`,
> the `mongoCollectionFactory` bean is built with a null client, the Spring
> context still launches, and every MongoDB-backed call fails per-request
> with a clean `ProcessingResult` error (`$ mongo-status` reports the
> collection rows as `SKIPPED`; `$ rl-*` reloads refuse up front). Treat
> `MONGO_DB_USE=true` with a reachable MongoDB as the supported production
> mode.

## Example

```bash
export MONGO_DB_USE=true
```

## Used by

| Class | Method |
|-------|--------|
| `MongoDBModule_EnvLoader` | `tryToLoad()` — via `LxEnvironmentInt.parseBoolean()` |
| `MongoDBModule_EnvLoader` | `validate()` — null check after load |
| `MongoDBSetter` | gated indirectly through `MongoDBModule.wereLoaded()` |

## Stored in

`MongoDBModule.config().getMongoDbUse()`

## Related variables

- [MONGO_DB_HOST.md](MONGO_DB_HOST.md), [MONGO_DB_PORT.md](MONGO_DB_PORT.md), [MONGO_DB_AUTH.md](MONGO_DB_AUTH.md)
- [../collections/INFRASTRUCTURE_DATA_BASE_NAME.md](../collections/INFRASTRUCTURE_DATA_BASE_NAME.md) and the other `collections/` pages
