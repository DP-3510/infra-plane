# INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS

## Name

`INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS`

## Type

**Long** — must be `>= 1`.

## Category

Infra-plane performance configuration

## Required when

Optional. When unset, the default below is used. Values `<= 0` are rejected by the builder and fail the whole `infra-plane-performance` build.

## Default

`1000` (1 s)

## Purpose

Minimum interval in milliseconds between amortized eviction sweeps inside each
`Saved*` store (`SavedConfigs`, `SavedServices`, `SavedServiceReports`,
`SavedTokens`). Idle-TTL and size-bound eviction checks run at most once per
interval per store instead of on every access.

## Example

```bash
export INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS=1000
```

## Used by

| Class | Method |
|-------|--------|
| `InfraPlanePerformanceModuleBuilder` | `build()` — via `LxEnvironmentInt.parseLong`, range-checked `>= 1` |
| `SavedConfigs`/`SavedServices`/`SavedServiceReports`/`SavedTokens` | sweep-interval gate in `tryToClear()`, via cached `InfraPlanePerformanceModule.resolve()` |

## Stored in

`InfraPlanePerformanceModule.SAVED_ENTITIES_SWEEP_INTERVAL_MS`

## Notes

Part of the all-or-nothing `infra-plane-performance` group: if any of the twelve
`INFRA_PLANE_*` performance variables fails to parse or is out of range, the whole build
fails and **all** knobs fall back to defaults — a per-knob mix is never applied.
The failure is non-fatal: bootstrap logs the builder error and continues on defaults.
