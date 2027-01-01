# REST API contract — infra-plane `2.0.0-beta-01-SNAPSHOT`

The wire contract of the infra-plane REST surface for the 2.0.0 line. The
per-endpoint tables (method, path, headers, params, body, response payload,
required permission) are the evergreen canonical reference at
[../../api/interfaces/endpoints.md](../../api/interfaces/endpoints.md); this
page records the release-line contract those tables describe.

## Base path and port

- All endpoints live under the root prefix **`/infra-plane`**
  (`EndPointModule.ROOT_END_POINT`); there is no additional servlet context
  path.
- The embedded Tomcat port is **`server.port` (Spring default `8080`)** when
  `MAIN_MODULE_CORE_AUTO_START=false` (the default) — the core network module
  is not built, so `MAIN_MODULE_APP_PORT` is not consulted. With
  `MAIN_MODULE_CORE_AUTO_START=true`, `SslSetterModule` applies
  `MAIN_MODULE_APP_PORT` (default `8080`) instead. See
  [../getting-started.md](../getting-started.md) §4.
- `GET /infra-plane/status` reports service health but answers **HTTP 500**
  under the default `MAIN_MODULE_CORE_AUTO_START=false` because
  `Base_Service.status()` dereferences the absent network module — see
  [../known-issues.md](../known-issues.md).

## Authentication headers

Every secured endpoint binds two request headers before the service layer runs:

| Header | Meaning |
|--------|---------|
| `Request-Maker-Id` | Caller service identifier; resolved to a `Service_Model` whose `authHashKey` authorizes the call |
| `Auth-Clear-Key` | Caller secret; hashed with `AuthHashSupport.hashAuthClearKey` (SHA-256, lowercase hex) and compared against the stored `authHashKey` |

`GET /infra-plane/status` is the only endpoint that binds neither header.
Tokens endpoints additionally take the token `id` as an **`id` header** (not a
query parameter); `approve-access-to-end-point` also takes `Token-Owner`, and
its `Id` header carries the **raw clear token id** (token documents are stored
under their raw `_id` — `AuthHashSupport.hashHeaderValue` is retained but no
longer called by production code). Details:
[../../api/interfaces/endpoints.md](../../api/interfaces/endpoints.md).

## Response envelope

Every endpoint except `GET /infra-plane/universal/fetch-binary` returns a
`ProcessingResult<T>` serialized as the response body. Application-level
outcomes — including authorization denials — are reported **inside the body
with HTTP 200**; there is no `@ResponseStatus` anywhere. `fetch-binary` is the
pinned exception: success streams `application/octet-stream` with HTTP 200 and
every failure returns a non-2xx status (`403`/`404`/`400`/`500` by failure
class) carrying the same `ProcessingResult` JSON envelope. Container-level
transport errors still surface as HTTP 400/404/405. Consumers must inspect
the result payload's success/status fields, not just the HTTP status.

## Endpoint groups (48 endpoints, 6 controllers)

| Group | Root | Endpoints | Notes |
|-------|------|-----------|-------|
| Status | `/infra-plane` | 1 | `GET /status` — unauthenticated; HTTP 500 under default auto-start config |
| Services | `/infra-plane/services` | 5 | `exist-by-id`, `fetch-by-id`, `place`, `replace-by-id`, `remove-by-id` |
| Configs | `/infra-plane/configs` | 7 | adds `fetch-owned-by-id`, `fetch-owned-list` (ownership-scoped reads) |
| Tokens | `/infra-plane/tokens` | 6 | `approve-access-to-end-point` is the token-usage oracle; `id` travels in a header |
| Service reports | `/infra-plane/service-reports` | 8 | adds `replace-content-by-id`; `fetch-owned-list` currently always returns an error payload — documented quirk |
| Universal | `/infra-plane/universal` | 21 | arbitrary `dataBaseName`/`collectionName` namespaces; many-id batch variants chunked by `INFRA_PLANE_UNIVERSAL_BATCH_SIZE`; adds the cursor-paged `fetch-ids-by-time-range`/`fetch-docs-by-time-range` scan pair (default page size `INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE`); adds the GridFS binary family (`place-binary`, `fetch-binary`, `fetch-binary-metadata`, `exist-binary-by-id`, `remove-binary` — uploads capped by `INFRA_PLANE_BINARY_MAX_BYTES`, `fetch-binary` is the one GET exception streaming `application/octet-stream`); adds idempotent `create-collection` (optional `{"indexes":[...]}` body) gated by the `INFRA_PLANE_ADMIN_DATABASES` env allowlist instead of the per-collection ACL; adds the atomic single-round-trip writes `upsert-by-id` (`replaceOne` upsert) and `increment-field` (atomic `$inc` returning the new value); adds `count-by-time-range` (range `countDocuments` sharing the scan's index ensure); the service layer enforces permissions on every operation (the former `// TEMPORALLY NO SECURE LAYERS` comment is removed) |

## Breaking change on this line

All five `GET .../fetch-all` endpoints were removed as unbounded reads and now
return 404: `/services/fetch-all`, `/configs/fetch-all`, `/tokens/fetch-all`,
`/service-reports/fetch-all`, `/universal/fetch-all`. Scoping replacements:
`fetch-by-id` everywhere, `fetch-owned-*` on `/configs` and
`/service-reports`, and `fetch-many-by-id` (POST) on `/universal`. See
[../migration.md](../migration.md) and the root [CHANGELOG](../../../CHANGELOG.md).

## Related

- [../arguments/](../arguments/) — per-variable boot contracts for this line
- [../../service/security-model.md](../../service/security-model.md) — granular
  access: permission matrix, ownership approvals, token usage chain
- [../../guides/integration/sdk-consumer.md](../../guides/integration/sdk-consumer.md)
  — SDK-side consumption of this contract
