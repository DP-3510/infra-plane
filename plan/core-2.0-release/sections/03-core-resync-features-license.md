# Section 03 — Core re-sync, feature adoption, license (amendment 2026-12-18)

Basis: `research/core-delta-feature-matrix.md` (core @646502d, 59 commits past plan
baseline @035aeac) + `research/license-migration-map.md`. Supersedes the earlier
deferrals of execution engine / NetworkRequestSenderModule / full feature adoption —
user mandate 2026-12-18: "use all core's features".

## rb-16 — Core API re-sync to @646502d (BLOCKING)

- Fix all `io.github.dp3510.core.interfaces.*` flat imports → 13 subpackages
  (`commands`, `configuration`, `environment`, `execution`, `lifecycle`, `logging`,
  `modules`, `network`, `performance`, `progress`, `registry`, `security`,
  `terminal`) per matrix §4.1 mapping. ~34 sites / ~20 files.
- `core.main.ModuleManager` → `core.core.ModuleManager` (already done in rb-05/06 —
  verify no stragglers); `configs` → `modules` renames already done in rb-09a.
- Align `L2DataLoadController` to `LxDataLoadControllerInt` `ProcessingResult<Boolean>`
  contract (verify all four overrides).
- Decide + apply terminal posture: `Main.java` currently `.startTerminal(false)` then
  `initTerminal()` — with daemon default this is safe; verify explicit
  `initTerminal(false)` NOT needed (daemon = JVM can exit). Document choice.
- `SecretManagerModule` semantic changes (empty-key rejection, defensive-copy get):
  audit `MongoDBSetter` + vault loaders call sites; adjust only if behavior breaks.
- Acceptance: `grep -rn "core\.interfaces\.[A-Z]" infra-plane/src` → 0 flat imports;
  `mvn -B -ntp -f infra-plane/pom.xml clean verify` → BUILD SUCCESS; all tests green.
- touches: `infra-plane/src/**` (imports only + minimal semantic fixes), `Main.java`.

## feat-01 — NetworkRequestSenderModule adoption

- Migrate raw `HttpClient` remote-secret calls in `loaders/remote/AdditionalSecrets_Loader.java`
  (and any other direct HTTP call sites found by grep `HttpClient|HttpRequest`) to
  `ModuleManager.getNetworkClient().trySend(...)` (`interfaces.network.LxNetworkClientInt`).
- Preserve `ADDITIONAL_VAULT_SECRET_PATH`/`TOKEN` env contract and `VaultServerAdapterModule`
  usage where it already wraps the call — prefer routing through the network client only
  where a raw client is used directly.
- Map failures to `ProcessingResult` with `NetworkRequestStage` context in messages.
- Acceptance: 0 direct `HttpClient.send`/`HttpRequest.newBuilder` in infra-plane src outside
  documented exceptions; `mvn clean verify` green; new/updated tests for retry/timeout path.
- touches: `loaders/remote/**`, `setters/MongoDBSetter.java` (only if it does HTTP), tests.

## feat-02 — Execution engine adoption (user-mandated "all features")

- Implement `LxWorkloadInt`/`LxTaskInt` (+ processor contracts per
  `interfaces.execution.*`) for: `SavedServices`/`SavedConfigs`/`SavedReports`/
  `SavedTokens`/`SavedEntities` reload-all (`rl-*` commands), purge (`pg-*` commands),
  and `Universal_RepositoryImpl` chunked batch ops where they iterate large sets.
- Lazy init via `ModuleManager.getExecutionManager()` — NO bootstrap wiring changes.
- Choose `EXECUTION_MODULE_FAILURE_POLICY` deliberately (default fail-fast; per-item
  continue-on-error matches existing loop semantics — document choice).
- Progress: use existing progress-session APIs so `$`-command and HTTP-triggered runs
  emit nested bars (progress-bars rule).
- Concurrency: shared-state changes ship concurrency tests (jcstress optional here —
  feat-05 owns the profile).
- Acceptance: reload/purge paths execute through execution engine with metrics +
  cancellation tokens honored; `mvn clean verify` green incl. new tests; env vars
  documented in docs wave.
- touches: `commands/entities/**`, `tools/saved_entities/**`, `tools/QuickEntitiesAccess.java`,
  `repositories/implementations/Universal_RepositoryImpl.java`, new `execution/` or
  `workloads/` package per house layout, tests.

## feat-03 — Module security contract (`LxModuleSecInt`) — conditional scope

- Apply `LxModuleSecInt`/`LxSecurityPolicyInt` to infra-plane-owned registry modules
  (at minimum `InfraPlanePerformanceModule`) so root-registry protection covers them.
- Do NOT replace `SecurityController`/`Token_Model`/`ValidateAction` HTTP authz —
  document boundary explicitly.
- Evaluate custom token types only if a concrete privileged operation needs one;
  otherwise document why not.
- Acceptance: implemented modules expose security contract; unit tests for permit/deny;
  docs page (docs-08) records the boundary.
- touches: `modules/**`, `builders/env/modules/**`, tests.

## feat-04 — CORE log severity + access-log audit + test hooks

- Adopt `LogStatus.CORE` for service milestone events (bootstrap phases, module
  registration summary) per core convention.
- Evaluate `registerLogInterceptor`/audit-target APIs for HTTP access logging;
  implement only if it maps cleanly onto controller flow — else document deferral.
- Use `ModuleManager.resetForTests()` in tests where applicable.
- Acceptance: CORE-status usages compile and appear in `core-events.log` when file
  logging enabled; tests green.
- touches: `main/**`, `controllers/**` (only if interceptor adopted), tests.

## feat-05 — JCStress profile + scenarios

- Copy core's `-Pjcstress` Maven profile shape into `infra-plane/pom.xml`
  (jcstress-core 0.16, exec plugin, `src/test/java/.../jcstress`).
- Author scenarios for: `Saved*` entity caches (bounded size/idle TTL eviction under
  concurrent access), `QuickEntitiesAccess`, `AuthHashSupport` constant-time paths,
  and any new shared state from feat-02.
- Acceptance: `mvn -Pjcstress` compiles; at least the Saved-entities race scenario
  runs (results artifact gitignored like core's `jcstress-results-*.bin.gz`).
- touches: `infra-plane/pom.xml`, `src/test/java/**/jcstress/**`, `.gitignore`.

## lic-01 — Apache License 2.0 relicensing

Per `research/license-migration-map.md` §3 (verified against core's post-109e20b tree):

1. `LICENSE` — replace GPLv2 text with verbatim `core/LICENSE` (Apache-2.0).
2. `NOTICE` — append `Licensed under the Apache License, Version 2.0.`
3. `infra-plane/pom.xml` `<licenses>` — name `Apache License, Version 2.0`, url
   `https://www.apache.org/licenses/LICENSE-2.0.txt`, keep `repo` distribution.
4. `README.md` License section — Apache-2.0 link text.
5. `AGENTS.md:3` — `PUBLIC under the Apache License, Version 2.0.`
6. `docs/2.0.0/arguments/core/README.md` — fix stale `GPLv2` claim about core.
7. `CHANGELOG.md` — `- Relicensed from GPLv2 to the Apache License, Version 2.0.`
   under `## [2.0.0-beta-01]` → `### Changed`.
8. Repo-wide grep `GPL|GNU General Public|gpl-2.0` → 0 hits outside CHANGELOG history
   and plan/.
- Acceptance: greps clean; `mvn clean verify` green; fat JAR contains new LICENSE.
- touches: root files + pom + one docs page + CHANGELOG.
- NOTE: legal relicensing of a public repo is user-mandated (confirmed 2026-12-18);
  sole copyright holder, no third-party GPL code — clean.

---

## Revision r1 (post-critic r1 — completeness + sizing findings resolved)

### NEW step core-01 — Core rebuild + install @646502d (N0, BLOCKING, orchestrator-executed)

- `git -C /home/main/Projects/Repositories/own/sdks/core diff main dev` → EMPTY (verified
  2026-12-18: main@e9de3c8 merge tree == dev@646502d tree). Build from core `dev`
  working tree (clean except untracked `orch/`):
  `mvn -B -ntp -f /home/main/Projects/Repositories/own/sdks/core/core/pom.xml clean install`
- Guarantees ~/.m2 `core-2.0.0-beta-01-SNAPSHOT` provenance == @646502d (current jar
  dated 2026-12-18 00:46 presumed same code; rebuild removes doubt).
- Record jar sha256 + timestamp in STATUS.md. No commit in core repo (build only;
  `target/` gitignored).
- Acceptance: `mvn -B -ntp -f infra-plane/pom.xml dependency:tree -Dincludes=io.github.dp-3510:core`
  resolves 2.0.0-beta-01-SNAPSHOT; jar contains `interfaces/environment/LxSecretStoreInt.class`.

### rb-16 SPLIT

- **rb-16a — mechanical import sweep**: all flat `io.github.dp3510.core.interfaces.*`
  imports → 13 subpackages per matrix §4.1; `LxDataLoadControllerInt` four overrides
  return `ProcessingResult<Boolean>`; zero `core.interfaces.<Capital>` flat imports
  remain (`grep -rn "core\.interfaces\.[A-Z]" infra-plane/src` → 0). Compile may stay
  red on semantic issues — that's rb-16b.
- **rb-16b — semantic audit + green gate**: SecretManagerModule empty-key rejection +
  defensive-copy `get` audit at `MongoDBSetter`/vault loader call sites; terminal
  posture verify (`startTerminal(false)` + `initTerminal()` daemon default = JVM can
  exit — confirm no `initTerminal(false)` needed, document); `LogStatus.CORE`
  availability check; full `mvn clean verify` BUILD SUCCESS.
- touches: `infra-plane/src/**` only.

### feat-01 RESCOPED (was mis-scoped — zero raw HttpClient sites exist)

- Verified: only HTTP path is `VaultServerAdapterModule.fetchSecrets`, which at
  @646502d already wraps `NetworkRequestSenderModule.trySend` internally.
- Real delta: replace hand-rolled `setClient()` fallback chain in
  `loaders/remote/AdditionalSecrets_Loader.java` with
  `ModuleManager.getPreferredHttpClient()`; document the new network env surface
  (`HTTP_REQUESTS_RETRY_*`, `HTTP_RESPONSE_*`, fallback toggles) in docs-11.
- Acceptance: `getPreferredHttpClient()` used; `grep -rn "HttpClient" infra-plane/src`
  inventory documented (expected: only adapter/setter wiring); tests green.

### feat-02 SPLIT (was oversized)

- **feat-02a — spike**: ONE workload end-to-end — pick smallest reload path
  (e.g. `SavedTokens`/`rl-saved-tokens` or one purge command): implement
  `LxWorkloadInt`/`LxTaskInt`/processor per `interfaces.execution.*`, lazy
  `getExecutionManager()`, progress session + cancellation token honored, metrics
  emitted. Prove pattern; document chosen `EXECUTION_MODULE_FAILURE_POLICY`
  (per-item continue matching existing loop semantics).
- **feat-02b — remaining Saved\* workloads**: all `rl-*`/`pg-*` commands +
  `SavedServices.reloadAll` etc. on the proven pattern.
- **feat-02c — universal batch**: `Universal_RepositoryImpl` chunked ops as
  execution tasks ONLY where iteration is large; small ops stay synchronous —
  implementer justifies per op.
- Each sub-step: concurrency tests for new shared state; `mvn clean verify` green.
- NEW evaluation bullet (completeness M-minor): assess
  `ModuleManager.registerConsumerRegistryStore(LxRegistryInt)` for Saved* caches —
  adopt only if it maps cleanly; record decision in STATUS either way.
  Assess `WorkloadPerformanceProfile` registration for feat-02 workloads — adopt
  if API is straightforward, else document deferral.

### feat-03 addition

- Explicitly evaluate `registerConsumerRegistryStore` + `WorkloadPerformanceProfile`
  outcomes (cross-ref feat-02 note) and record decisions.

### feat-05 tightened

- Acceptance pins smoke flags: `mvn -Pjcstress -Djcstress.iters=1 -Djcstress.time=50`
  (or profile's equivalent properties) compiles AND the Saved-entities race scenario
  executes once; results artifact matches `.gitignore` `jcstress-results-*.bin.gz`.

### lic-01 corrections

- Acceptance FIXED: remove "fat JAR contains LICENSE" (false — core's own jar has
  none; root LICENSE is not a Maven resource). Replace with: `LICENSE` file ==
  `core/LICENSE` byte-identical (`diff -q`), pom `<licenses>` shows Apache-2.0,
  repo grep `GPL|GNU General Public|gpl-2.0` → 0 hits outside CHANGELOG history/plan/.
- Item 6 (`docs/2.0.0/arguments/core/README.md` stale GPLv2 claim) REASSIGNED to the
  doc-02/doc-03 re-review (they own the arguments/ tree; avoids same-file collision
  and the stale-env-var gap found by critic M2: that page also lacks
  `ROOT_PROTECTION_*` and `HTTP_REQUESTS_RETRY_*`/fallback/body-reader families vs
  @646502d — re-review must update it against latest core docs).
- Ordering: lic-01 lands in N3 AFTER feat-05 (avoids pom.xml conflict on
  `<licenses>` vs jcstress profile — sequential waves make this automatic).
