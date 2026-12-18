# Consuming infra-plane from a service — the integration SDK

infra-plane is a REST service; Java consumers in the DP-3510 ecosystem do not
call it with raw HTTP. They use **`infra-plane-integration-sdk`**
(`io.github.dp-3510:infra-plane-integration-sdk`), the L1 integration layer
that boots on top of core (L0), wraps the infra-plane REST API into
`ProcessingResult`-returning request builders and response handling, and
registers its own terminal commands.

This page describes the boundary between the two repositories. The SDK's own
documentation is canonical for consumer-side details — do not duplicate it
here.

## Where the SDK docs live

The SDK repository (`DP-3510/infra-plane-integration-sdk`, public, Apache-2.0)
keeps a full docs tree mirroring this one:

- `infra-plane-integration-sdk/docs/guides/getting-started.md` — boot the SDK
  layer locally.
- `infra-plane-integration-sdk/docs/guides/configuration.md` — the
  infrastructure env families the SDK owns (`INFRASTRUCTURE_SERVER_*`,
  `IS_SERVICE`/`IS_SERVER`, `HAS_REMOTE_*`, `REMOTE_*`).
- `infra-plane-integration-sdk/docs/guides/integration/` — access-policy,
  remote-config, remote-report, and secrets-and-vault guides.
- `infra-plane-integration-sdk/docs/2.0.0/usage/http-integration.md` — the
  HTTP contract walkthrough; `docs/api/components/InfraPlaneAdapter.md` and
  `RequestBuilders.md` document the adapter surface.
- `infra-plane-integration-sdk/README.md` — artifact coordinates, Jackson 3
  note (`tools.jackson.databind.*` types in public signatures since
  `2.0.0-beta-01-SNAPSHOT`), and bootstrap behavior.

## The HTTP boundary this service exposes

Whatever client you use — the SDK or plain HTTP — the contract is the one
documented in [../../api/interfaces/endpoints.md](../../api/interfaces/endpoints.md):

- **Base path**: `/infra-plane` (no servlet context path); the embedded
  server binds `MAIN_MODULE_APP_PORT` (default `8080`) when core Phase 2 is
  enabled, otherwise Spring Boot's `server.port`.
- **Auth headers on every secured endpoint**: `Request-Maker-Id` (calling
  service id) and `Auth-Clear-Key` (clear credential, SHA-256-hashed
  server-side via `AuthHashSupport.hashAuthClearKey`). Two token endpoints
  carry extra material — see the endpoints page.
- **Response envelope**: every secured endpoint returns a serialized
  `ProcessingResult<T>` with HTTP `200`; application failures are
  `success=false` payloads (`logStatus` `SECURITY`/`ERROR`/`WARNING`/
  `EXCEPTION`), not HTTP error codes. Transport errors still surface as
  container `400`/`404`/`405`.
- **Permissions**: authorization is enforced in the `@Service` layer per
  collection (`READ`/`WRITE`/`DELETE` via `SecurityController`); tokens gate
  endpoint usage through `allowedServices[requestMakerId].allowedEndPoints`.

## Minimal integration checklist

1. Provision a MongoDB and start infra-plane per
   [../getting-started.md](../getting-started.md).
2. Create the calling service's `Service` entity and grant it collection
   permissions (`Permissions_Model`) — the `Request-Maker-Id` header must
   resolve to an authorized, `isActive` service.
3. For token-scoped access, create a `Token` and approve endpoint access via
   `GET /infra-plane/tokens/approve-access-to-end-point`.
4. In the consumer service, add the SDK dependency and let `L1AppStarter`
   boot it on core — follow the SDK's getting-started guide for the env
   families it requires (`INFRASTRUCTURE_SERVER_*`, credentials).

---

**Last verified:** 2.0.0-beta-01 — 2026-12-18
