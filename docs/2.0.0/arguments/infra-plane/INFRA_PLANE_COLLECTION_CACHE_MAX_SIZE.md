# INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE

## Name

`INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE`

## Type

**Integer** — `>= 1` or `-1` (= unlimited).

## Category

Infra-plane performance configuration

## Required when

Optional. When unset, the default below is used. `0` or any value `< -1` is rejected by the builder and fails the whole `infra-plane-performance` build.

## Default

`4096`

## Purpose

Bound on `MongoCollectionFactory`'s namespace-existence cache. When the map is
full, the oldest entries are evicted first; `-1` disables the bound entirely.

## Example

```bash
export INFRA_PLANE_COLLECTION_CACHE_MAX_SIZE=4096
```

## Used by

| Class | Method |
|-------|--------|
| `InfraPlanePerformanceModuleBuilder` | `build()` — via `LxEnvironmentInt.parseInt`, range-checked `>= 1` or `-1` |
| `MongoDBSetter.MongoCollectionFactory` | namespace-cache bound, via cached `InfraPlanePerformanceModule.resolve()` |

## Stored in

`InfraPlanePerformanceModule.COLLECTION_CACHE_MAX_SIZE`

## Notes

Part of the all-or-nothing `infra-plane-performance` group: if any of the twelve
`INFRA_PLANE_*` performance variables fails to parse or is out of range, the whole build
fails and **all** knobs fall back to defaults — a per-knob mix is never applied.
The failure is non-fatal: bootstrap logs the builder error and continues on defaults.
