# Critic verdict — ecosystem-correctness lens

- **Initiative:** `infra-audit-hardening`
- **Plan version reviewed:** PLAN.md + sections/*+ research/* as of 2026-12-22 (STATUS: IN_REVIEW)
- **Lens:** ECOSYSTEM CORRECTNESS (core SDK APIs, Spring patterns, SDK/QRE consumption claims, DP-3510 conventions, dependency/version assumptions)
- **Verdict:** `CHANGES_REQUESTED` — two required revisions (one factual claim error affecting a decision-gated step, one §7 env-knob wiring gap); everything else verified accurate.

## Verified-accurate claims (spot-check evidence)

- Spring Boot parent **4.2.0**: `infra-plane/pom.xml:10-11` (`spring-boot-starter-parent` 4.2.0). Plan's caution to re-verify relaxed-binding names for P6 (remediation-design.md:650-653) is correct and necessary.
- Core dependency **`io.github.dp-3510:core:2.0.0-beta-01-SNAPSHOT`**, unpublished, built from `sdks/core/core/pom.xml:10` — matches PLAN §11 prereq and ci.yml flow.
- `ModuleManager.getEnvironment()` returns `LxEnvironmentInt`: `sdks/core/core/src/main/java/io/github/dp3510/core/core/ModuleManager.java:263`; interface at `.../interfaces/environment/LxEnvironmentInt.java`. The `ADMIN_DATABASES` per-call env-read precedent is real: `infra-plane/.../security/SecurityController.java:33-35,58-63`.
- `ModuleManager.getNetworkModule()` exists (`ModuleManager.java:338-339`); `NetworkModule.SSL_ENABLED` is a `public final boolean` (`modules/NetworkModule.java:11`) — the S2 boot-warning "accessor TBD" is resolvable; no gap.
- `ProcessingResult` API surface matches plan usage: `success(...)`, `error(LogStatus, String)` etc. at `tools/debugging/ProcessingResult.java:148-261`.
- SDK consumption claims verified: SDK `EndPointModule` (`infra-plane-integration-sdk/.../modules/EndPointModule.java`) has exactly **20 UNIVERSAL constants** + configs/service-reports owned-read + tokens approve — matching PLAN §6 "20 universal endpoints + owned-read paths + token approve". SDK never references `/status`, `/services/*` CRUD, or token CRUD paths.
- `Auth-Clear-Key` cleartext header confirmed: SDK `BaseRequestsBuilder.java:58-59`.
- QRE consumes via `InfraPlaneAdapter` and `ChunkedFetchSupport` — both exist in `apps/quant-research-engine/.../tools/loaders/` and `simulations/storage/repositories/`.
- `SpringBootApplicationRunner.DEFAULT_PROPERTIES` exists (`modules/SpringBootApplicationRunner.java:19-22`) — P6 pin mechanism is real.
- Driver API usage correct: `BulkWriteOptions().ordered(false)` at `Universal_RepositoryImpl.java:327,399`; `DeleteResult.getDeletedCount()` already used at `:678`; `MongoCredential.createCredential(user, source, char[])` signature claim correct.
- Style claims verified: grep over `src/main` shows streams/lambdas/`var`/`record`/`Optional` appear only in comments — the "no streams/lambdas/var/records" convention is real and the plan enforces it.
- No `@Autowired` anywhere in `infra-plane/src/main` — constructor-injection convention claim accurate.
- `@Sensitive` exists on `Service_Model` (`models/service/Service_Model.java`) as cited.
- No `spring-security` dependency in pom — the custom `OncePerRequestFilter` approach (A6) needs no new dependency; consistent.
- jcstress profile exists in pom (`pom.xml:~247-316`, `jcstress-core` test-scoped) — st-25 commands plausible.
- `ProcessingResult`-in-200 contract and `binaryErrorResponse` envelope precedent (`Universal_Controller.java`) consistent with A4 scope.

## Findings (ordered by severity)

### 1. MEDIUM — st-19/D5 "SDK doesn't call these endpoints" is inaccurate for the token surface; approve endpoint IS an SDK contract

- **Plan locations:** `sections/step-decomposition.md:336-349` (st-19 goal + acceptance "SDK doesn't call these — verified"); `sections/remediation-design.md:195-212` (S4), `:727-732` (A5), `:762` (D5).
- **Evidence:** The SDK **does** call the token surface: `AdditionlRequestsBuilder.java:29-60` builds `GET {ROOT}/tokens/approve-access-to-end-point?endPoint=...` with headers `Token-Owner` and `Id` (clear token id), exposed via `InfraPlaneAdapter.approveAccessToEndPoint` (`InfraPlaneAdapter.java:653-689`). The server side SHA-256-hashes the `Id` header (`Tokens_Controller.java:112-116` per plan citation). D5's two options both touch this endpoint's semantics: option (a) "raw `_id` everywhere, deprecate hashing in approve" changes what the server does with the `Id` header; option (b) "hashed `_id` everywhere" keeps hashing but changes stored-doc convention. The plan's blanket "SDK doesn't call token CRUD" is true only for CRUD — the approve endpoint is inside the normalization scope and its `Id`/`Token-Owner` header names + GET+query-param transport are an SDK-visible contract.
- **Required revision:** In st-19 and D5, explicitly enumerate the approve endpoint's SDK contract (method GET, `?endPoint=` query param, `Token-Owner` + `Id` headers carrying clear values) and state per-option compatibility: does the server change break `InfraPlaneAdapter.approveAccessToEndPoint`? If header names/semantics or the hash convention change in a way the SDK can't satisfy, mark it an SDK-repo follow-up/escalation (consistent with PLAN §6 "contract sync surfaces"). Fix the acceptance line to "SDK calls only `approve-access-to-end-point` on the token surface — verified; CRUD endpoints uncalled".

### 2. LOW-MEDIUM — §7 env-knob wiring incomplete for per-call-read knobs (st-16, st-17)

- **Plan locations:** `sections/step-decomposition.md:290-320` (st-16/st-17 `touches`/`outputs`); `sections/remediation-design.md:82-87` (allowlist "SHOULD still be printed by stats command"); PLAN §9 expects ~8 `*-stats` outputs.
- **Evidence:** `INFRA_PLANE_SCAN_INDEX_POLICY`, `INFRA_PLANE_SCAN_INDEX_FIELDS`, and `INFRA_PLANE_MANAGEMENT_WRITERS` are read per call via `ModuleManager.getEnvironment()` (ADMIN_DATABASES precedent — verified `SecurityController.java:58-63`). Reload works for free, but protocol §7 / the plan's own conventions require every new tunable to have a stats command printing EVERY effective value plus docs/expl/preset surfaces. st-16/st-17 `touches` omit `commands/status/*StatsCommand.java` and their acceptance criteria don't require stats output; st-26 covers docs/presets but no step owns the stats rows. (Note: `INFRA_PLANE_ADMIN_DATABASES` itself lacks a stats row today — surface-drift §3.4 flags this as a known gap; don't repeat it.)
- **Required revision:** Add explicit acceptance to st-16 and st-17 (or a dedicated step): effective values of `INFRA_PLANE_MANAGEMENT_WRITERS`, `INFRA_PLANE_SCAN_INDEX_POLICY`, `INFRA_PLANE_SCAN_INDEX_FIELDS` printed by a stats command (`iperf-stats` extension or new `*-stats`), with `L1CommandRegistrationTest` updated if a new command is added. Consider also closing the pre-existing `ADMIN_DATABASES` stats gap in the same step since the mechanism is identical.

### 3. LOW — A4 proposes a `record` for the error envelope, contradicting the no-records convention

- **Plan location:** `sections/remediation-design.md:711-713` — "a small `ErrorResponse` record/POJO consistent with `ProcessingResult` JSON".
- **Evidence:** The plan's own conventions (remediation-design.md:20-22; PLAN §4) prohibit `record` in production code; grep confirms the codebase has none. "record/POJO" leaves the forbidden option open.
- **Required revision:** Specify POJO (or reuse an existing response type) — delete the `record` alternative.

### 4. LOW (observation, no revision required) — st-03/st-04 intermediate-compile risk is acknowledged but worth recording

- st-03 removes `MongoDBModule`'s public static fields while st-04 migrates ~15 call-site files; the plan already allows merging them at execution time (step-decomposition.md:104). Since publication is by concern (not per step), an uncompilable intermediate state is acceptable — just ensure STATUS.md records the merge if it happens. No change needed.

## Open questions / unverified assumptions

- The "47 endpoints / 6 controllers" count and per-file line citations come from the research audits; I verified the structural claims (controllers exist, mapping annotations present, SDK surface) but did not recount every endpoint — acceptable residual risk.
- `server.tomcat.*`/`server.max-http-*` property names under Spring Boot 4.2 are explicitly deferred to implementation (P6) — correct handling; no action.
- `MongoWriteException` vs `DuplicateKeyException` exact driver type for C4 is flagged "verify at impl" — reasonable.

## Required revisions before approval

1. Fix the SDK-consumption claim in st-19/D5/S4/A5 per Finding 1 (enumerate approve-endpoint contract + per-option compatibility).
2. Add stats-command + acceptance wiring for the three per-call env knobs per Finding 2.
3. Change "record/POJO" to POJO-only per Finding 3.

After planner revision addressing findings 1–3, a focused re-review of those edits should suffice; no full re-audit needed.
