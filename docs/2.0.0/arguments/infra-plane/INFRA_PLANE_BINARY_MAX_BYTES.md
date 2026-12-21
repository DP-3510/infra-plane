# INFRA_PLANE_BINARY_MAX_BYTES

## Name

`INFRA_PLANE_BINARY_MAX_BYTES`

## Type

**Long** — must be `>= 1`.

## Category

Infra-plane performance configuration

## Required when

Optional. When unset, the default below is used. Values `<= 0` are rejected by the
builder and fail the whole `infra-plane-performance` build.

## Default

`536870912` (512 MiB)

## Purpose

Server-side upload cap in bytes for the universal GridFS binary endpoints
(`POST /infra-plane/universal/place-binary`). The cap is enforced twice: a
declared `Content-Length` above the cap is rejected before any byte is
streamed, and the streaming byte counter aborts the GridFS upload when the
body exceeds it (a missing or dishonest `Content-Length` cannot bypass the
cap). Downloads (`fetch-binary`) are not capped.

## Example

```bash
export INFRA_PLANE_BINARY_MAX_BYTES=536870912
```

## Used by

| Class | Method |
|-------|--------|
| `InfraPlanePerformanceModuleBuilder` | `build()` — via `LxEnvironmentInt.parseLong`, range-checked `>= 1` |
| `Universal_RepositoryImpl` | `placeBinaryArtifact` — declared-length pre-check + streaming counter, via cached `InfraPlanePerformanceModule.resolve()` |

## Stored in

`InfraPlanePerformanceModule.BINARY_MAX_BYTES`

## Notes

Part of the all-or-nothing `infra-plane-performance` group: if any of the five
`INFRA_PLANE_*` performance variables fails to parse or is out of range, the whole build
fails and **all** knobs fall back to defaults — a per-knob mix is never applied.
The failure is non-fatal: bootstrap logs the builder error and continues on defaults.
