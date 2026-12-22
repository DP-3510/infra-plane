# CONFIGS_COLLECTION_NAME

## Name

`CONFIGS_COLLECTION_NAME`

## Type

**String** — MongoDB collection name.

## Category

MongoDB database & collection names

## Required when

Required when `MONGO_DB_USE=true`. Not parsed at all when `MONGO_DB_USE=false`.

## Default

None.

## Purpose

Name of the collection inside `INFRASTRUCTURE_DATA_BASE_NAME` that stores config
records (`SavedConfigs` cache backed by `Configs_RepositoryImpl`).

## Example

```bash
export CONFIGS_COLLECTION_NAME=configs
```

## Used by

| Class | Method |
|-------|--------|
| `MongoDBModule_EnvLoader` | `tryToLoad()` — via `LxEnvironmentInt.parseString()` |
| `MongoDBModule_EnvLoader` | `validate()` — null check after load |
| `Configs_RepositoryImpl` | per call — private `collection()` helper resolves `factory.getCollection(INFRASTRUCTURE_DATA_BASE_NAME, CONFIGS_COLLECTION_NAME)` lazily |
| `Configs_Service` | service bookkeeping |

## Stored in

`MongoDBModule.config().getConfigsCollectionName()`

## Related variables

- [INFRASTRUCTURE_DATA_BASE_NAME.md](INFRASTRUCTURE_DATA_BASE_NAME.md)
- [SERVICES_COLLECTION_NAME.md](SERVICES_COLLECTION_NAME.md), [SERVICES_REPORTS_COLLECTION_NAME.md](SERVICES_REPORTS_COLLECTION_NAME.md), [TOKENS_COLLECTION_NAME.md](TOKENS_COLLECTION_NAME.md)
- [../mongodb/MONGO_DB_USE.md](../mongodb/MONGO_DB_USE.md)
