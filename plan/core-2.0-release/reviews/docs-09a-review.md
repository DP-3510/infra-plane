# Review — docs-09a (REST endpoint reference), round 1

- **Step:** docs-09a — REST endpoint reference (`docs/api/interfaces/endpoints.md`)
- **Stage:** N4 docs parity
- **Review round:** 1
- **Date:** 2026-12-18
- **Reviewer:** independent (did not implement)

## Verdict: APPROVED

## Evidence inspected (produced by reviewer, not reused)

1. **Full read** of `docs/api/interfaces/endpoints.md` (243 lines) and both touched
   index pages (`docs/api/README.md`, `docs/api/interfaces/README.md`).
2. **Independent endpoint enumeration:** `grep -rn "Mapping"` over
   `infra-plane/src/main/java/io/github/dp3510/infra_plane/controllers/` plus full
   read of `modules/EndPointModule.java` path constants.
   - Count: Base 1 + Services 5 + Configs 7 + Tokens 6 + ServiceReports 8 +
     Universal 10 = **37 endpoints** — doc's claim is exact; plan's "~43" was high,
     as the page honestly states. No missed or extra endpoints; every
     `@*Mapping`/`@RequestMapping` path resolves through `EndPointModule` constants
     to the documented `/infra-plane/...` routes.
3. **Spot-checks against controller + service source (>8 endpoints, all 6
   controllers):**
   - `Services_Controller` — all 5 endpoints: GET exist/fetch-by-id (`?id=` query),
     POST place, PUT replace-by-id (`@RequestBody Service_Model`), DELETE
     remove-by-id; all take `Request-Maker-Id` + `Auth-Clear-Key` headers.
   - `Configs_Controller` — all 7 incl. `fetch-owned-by-id` and
     `fetch-owned-list`; `Configs_Service` calls
     `hasPermittionForActionInCollection` READ/WRITE/DELETE (:40,:56,:73,:89,:106),
     `hasAccessForConfig` (:123), `isServiceAuthorized` (:138) — matches doc.
   - `ServiceReports_Controller` — all 8 incl. PUT
     `replace-content-by-id` with `@RequestParam("id")` + `@RequestBody
     Map<String,Object>`; service uses `hasAccessForServiceReport` READ (:125) /
     WRITE (:168), `isServiceAuthorized` (:140); fetchOwnedById denial is
     `LogStatus.WARNING "Access denied."` — doc's WARNING note accurate.
   - `Tokens_Controller` — all 6; `id` travels via `@RequestHeader("id")`
     (exist/fetch/remove), `approve-access-to-end-point` takes headers
     `Token-Owner` + `Id` + query `endPoint`, and `Id` is hashed via
     `AuthHashSupport.hashHeaderValue` (Tokens_Controller.java:104-118);
     `Tokens_Service.approveAccessToEndPoint` → `isAuthorizedTokenUsage` (:122).
   - `Universal_Controller` — all 10 (6 POST + 4 PUT; remove verbs are POST as
     documented); `grep -c 'RequestParam("dataBaseName")'` = 10 — every endpoint
     carries caller-supplied `dataBaseName`/`collectionName`; bodies are `String`,
     `List<String>`, `Document`, `List<Document>` per doc; `Universal_Service`
     routes every verb through `hasPermittionForActionInCollection` on the named
     namespace (:37,:54,:72,:90,:109,:127,:146,:164,:184,:202).
   - `Base_Controller` — `@GetMapping("/status")` returns plain `String` via
     `Base_Service.status()`, no headers, no auth — doc accurate.
4. **Quirk verification:**
   - `ServiceReports_Service.fetchOwnedList` (~lines 135-155): authorized branch
     builds the filtered list but control always falls through to
     `ProcessingResult.error(LogStatus.SECURITY, "Access denied.")` — always-error
     quirk confirmed exactly as documented.
   - `Universal_Controller.java:23` carries the literal comment
     `// TEMPORALLY NO SECURE LAYERS` — confirmed at the cited line.
   - Tokens `id`-in-header quirk confirmed in source.
5. **Transport claims:** `EndPointModule.ROOT_END_POINT = "/infra-plane"`;
   `MAIN_MODULE_APP_PORT` default `8080` at core
   `builders/env/modules/NetworkModuleBuilder.java:26,63`; no servlet
   context-path found in `infra-plane/src/main/resources` or java — doc's
   "no servlet context path" claim holds.
6. **Docs gate (own evidence):** `bash tools/docs/check-docs.sh` → **EXIT 0**:
   markdownlint 61 files 0 issues; check-links OK (3 pre-existing
   KNOWN-VIOLATION for planned `docs/2.0.0` pages, unrelated); check-mermaid OK
   (7 blocks); check-freshness OK (24 scanned, 25 exemptions).
7. **Footers/index consistency:** `**Last verified:** 2.0.0-beta-01 — 2026-12-18`
   present on endpoints.md and both READMEs; `docs/api/README.md` and
   `docs/api/interfaces/README.md` correctly mark endpoints.md "landed
   (docs-09a)".

## Findings

None blocking.

## Non-blocking observations

- The page's conventions section states `logStatus` values "seen on this surface"
  include `INFO/WARNING/ERROR/SECURITY/EXCEPTION`; spot-verified WARNING and
  SECURITY paths exist (fetchOwnedById WARNING, fetchOwnedList SECURITY). INFO/ERROR/EXCEPTION
  follow the `ProcessingResult` contract — reasonable, not exhaustively re-proven.
- `AuthHashSupport.hashAuthClearKey` delegates to core `Parse.toSha256`; the
  "lowercase hex" parenthetical was not re-verified inside core's `Parse`, but the
  hash-then-service flow is confirmed.

## Follow-up

No re-review required. Step may be marked DONE; docs-09b may proceed.
