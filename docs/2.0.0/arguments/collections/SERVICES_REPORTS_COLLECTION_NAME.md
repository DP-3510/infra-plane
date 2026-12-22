# SERVICES_REPORTS_COLLECTION_NAME

## Name

`SERVICES_REPORTS_COLLECTION_NAME`

## Type

**String** — MongoDB collection name.

## Category

MongoDB database & collection names

## Required when

Required when `MONGO_DB_USE=true`. Not parsed at all when `MONGO_DB_USE=false`.

## Default

None.

## Purpose

Name of the collection inside `INFRASTRUCTURE_DATA_BASE_NAME` that stores service
report records (`SavedServiceReports` cache backed by
`ServiceReports_RepositoryImpl`).

## Example

```bash
export SERVICES_REPORTS_COLLECTION_NAME=service_reports
```

## Used by

| Class | Method |
|-------|--------|
| `MongoDBModule_EnvLoader` | `tryToLoad()` — via `LxEnvironmentInt.parseString()` |
| `MongoDBModule_EnvLoader` | `validate()` — null check after load |
| `ServiceReports_RepositoryImpl` | per call — private `collection()` helper resolves `factory.getCollection(INFRASTRUCTURE_DATA_BASE_NAME, SERVICES_REPORTS_COLLECTION_NAME)` lazily |
| `ServiceReports_Service` | service bookkeeping |

## Stored in

`MongoDBModule.config().getServicesReportsCollectionName()`

## Related variables

- [INFRASTRUCTURE_DATA_BASE_NAME.md](INFRASTRUCTURE_DATA_BASE_NAME.md)
- [SERVICES_COLLECTION_NAME.md](SERVICES_COLLECTION_NAME.md), [CONFIGS_COLLECTION_NAME.md](CONFIGS_COLLECTION_NAME.md), [TOKENS_COLLECTION_NAME.md](TOKENS_COLLECTION_NAME.md)
- [../mongodb/MONGO_DB_USE.md](../mongodb/MONGO_DB_USE.md)
