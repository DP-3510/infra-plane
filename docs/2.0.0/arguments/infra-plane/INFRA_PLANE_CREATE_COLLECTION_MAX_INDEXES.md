# INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES

## Name

`INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES`

## Type

**Integer** — must be `>= 1`.

## Category

Infra-plane performance configuration

## Required when

Optional. When unset, the default below is used. Values `<= 0` are rejected by the builder and fail the whole `infra-plane-performance` build.

## Default

`64`

## Purpose

Cap on the `indexes` list inside the optional `CreateCollectionRequest` body
of `POST /infra-plane/universal/create-collection`. The endpoint is already
gated by the `INFRA_PLANE_ADMIN_DATABASES` allowlist; this knob bounds the
number of index specs a single provisioning call may declare.

## Example

```bash
export INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES=64
```

## Used by

| Class | Method |
|-------|--------|
| `InfraPlanePerformanceModuleBuilder` | `build()` — via `LxEnvironmentInt.parseInt`, range-checked `>= 1` |
| `Universal_Service` | `createCollection` index-spec list cap, via cached `InfraPlanePerformanceModule.resolve()` |

## Stored in

`InfraPlanePerformanceModule.CREATE_COLLECTION_MAX_INDEXES`

## Notes

Part of the all-or-nothing `infra-plane-performance` group: if any of the twelve
`INFRA_PLANE_*` performance variables fails to parse or is out of range, the whole build
fails and **all** knobs fall back to defaults — a per-knob mix is never applied.
The failure is non-fatal: bootstrap logs the builder error and continues on defaults.
