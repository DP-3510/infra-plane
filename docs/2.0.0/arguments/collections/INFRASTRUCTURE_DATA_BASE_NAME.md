# INFRASTRUCTURE_DATA_BASE_NAME

## Name

`INFRASTRUCTURE_DATA_BASE_NAME`

## Type

**String** — MongoDB database name.

## Category

MongoDB database & collection names

## Required when

Required when `MONGO_DB_USE=true`. Not parsed at all when `MONGO_DB_USE=false`.

## Default

None.

## Purpose

Name of the MongoDB database that holds all infra-plane persisted entities. Every
`Saved*` repository resolves its collection inside this database through
`MongoDBSetter.MongoCollectionFactory.getCollection(...)`; the `*Service` classes
also expose it as their `dataBaseName` field for entity bookkeeping.

## Example

```bash
export INFRASTRUCTURE_DATA_BASE_NAME=infra_plane
```

## Used by

| Class | Method |
|-------|--------|
| `MongoDBModule_EnvLoader` | `tryToLoad()` — via `LxEnvironmentInt.parseString()` |
| `MongoDBModule_EnvLoader` | `validate()` — null check after load |
| `Services_RepositoryImpl` / `Configs_RepositoryImpl` / `ServiceReports_RepositoryImpl` / `Tokens_RepositoryImpl` | per call — private `collection()` helpers resolve `factory.getCollection(INFRASTRUCTURE_DATA_BASE_NAME, <collection>)` lazily |
| `Services_Service` / `Configs_Service` / `ServiceReports_Service` / `Tokens_Service` | `dataBaseName` field |

## Stored in

`MongoDBModule.config().getInfrastructureDataBaseName()`

## Related variables

- [SERVICES_COLLECTION_NAME.md](SERVICES_COLLECTION_NAME.md), [CONFIGS_COLLECTION_NAME.md](CONFIGS_COLLECTION_NAME.md), [SERVICES_REPORTS_COLLECTION_NAME.md](SERVICES_REPORTS_COLLECTION_NAME.md), [TOKENS_COLLECTION_NAME.md](TOKENS_COLLECTION_NAME.md)
- [../mongodb/MONGO_DB_USE.md](../mongodb/MONGO_DB_USE.md)
