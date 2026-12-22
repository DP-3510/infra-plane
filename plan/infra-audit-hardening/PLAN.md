# PLAN — infra-audit-hardening

- Slug: `infra-audit-hardening`
- Created: 2026-12-22
- Last updated: 2026-12-22
- STATUS: IN_REVIEW

## 1. Goal and outcome

Audit-driven hardening of the infra-plane service: fix every confirmed
security, concurrency, and performance defect found by the four research
audits; add API improvements only where they carry proper security
coverage; repair surface drift (docs/presets/tests). Outcome: a
`main-dev` tree that is locally verified (`mvn verify` + docs gate green)
with all changes committed locally by concern — never pushed.

## 2. Confirmed scope and non-goals

Scope (user-confirmed at intake):

- Full-repo audit → remediation of findings in
  `research/{api-security,concurrency,performance,surface-drift}-audit.md`.
- API improvements allowed; EVERY API (existing or new) must be covered
  by present security or gain the needed security tools.
- Optimization; find and fix ALL possible concurrency problems.
- Surface drift: stale docs counts, missing preset env files, legacy CRUD
  test gaps.
- Branch `main-dev`, local commits only.

Non-goals:

- No push, PR, or merge (each requires separate explicit user request).
- No BC breaks without explicit approval (decision-gated items D1–D12).
- No multi-instance cache-coherence redesign (documented limitation).
- No SDK-repo changes (new-endpoint SDK builders are follow-up work in
  `infra-plane-integration-sdk`, out of write scope).
- Auth-protocol redesign (nonce/HMAC/salted hashes/token enforcement) is
  documented-only this initiative — BC veto (D3).

## 3. Current-state constraints (evidence in research/)

- 47 REST endpoints across 6 controllers; every endpoint except
  `/status` performs ≥ `isServiceAuthorized`; universal endpoints check
  per-collection READ/WRITE/DELETE (api-security-audit.md).
- HIGH: management-collection writes (`/services|configs|service-reports|
  tokens` place/replace/remove) gated only by collection-level grants —
  privilege-escalation path (Services_Service.java:61-91).
- HIGH: `Auth-Clear-Key` travels cleartext; secrecy depends on core
  `NetworkModule.SSL_ENABLED`; token system advisory only; no
  rate-limit/lockout/filters (api-security-audit.md §S2).
- HIGH concurrency: `ServiceReports_Service.replaceContentOfOwnedById`
  mutates the live cached model before persistence
  (ServiceReports_Service.java:165-168).
- MED-HIGH: `MongoDBModule` ~10 public static non-volatile fields torn
  during `$ rb-modules` reload.
- HIGH perf: `collectionExistenceCheck` runs `listDatabaseNames()` +
  `listCollectionNames()` on EVERY repository call
  (MongoDBSetter.java:253-270).
- HIGH perf: `Saved*` caches run an O(n) eviction sweep per access;
  auth path calls `contains()`+`get()` per request.
- MED: unbounded `*-many` request lists; client-driven permanent index
  creation; unordered `bulkWrite` partial commits; find-then-write TOCTOU
  in 4 entity repos; secrets as `String` in loaders.
- Drift: docs claim "18 infra-plane env vars" (real: 20) in 5 places;
  `docker/env-presets/*` ship 9 env files vs compose's 11 `env_file`
  refs (missing `network.env`, `clients.env`); zero tests on legacy CRUD
  stack + `SecurityController` ownership methods.
- Verified clean: endpoint inventory matches docs exactly; all 20 app +
  152 core env vars present in presets/docs; no dead app vars; in-memory
  fakes implement all `*RepositoryInt`s; compose config valid; docs
  freshness/link gates green.

## 4. Conventions implementation must follow

- DP-3510 style (Appendix A of protocol): `ProcessingResult<T>` returns,
  try/catch `EXCEPTION` boundaries, `LogStatus` vocabulary, no
  streams/lambdas/var/records/`Optional`/enhanced-for in production code,
  4-space indent, `catch`/`else` on new line, one-param-per-line
  signatures, UPPER CASE section comments, import header sections.
- Spring: `@RestController`/`@Service`/`@Repository`, constructor
  injection into `private final`, NO `@Autowired`.
- Secrets in `char[]` only; constant-time compares; no secrets in
  logs/toString.
- Every new env tunable: configurations module + env builder +
  `*-stats` command + verified reload path (protocol §7).
- New `*RepositoryInt` methods must be mirrored in in-memory test impls
  in the same step.
- Concurrency changes ship with tests; jcstress scenarios where the
  repo has them (`src/test/java/.../jcstress`, `-Pjcstress` profile).
- Docs describe landed code only; touched pages get accurate "Last
  verified"; docs gate stays green.

## 5. Proposed structure

Remediation design (fix shapes, per-finding):
`sections/remediation-design.md` — security S1–S7, concurrency C1–C9,
performance P1–P7, API proposals A1–A7, decision ledger D1–D12.

Ops/verification/publication detail:
`sections/verification-ops-publication.md`.

Step list: `sections/step-decomposition.md` — 37 step blocks (36 ids
st-01…st-36, st-15 split into st-15a/b) in 3 groups; st-16/st-17/st-19/
st-20 BLOCKED pending user decisions.

## 6. Ecosystem integration

- Read-only verified: SDK `EndPointModule` mirrors server constants;
  SDK calls 20 universal endpoints + owned-read paths + token approve;
  SDK does NOT call `/status`, `/services/*`, or management CRUD.
  QRE consumes a subset via `InfraPlaneAdapter`.
- Contract sync surfaces for any endpoint change: server
  `EndPointModule` ↔ SDK `EndPointModule` (read-only; changes =
  escalation), `docs/api/interfaces/endpoints.md`,
  `expl/downstream/rest-api.example.http`, `presets/infra-plane/*.json`,
  docker env surfaces, CHANGELOG.
- New-endpoint SDK builders = follow-up in SDK repo (out of scope).
- Upstream parity: core `main-dev` env surface (152 vars) already
  verified in presets/docs by surface-drift audit.

## 7. Data contracts

- `authHashKey` stripping from REST responses changes the
  `Service_Model` response shape — decision D12 + SDK impact check.
- Token `_id` convention (raw vs SHA-256) unresolved — blocks token
  endpoint normalization (D5) and Tokens tests.
- New endpoints (`count-by-time-range`, paginated `fetch-owned-list`)
  reuse the universal request/response envelope; security = READ on the
  target collection, same as sibling endpoints.
- `@ControllerAdvice` envelope normalization is envelope-only; HTTP
  status mapping deferred (D7).
- Remote-config/report surfaces unchanged.

## 8. Deployment plan

- New env knobs land in `InfraPlanePerformanceModule` (or a security/api
  module if user prefers — open question) with presets +
  `expl/environment` + docs per-var pages updated in the same change.
- `docker/env-presets/*`: add missing `network.env` + `clients.env`
  (recommended fix; alternative = document intentional omission).
- `docker compose config` must stay green per preset.

## 9. Control and operational surface

- Stats output owned per the step-decomposition knob-ownership table:
  builder-parsed knobs via `InfraPlanePerformanceModule` +
  `*-stats` command (st-07), per-call-read env keys
  (`INFRA_PLANE_ADMIN_DATABASES`, `INFRA_PLANE_MANAGEMENT_WRITERS`,
  `INFRA_PLANE_SCAN_INDEX_POLICY`, `INFRA_PLANE_SCAN_INDEX_FIELDS`) as
  stats rows (st-07), `tlsEnabled` line (st-30), conditional
  `INFRA_PLANE_AUTH_LOCKOUT_*` (st-20, only if D4=implement).
  Deferred: Mongo pool knobs (P7), bulk-ordering (code-only), servlet
  caps (constants, not knobs).
- Scan-index policy becomes env-gated (`auto`/`allowlist`/`never`,
  default per D6).
- Auth-failure lockout env-gated counter (D4/D8).
- Management-write allowlist `INFRA_PLANE_MANAGEMENT_WRITERS`
  (fail-closed default per D1).

## 10. Step decomposition

See `sections/step-decomposition.md` (authoritative, r1-revised). Summary:

- Group A (independent foundation, parallel-safe): st-01, st-03, st-07,
  st-08, st-09, st-21, st-31, st-32, st-34.
- Group B (dependent + decision-gated): st-02, st-04, st-05, st-06,
  st-10, st-11…st-15b, st-29, st-18, st-23, st-17 (D1/D2), st-22, st-16
  (D6), st-19 (D5), st-20 (D4/D8), st-30.
- Group C: st-24/st-35/st-36 tests, st-25 jcstress, st-26 docs,
  st-27 config-audit, st-28 publication (local split commits by concern:
  security / concurrency / performance / api / tests / docs+config).

## 11. Verification plan

Exact commands (verified from pom.xml/ci.yml/tools/docs):

- Prereq: `mvn -B -ntp -f /home/main/Projects/Repositories/own/sdks/core/core/pom.xml clean install -DskipTests` (core SNAPSHOT into ~/.m2).
- Full gate: `mvn -B -ntp -f infra-plane/pom.xml clean verify` (surefire + JaCoCo, `-Xlint:all -Werror`).
- Focused: `mvn -B -ntp -f infra-plane/pom.xml test -Dtest=<Class>`.
- jcstress: `mvn -B -ntp -f infra-plane/pom.xml verify -Pjcstress -Djcstress.iters=1 -Djcstress.time=50` (smoke; verdicts reported, not gated).
- Docs gate: `npm ci --prefix tools/docs` then `bash tools/docs/check-docs.sh`.
- Docker: `cd docker/java-21 && docker compose config --quiet`.
- Whitespace: `git diff --check`.
- Wave gates: focused `test -Dtest=` + `git diff --check` before
  dependent waves; full `verify` + docs gate at stage end.
- Note: internal branches get no CI — local verify + docs gate is the
  de-facto bar.

## 12. Publication plan

- Branch: `main-dev` (already checked out; work directly on it).
- Commits: split by concern, short capitalized sentence ending with a
  period; order implementation → tests → docs/config.
- Local commits only; NO push/PR/merge without explicit user request.
- `plan/` is never committed.

## 13. Open questions (user decisions required — gate items)

Decision ledger in `sections/remediation-design.md` §5 (D1–D12).
Blocking step execution:

- D1/D2 — management-write allowlist default (deny-all recommended) +
  scope (allowlist now recommended).
- D5 — token `_id` convention (raw id + `@RequestParam` recommended).
- D4/D8 — auth-failure lockout + transport auth filter (implement
  recommended).
- D6 — scan-index policy default (`allowlist` vs `auto`).
- D7 — HTTP status mapping (envelope-only recommended).
- D9 — `/status` payload (keep + document recommended).
- D10 — bulk ordering (`ordered(true)` + committed counts recommended).
- D11 — `MongoDBModule` field removal (remove recommended).
- D12 — `authHashKey` field type (keep String recommended).
- D3 — auth-protocol hardening (document-only recommended; BC veto).
- env-presets: add missing `network.env`/`clients.env` (recommended).
- New-knob module placement: extend `InfraPlanePerformanceModule` vs new
  security/api module.
