# MONGO_DB_PORT

## Name

`MONGO_DB_PORT`

## Type

**Integer** — TCP port, parsed via `LxEnvironmentInt.parsePort()`.

## Category

MongoDB connection configuration

## Required when

Required when `MONGO_DB_USE=true`. Not parsed at all when `MONGO_DB_USE=false`.

## Default

None.

## Purpose

TCP port of the MongoDB instance the service connects to at bootstrap. Combined
with `MONGO_DB_HOST` into a `ServerAddress` for the `MongoClient` built by
`MongoDBSetter`. The standard MongoDB port is `27017`.

## Example

```bash
export MONGO_DB_PORT=27017
```

## Used by

| Class | Method |
|-------|--------|
| `MongoDBModule_EnvLoader` | `tryToLoad()` — via `LxEnvironmentInt.parsePort()` |
| `MongoDBModule_EnvLoader` | `validate()` — null check after load |
| `MongoDBSetter` | `mongoClient()` — `new ServerAddress(MONGO_DB_HOST, MONGO_DB_PORT)` |

## Stored in

`MongoDBModule.config().getMongoDbPort()`

## Related variables

- [MONGO_DB_USE.md](MONGO_DB_USE.md), [MONGO_DB_HOST.md](MONGO_DB_HOST.md), [MONGO_DB_AUTH.md](MONGO_DB_AUTH.md)
