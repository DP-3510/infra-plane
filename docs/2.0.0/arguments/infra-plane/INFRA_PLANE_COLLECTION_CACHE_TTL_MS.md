# INFRA_PLANE_COLLECTION_CACHE_TTL_MS

## Name

`INFRA_PLANE_COLLECTION_CACHE_TTL_MS`

## Type

**Long** — must be `>= 1`.

## Category

Infra-plane performance configuration

## Required when

Optional. When unset, the default below is used. Values `<= 0` are rejected by the builder and fail the whole `infra-plane-performance` build.

## Default

`300000` (5 min)

## Purpose

TTL in milliseconds for `MongoCollectionFactory`'s positive namespace-existence
cache: after a namespace is verified to exist once, repeat `getCollection` calls
skip the live existence probe until the entry ages out. Only **verified-existing**
namespaces are cached — misses and probe exceptions are never cached, so a
deleted-then-recreated collection re-probes after the TTL (or immediately on a
miss).

## Example

```bash
export INFRA_PLANE_COLLECTION_CACHE_TTL_MS=300000
```

## Used by

| Class | Method |
|-------|--------|
| `InfraPlanePerformanceModuleBuilder` | `build()` — via `LxEnvironmentInt.parseLong`, range-checked `>= 1` |
| `MongoDBSetter.MongoCollectionFactory` | namespace-cache TTL, via cached `InfraPlanePerformanceModule.resolve()` |

## Stored in

`InfraPlanePerformanceModule.COLLECTION_CACHE_TTL_MS`

## Notes

Part of the all-or-nothing `infra-plane-performance` group: if any of the twelve
`INFRA_PLANE_*` performance variables fails to parse or is out of range, the whole build
fails and **all** knobs fall back to defaults — a per-knob mix is never applied.
The failure is non-fatal: bootstrap logs the builder error and continues on defaults.
