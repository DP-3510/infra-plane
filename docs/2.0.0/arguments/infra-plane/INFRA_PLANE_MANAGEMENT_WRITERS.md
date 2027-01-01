# INFRA_PLANE_MANAGEMENT_WRITERS

## Name

`INFRA_PLANE_MANAGEMENT_WRITERS`

## Type

**String** — comma-separated service-id allowlist.

## Category

Universal endpoint security (management writes)

## Required when

Optional, but the management-write endpoints **fail closed**: when the variable is unset, empty, or does not list the caller's service id, every gated write is denied with a `SECURITY` `ProcessingResult` — regardless of the caller's `Permissions_Model` grants.

## Default

Unset — nothing is allowed.

## Purpose

Server-side allowlist gating the **management writes** on the four fixed
collections: `POST`/`PUT` `place` and `replace-by-id` on
`/infra-plane/services`, `/infra-plane/configs`, `/infra-plane/service-reports`,
and `/infra-plane/tokens`. The caller must still pass
`SecurityController.isServiceAuthorized` (valid `Request-Maker-Id` +
matching `Auth-Clear-Key` hash on an active service) **and** hold the
collection's WRITE permission **and** appear in this allowlist — entries are
comma-separated service ids (`Service_Model.id`), whitespace around entries
is ignored, empty entries are skipped, matching is exact
(case-sensitive) — **there is no wildcard or allow-all value**: `*` (or any
other non-id entry) simply matches no service id and denies.

## Example

```bash
# only the two operator services may mutate management collections —
# there is NO wildcard or allow-all value; every permitted service id
# must be listed explicitly
export INFRA_PLANE_MANAGEMENT_WRITERS="ops-admin,ops-bootstrap"

```

## Used by

| Class | Method |
|-------|--------|
| `SecurityController` | `hasPermittionForManagementWrite` → `isServiceListedForManagementWrite` — per-request read via `LxEnvironmentInt.get` |

## Stored in

Not stored — evaluated against the live `LxEnvironmentInt` snapshot on every call.

## Notes

Introduced by the infra-audit-hardening initiative (st-17/st-17b): the
collection ACL alone let any service holding a WRITE grant mutate the
management planes, so an env allowlist was added as a second, fail-closed
gate. There is deliberately **no wildcard**: `*` is not special-cased and
matches nothing. The variable is read per request through
`ModuleManager.getEnvironment()`, so an environment refresh is honored
without a restart. It is **not** part of the all-or-nothing
`infra-plane-performance` builder group — a malformed value simply matches
nothing and denies. See [../../../api/interfaces/endpoints.md](../../../api/interfaces/endpoints.md).
