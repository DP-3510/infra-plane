# INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE

## Name

`INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE`

## Type

**Integer** — `>= 1` or `-1` (= unlimited).

## Category

Infra-plane performance configuration

## Required when

Optional. When unset, the default below is used. `0` or any value `< -1` is rejected by the builder and fails the whole `infra-plane-performance` build.

## Default

`1024`

## Purpose

Bound on `Universal_RepositoryImpl`'s ensured-scan-index marker set
(`dataBaseName.collectionName.timeField` keys) and the parallel
one-time-skip-warning set. When the marker set is full, new keys are simply
not recorded — the idempotent `createIndex` re-issues on the next call
instead of growing RAM without bound. `-1` disables the bound.

## Example

```bash
export INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE=1024
```

## Used by

| Class | Method |
|-------|--------|
| `InfraPlanePerformanceModuleBuilder` | `build()` — via `LxEnvironmentInt.parseInt`, range-checked `>= 1` or `-1` |
| `Universal_RepositoryImpl` | `ensureScanIndex` marker/warning-set bound, via cached `InfraPlanePerformanceModule.resolve()` |

## Stored in

`InfraPlanePerformanceModule.SCAN_INDEX_CACHE_MAX_SIZE`

## Notes

Part of the all-or-nothing `infra-plane-performance` group: if any of the twelve
`INFRA_PLANE_*` performance variables fails to parse or is out of range, the whole build
fails and **all** knobs fall back to defaults — a per-knob mix is never applied.
The failure is non-fatal: bootstrap logs the builder error and continues on defaults.
