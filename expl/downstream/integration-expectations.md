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
  owned-list call, and a universal-namespace probe.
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
- **Tokens endpoints** additionally use `Token-Owner`/`Id` headers
  (`Id` is itself SHA-256-hashed) and an `id` header rather than `?id=` —
  see [../../docs/api/interfaces/endpoints.md](../../docs/api/interfaces/endpoints.md).
- **Response envelope:** HTTP `200` with a JSON `ProcessingResult<T>` body
  (`success`, `message`, `data`, ...). Application failures are
  `success=false` payloads; HTTP error codes are reserved for transport-level
  problems (400/404/405).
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
```

## Related documentation

- [REST endpoint reference](../../docs/api/interfaces/endpoints.md) — all 37
  endpoints with params, bodies, and permission requirements.
- [Security model](../../docs/service/security-model.md) and
  [Secrets management](../../docs/service/secrets-management.md).
- [SDK consumer guide](../../docs/guides/integration/sdk-consumer.md).
- [Environment scenarios](../environment/) for booting a test instance.
