# INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST

## Name

`INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST`

## Type

**Integer** — must be `>= 1`.

## Category

Infra-plane performance configuration

## Required when

Optional. When unset, the default below is used. Values `<= 0` are rejected by the builder and fail the whole `infra-plane-performance` build.

## Default

`1000`

## Purpose

Request-cardinality cap enforced by `Universal_Service` on document-list
write bodies (`place-many`, `replace-many-by-id`): a request carrying more
documents than the cap is rejected with an `ERROR` `ProcessingResult` after
the permission gate and before the repository is touched.

## Example

```bash
export INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST=1000
```

## Used by

| Class | Method |
|-------|--------|
| `InfraPlanePerformanceModuleBuilder` | `build()` — via `LxEnvironmentInt.parseInt`, range-checked `>= 1` |
| `Universal_Service` | document-list cardinality checks, via cached `InfraPlanePerformanceModule.resolve()` |

## Stored in

`InfraPlanePerformanceModule.UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST`

## Notes

Part of the all-or-nothing `infra-plane-performance` group: if any of the twelve
`INFRA_PLANE_*` performance variables fails to parse or is out of range, the whole build
fails and **all** knobs fall back to defaults — a per-knob mix is never applied.
The failure is non-fatal: bootstrap logs the builder error and continues on defaults.
