# INFRA_PLANE_UNIVERSAL_BATCH_SIZE

## Name

`INFRA_PLANE_UNIVERSAL_BATCH_SIZE`

## Type

**Integer** — must be `>= 1`.

## Category

Infra-plane performance configuration

## Required when

Optional. When unset, the default below is used. Values `<= 0` are rejected by the
builder and fail the whole `infra-plane-performance-config` build.

## Default

`1000`

## Purpose

Chunk size for the chunked many-operations of the universal repository
(`Universal_RepositoryImpl`): large fetch/insert/update/delete batches are split into
chunks of at most this size so a single request never materializes an unbounded working
set.

## Example

```bash
export INFRA_PLANE_UNIVERSAL_BATCH_SIZE=1000
```

## Used by

| Class | Method |
|-------|--------|
| `InfraPlanePerformanceConfigurationsBuilder` | `tryToBuild()` — via `Environment.parseInt`, range-checked `>= 1` |
| `Universal_RepositoryImpl` | chunked many-operations — via cached `InfraPlanePerformanceConfigurations.resolve()` |

## Stored in

`InfraPlanePerformanceConfigurations.UNIVERSAL_BATCH_SIZE`

## Notes

Part of the all-or-nothing `infra-plane-performance-config` group: if any of the three
`INFRA_PLANE_*` performance variables fails to parse or is out of range, the whole build
fails and **all** knobs fall back to defaults — a per-knob mix is never applied.
The failure is non-fatal: bootstrap logs the builder error and continues on defaults.
