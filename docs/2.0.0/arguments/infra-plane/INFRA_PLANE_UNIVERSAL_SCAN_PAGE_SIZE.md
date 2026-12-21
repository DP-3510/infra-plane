# INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE

## Name

`INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE`

## Type

**Integer** — must be `>= 1`.

## Category

Infra-plane performance configuration

## Required when

Optional. When unset, the default below is used. Values `<= 0` are rejected by the
builder and fail the whole `infra-plane-performance` build.

## Default

`1000`

## Purpose

Default page size for the universal time-range scan endpoints
(`POST /infra-plane/universal/fetch-ids-by-time-range` and
`fetch-docs-by-time-range`). When a `TimeRangeScanRequest` omits `limit`, the
repository pages the collection in chunks of at most this size; an explicit
request `limit` overrides it and is clamped to the hard ceiling `10000`
regardless of this knob.

## Example

```bash
export INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE=1000
```

## Used by

| Class | Method |
|-------|--------|
| `InfraPlanePerformanceModuleBuilder` | `build()` — via `LxEnvironmentInt.parseInt`, range-checked `>= 1` |
| `Universal_RepositoryImpl` | `scanByTimeRange` — via cached `InfraPlanePerformanceModule.resolve()` |

## Stored in

`InfraPlanePerformanceModule.UNIVERSAL_SCAN_PAGE_SIZE`

## Notes

Part of the all-or-nothing `infra-plane-performance` group: if any of the four
`INFRA_PLANE_*` performance variables fails to parse or is out of range, the whole build
fails and **all** knobs fall back to defaults — a per-knob mix is never applied.
The failure is non-fatal: bootstrap logs the builder error and continues on defaults.
The value is also printed by the `$ iperf-stats` terminal command as the
`UNIVERSAL_SCAN_PAGE_SIZE` row.
**Loaded in:** L2 environment-data stage (`L2DataLoadController.loadEnvData`)
