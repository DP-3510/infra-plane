# INFRA_PLANE_ADMIN_DATABASES

## Name

`INFRA_PLANE_ADMIN_DATABASES`

## Type

**String** — comma-separated allowlist entries.

## Category

Universal endpoint security (collection provisioning)

## Required when

Optional, but the `POST /infra-plane/universal/create-collection` endpoint
**fails closed**: when the variable is unset, empty, or does not match the
requested namespace, every create-collection call is denied with a
`SECURITY` `ProcessingResult` — regardless of the caller's service document.

## Default

Unset — nothing is allowed.

## Purpose

Server-side allowlist gating `POST /infra-plane/universal/create-collection`.
The endpoint provisions physical MongoDB namespaces on demand, so it cannot
reuse the per-collection `Permissions_Model` ACL (the target collection does
not exist yet and no `Service_Model` grant could match it). Instead the
caller must still pass `SecurityController.isServiceAuthorized` (valid
`Request-Maker-Id` + matching `Auth-Clear-Key` hash on an active service)
**and** the requested `(dataBaseName, collectionName)` must match an
allowlist entry:

| Entry form | Permits |
|------------|---------|
| `*` | every database and collection |
| `dbName` | every collection inside `dbName` |
| `dbName.collectionName` | exactly that one collection |

Entries are comma-separated, whitespace around entries is ignored, and empty
entries are skipped. Matching is exact (case-sensitive); there is no glob or
regex syntax beyond the literal `*`.

The variable is read per request through `ModuleManager.getEnvironment()`,
so an environment refresh (`$ env-edit` / `$ rb-modules`) is honored without
a restart. It is **not** part of the all-or-nothing
`infra-plane-performance` builder group — a malformed value simply matches
nothing and denies.

## Example

```bash
# allow provisioning only inside the research database, plus one exact
# collection in the infrastructure database
export INFRA_PLANE_ADMIN_DATABASES="quant_research_reports,infrastructure.model_artifacts"

# or open provisioning to every namespace (use with care)
export INFRA_PLANE_ADMIN_DATABASES="*"
```

## Used by

| Class | Method |
|-------|--------|
| `SecurityController` | `hasPermittionToCreateCollection` → `isNamespaceAllowedForCreation` — per-request read via `LxEnvironmentInt.get` |

## Stored in

Not stored — evaluated against the live `LxEnvironmentInt` snapshot on every
call.

## Notes

Introduced for the universal `create-collection` endpoint (Proposal B,
Q-IP-2 resolution: env allowlist rather than a new `Permissions_Model`
value). The endpoint remains `POST`-only and returns the standard
`ProcessingResult<String>` envelope; denials are `SECURITY` "Access
denied." Operator reference:
[../../usage/rest-api.md](../../usage/rest-api.md) and
[../../../api/interfaces/endpoints.md](../../../api/interfaces/endpoints.md).
