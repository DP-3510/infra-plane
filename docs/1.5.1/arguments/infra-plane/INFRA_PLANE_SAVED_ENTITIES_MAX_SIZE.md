# INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE

## Name

`INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE`

## Type

**Integer**.

## Category

Infra-plane performance configuration

## Required when

Optional. When unset, the default below is used.

## Default

`10000` (bounded by default; `-1` is the explicit "unlimited" escape hatch)

## Purpose

Maximum number of entries kept in each `Saved*` entity cache (`SavedServices`,
`SavedConfigs`, `SavedServiceReports`, `SavedTokens`). When a cache exceeds this size,
the entries with the oldest `lastActivity` timestamps are evicted first until the bound
is satisfied. Any value `>= 0` enables eviction at that size; `-1` disables the size
bound entirely.

## Example

```bash
export INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE=10000
```

## Used by

| Class | Method |
|-------|--------|
| `InfraPlanePerformanceConfigurationsBuilder` | `tryToBuild()` — via `Environment.parseInt` |
| `SavedServices` / `SavedConfigs` / `SavedServiceReports` / `SavedTokens` | cache bound enforcement — via cached `InfraPlanePerformanceConfigurations.resolve()` |

## Stored in

`InfraPlanePerformanceConfigurations.SAVED_ENTITIES_MAX_SIZE`

## Notes

Part of the all-or-nothing `infra-plane-performance-config` group: if any of the three
`INFRA_PLANE_*` performance variables fails to parse or is out of range, the whole build
fails and **all** knobs fall back to defaults — a per-knob mix is never applied.
