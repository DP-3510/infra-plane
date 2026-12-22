# INFRA_PLANE_SCAN_INDEX_FIELDS

## Name

`INFRA_PLANE_SCAN_INDEX_FIELDS`

## Type

**String** — comma-separated field paths.

## Category

Universal endpoint security (scan index ensure)

## Required when

Required only when `INFRA_PLANE_SCAN_INDEX_POLICY=allowlist` (the default). Ignored under `auto`/`never`.

## Default

Unset — empty allowlist (no ensures run under `allowlist`).

## Purpose

Whitelist of `timeField` values for which `ensureScanIndex` may issue the
compound index when `INFRA_PLANE_SCAN_INDEX_POLICY=allowlist`. Entries are
comma-separated, whitespace around entries is ignored, empty entries are
skipped, matching is verbatim against the request's `timeField` (dotted
paths such as `meta.ts` are supported).

## Example

```bash
export INFRA_PLANE_SCAN_INDEX_FIELDS="timestamp,eventTime,meta.ts"

```

## Used by

| Class | Method |
|-------|--------|
| `Universal_RepositoryImpl` | `ensureScanIndex` allowlist check — per-request read via `ModuleManager.getEnvironment()` |

## Stored in

Not stored — evaluated against the live `LxEnvironmentInt` snapshot on every call.

## Notes

Per-call env key (st-16): read through `ModuleManager.getEnvironment()` so an
environment refresh is honored without a restart. **Not** part of the
all-or-nothing `infra-plane-performance` builder group. See
[../../../api/components/universal-repository.md](../../../api/components/universal-repository.md).
