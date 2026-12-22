# Downstream integration expectations for infra-plane

infra-plane is the **server** side of the integration boundary. This directory
documents how an external caller talks to it; it does not contain a Maven
consumer project.

## Boundary: SDK repo owns the Maven consumer proof

The canonical Java/Maven consumer examples — `infra-plane-integration-sdk`
client builders (`RequestBuilders`, `InfraPlaneAdapter`), dependency
fragments, and Spring wiring — live in the **infra-plane-integration-sdk**
repository, not here. That repository owns the Maven-consumption proof for
the whole stack (core + infra-plane). Do not duplicate SDK examples under
`expl/`; see
[../../docs/guides/integration/sdk-consumer.md](../../docs/guides/integration/sdk-consumer.md)
for the boundary summary and the SDK documentation tree pointers.

`expl/consumer-maven/` is therefore **intentionally absent**: infra-plane is a
deployable service, not a library JAR, so there is no consumer-maven proof to
run from this repository.

## What this directory provides instead

- [rest-api.example.http](rest-api.example.http) — copy-adaptable `.http`
  request collection covering the status endpoint, collection CRUD reads, an
  owned-list call, a universal-namespace probe, and the newer universal
  endpoints: `upsert-by-id`, `increment-field`, `create-collection`, the
  time-range scan/count family (`fetch-ids-by-time-range`,
  `fetch-docs-by-time-range`, `count-by-time-range`), the `OwnedListPage`
  pagination variant of `fetch-owned-list`, and the GridFS binary family
  (`place-binary`, `fetch-binary`, `fetch-binary-metadata`,
  `exist-binary-by-id`, `remove-binary`).
- This file — the integration contract summary below.

## Integration contract summary

- **Transport:** embedded Spring Boot web server. Port is `MAIN_MODULE_APP_PORT`
  (default `8080`) when `MAIN_MODULE_CORE_AUTO_START=true`; otherwise Spring's
  default `server.port` `8080` applies and `/infra-plane/status` returns HTTP
  500. All routes mount under `/infra-plane` — no servlet context path.
- **Auth headers (every secured endpoint):**
  - `Request-Maker-Id` — id of a `Service_Model` document previously placed in
    the services collection; it identifies the caller.
  - `Auth-Clear-Key` — the caller's clear credential; the controller SHA-256
    hashes it (`AuthHashSupport.hashAuthClearKey` → core `Parse.toSha256`,
    lowercase hex) and only the resulting `authHashKey` reaches services.
- **Tokens endpoints** take the token id as an `?id=` query param on the CRUD
  routes; `approve-access-to-end-point` additionally uses `Token-Owner` and
  `Id` **headers**, where `Id` carries the raw clear token id (NOT hashed —
  token documents are stored under their raw `_id`) plus an `endPoint` query
  param — see [../../docs/api/interfaces/endpoints.md](../../docs/api/interfaces/endpoints.md).
- **Response envelope:** HTTP `200` with a JSON `ProcessingResult<T>` body
  (`success`, `message`, `data`, ...). Application failures are
  `success=false` payloads; HTTP error codes are reserved for transport-level
  problems (400/404/405) — **except** `GET /infra-plane/universal/fetch-binary`,
  which streams `application/octet-stream` on success and returns a non-2xx
  status (`403`/`404`/`400`/`500` by failure class) carrying the same
  `ProcessingResult` JSON envelope on failure.
- **Bootstrap prerequisite:** a caller cannot be authorized until its
  `Service_Model` (with `authHashKey` and granted `dataBases`/`collections`
  permissions) exists in MongoDB. Bootstrap the first service record through
  the SDK tooling or a controlled seed path before exercising secured calls.

## curl equivalents

```bash
# Status (unauthenticated)
curl -s http://localhost:8080/infra-plane/status

# Secured read
curl -s -G "http://localhost:8080/infra-plane/services/fetch-by-id" \
  --data-urlencode "id=example-service-id" \
  -H "Request-Maker-Id: example-service" \
  -H "Auth-Clear-Key: REPLACE_ME_CLEAR_KEY"

# Binary download (streams application/octet-stream; failures are non-2xx
# JSON ProcessingResult envelopes, not HTTP-200 error payloads)
curl -s -G "http://localhost:8080/infra-plane/universal/fetch-binary" \
  --data-urlencode "dataBaseName=infra_plane" \
  --data-urlencode "collectionName=services" \
  --data-urlencode "id=example-artifact-id" \
  -H "Request-Maker-Id: example-service" \
  -H "Auth-Clear-Key: REPLACE_ME_CLEAR_KEY" \
  -o artifact.bin
```

## Related documentation

- [REST endpoint reference](../../docs/api/interfaces/endpoints.md) — all 48
  endpoints with params, bodies, and permission requirements.
- [Security model](../../docs/service/security-model.md) and
  [Secrets management](../../docs/service/secrets-management.md).
- [SDK consumer guide](../../docs/guides/integration/sdk-consumer.md).
- [Environment scenarios](../environment/) for booting a test instance.
