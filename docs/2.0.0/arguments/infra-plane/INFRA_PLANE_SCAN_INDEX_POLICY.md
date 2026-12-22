# INFRA_PLANE_SCAN_INDEX_POLICY

## Name

`INFRA_PLANE_SCAN_INDEX_POLICY`

## Type

**String** — one of `auto`, `allowlist`, `never`.

## Category

Universal endpoint security (scan index ensure)

## Required when

Optional. Unset/blank defaults to `allowlist` (decision D6). Any unrecognized value fails closed like `never`.

## Default

Unset — behaves as `allowlist`.

## Purpose

Controls whether `Universal_RepositoryImpl.ensureScanIndex` actually issues
the compound `createIndex` before a time-range scan/count:

| Value | Behavior |
|-------|----------|
| `auto` | historical behavior — ensure runs for every `(db, collection, timeField)` |
| `allowlist` | ensure runs only for `timeField`s listed in `INFRA_PLANE_SCAN_INDEX_FIELDS` |
| `never` | ensure never runs — scans execute unindexed |
| unset/blank | same as `allowlist` |
| anything else | fails closed like `never` |

A skipped ensure still returns `SUCCESS` — the scan/count runs without the
index (COLLSCAN) with a bounded one-time `WARNING` per
`(db, collection, timeField)` triple. `count-by-time-range` shares the same
ensure, so a scan and a count on one triple cost a single create attempt.

## Example

```bash
# preserve historical always-create behavior
export INFRA_PLANE_SCAN_INDEX_POLICY=auto

# (default) create indexes only for whitelisted timeFields
export INFRA_PLANE_SCAN_INDEX_POLICY=allowlist
export INFRA_PLANE_SCAN_INDEX_FIELDS="timestamp,eventTime,meta.ts"

# never create indexes from this service
export INFRA_PLANE_SCAN_INDEX_POLICY=never

```

## Used by

| Class | Method |
|-------|--------|
| `Universal_RepositoryImpl` | `ensureScanIndex` policy gate — per-request read via `ModuleManager.getEnvironment()` |

## Stored in

Not stored — evaluated against the live `LxEnvironmentInt` snapshot on every call.

## Notes

Per-call env key (st-16): read through `ModuleManager.getEnvironment()` so an
environment refresh is honored without a restart. **Not** part of the
all-or-nothing `infra-plane-performance` builder group. See
[../../../api/components/universal-repository.md](../../../api/components/universal-repository.md).
