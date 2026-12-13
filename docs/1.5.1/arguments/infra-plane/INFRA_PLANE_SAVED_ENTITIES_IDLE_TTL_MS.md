# INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS

## Name

`INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS`

## Type

**Long** — milliseconds.

## Category

Infra-plane performance configuration

## Required when

Optional. When unset, the default below is used.

## Default

`600000` (10 minutes — preserves the previously hardcoded `60_000 * 10` value)

## Purpose

Idle time-to-live for the `Saved*` entity caches (`SavedServices`, `SavedConfigs`,
`SavedServiceReports`, `SavedTokens`). Entries that have not been accessed for longer
than this TTL are evicted from the in-memory cache on access paths.

## Example

```bash
export INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS=600000
```

## Used by

| Class | Method |
|-------|--------|
| `InfraPlanePerformanceConfigurationsBuilder` | `tryToBuild()` — via `Environment.parseLong` |
| `SavedServices` / `SavedConfigs` / `SavedServiceReports` / `SavedTokens` | `tryToClear()` — via cached `InfraPlanePerformanceConfigurations.resolve()` |

## Stored in

`InfraPlanePerformanceConfigurations.SAVED_ENTITIES_IDLE_TTL_MS`

## Notes

Part of the all-or-nothing `infra-plane-performance-config` group: if any of the three
`INFRA_PLANE_*` performance variables fails to parse or is out of range, the whole build
fails and **all** knobs fall back to defaults — a per-knob mix is never applied.
