# Critic verdict — amendment 2026-12-18 (completeness & ecosystem correctness)

- Lens: COMPLETENESS + ECOSYSTEM CORRECTNESS of the 2026-12-18 amendment (PLAN.md §"Amendment 2026-12-18", sections/03, 04, 05; research/core-delta-feature-matrix.md, repo-parity-map.md, license-migration-map.md; STATUS.md).
- Reviewed plan version: amendment dated 2026-12-18, targeting core @646502d.
- Verdict: **CHANGES_REQUESTED**

## Blocking findings

### B1. No step rebuilds/installs core@646502d — N1 cannot go green

- Location: `sections/03-core-resync-features-license.md:8-25` (rb-16), PLAN.md:168 (N1).
- Evidence: rb-16's `touches` are only `infra-plane/src/**` + `Main.java`; nothing in the amendment builds core. The `~/.m2` `core-2.0.0-beta-01-SNAPSHOT.jar` was installed by rb-01 from a detached worktree @035aeac (STATUS.md:33); `/tmp/core-2.0-build` no longer exists (verified — directory absent). Every rb-16 acceptance item (13 interfaces subpackages, `LxDataLoadControllerInt`, `LxModuleSecInt`, execution engine, `LogStatus.CORE`, `getNetworkClient`) requires the @646502d artifact — none exist in the installed @035aeac jar. All feat-* steps inherit the same blocker.
- Correction: add an explicit first step (e.g. `rb-16a` or fold into rb-16): build + `mvn install` core from a clean checkout at `646502d` (core `dev` tip; `main`=`e9de3c8` merge containing it; dev tree clean except untracked `orch/` — verified `git status`). Record the build source/commit in STATUS.md like rb-01 did.

### B2. feat-01 is mis-scoped: its acceptance is already satisfied and its premise is wrong

- Location: `sections/03-core-resync-features-license.md:27-38`.
- Evidence:
  - `grep -rn "\.send(|HttpRequest\.newBuilder|sendAsync" infra-plane/src` → **zero hits**. The acceptance "0 direct `HttpClient.send`/`HttpRequest.newBuilder`" is already true today.
  - The only HTTP path is `loaders/remote/AdditionalSecrets_Loader.java:103-110` → core's `VaultServerAdapterModule.fetchSecrets(client, ...)`. At core@646502d that adapter already routes the send through `new NetworkRequestSenderModule(client).trySend(...)` (`core/src/main/java/io/github/dp3510/core/tools/adapters/VaultServerAdapterModule.java:83-85`) — i.e. infra-plane's egress already flows through `LxNetworkClientInt` machinery once rebuilt (B1).
  - Core is a read-only root; infra-plane cannot reroute the send inside the adapter, and reimplementing the Vault request locally would duplicate core's secret-handling abstraction (violates the polymorphic-modular-design rule — "never reimplement what the abstraction already provides").
  - The real, available delta: `setClient()` (`AdditionalSecrets_Loader.java:21-35`) hand-rolls the CUSTOM→DEFAULT→TRUST_EVERY_ONE fallback chain that core now exposes as `ModuleManager.getPreferredHttpClient()` (`core/core/.../ModuleManager.java:467`).
- Correction: rescope feat-01 to (a) replace `setClient()` with `ModuleManager.getPreferredHttpClient()` (or document why the explicit chain is kept), (b) verify-and-document that the Vault fetch already uses `NetworkRequestSenderModule`/`LxNetworkClientInt` via the adapter, (c) drop the "0 direct send" acceptance (already met) and the retry/timeout test requirement (that behavior is core's, tested in core). Alternatively convert feat-01 into a verify-only step inside rb-16.

## Major findings

### M1. STATUS.md was not updated for the amendment — stale step table will mislead resumed agents

- Location: `STATUS.md:27-55`.
- Evidence: step table still shows Wave-4 state (`doc-04a/04b/05` IMPLEMENTING, `expl-01`/`docker-01` PENDING) and contains none of rb-16, feat-01..05, lic-01, docs-06..11, tools-01, ci-01, expl-02, docker-02. PLAN.md:175-176 and sections/05:43-59 supersede doc-04*/expl-01/docker-01, but an agent resuming from STATUS.md alone could restart superseded work. (Crash-recovery note at STATUS.md:27 says implementers were relaunched.)
- Correction (orchestrator action before execution resumes): rewrite the step table and wave state for N1–N6, mark doc-04a/04b/05 + expl-01/docker-01 SUPERSEDED, record crashed-implementer dispositions.

### M2. doc-02/doc-03 "re-review, unchanged scope" leaves a known-stale env-var pointer page

- Location: `sections/05-expl-docker-ci.md:45-46`; artifact `docs/2.0.0/arguments/core/README.md` (doc-03 output, on disk).
- Evidence: the page claims to cover "all core-owned families" but omits `ROOT_PROTECTION_*` and the new HTTP-sender vars added in the 59-commit delta — `HTTP_REQUESTS_RETRY_*`, `HTTP_RESPONSE_AGGREGATE_MAX_BODY_BYTES`, `HTTP_BODY_READER_POOL_SIZE`, `*_HTTP_CLIENT_FALLBACK_ENABLED`, `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE` (matrix §API-delta item 8, §risks). Its `*_HTTP_CLIENT_*` wildcard arguably covers some, but `ROOT_PROTECTION_MODE`/`ROOT_PROTECTION_MAX_ACTIVE_TOKENS` (matrix:18,37) have no row at all.
- Correction: extend the doc-03 re-review scope (or assign to docs-11) to verify the pointer table against the @646502d var surface and add missing families. Note lic-01 item 6 (`sections/03:104`) edits this same file's GPL claim — sequence lic-01 after the re-review or merge the two edits into one step to avoid conflicting writes.

## Minor findings / open questions

- **m1. Consumer registry stores unevaluated.** Matrix lists `registerConsumerRegistryStore(LxRegistryInt)`/consumer NON-ROOT stores as "Low — optional" (matrix:38) and `WorkloadPerformanceProfile` as optional (matrix:78). Under the "use ALL core features" mandate no step even evaluates them. Recommend an explicit evaluate-and-document disposition (adopt or decline with reason) inside feat-02/feat-03 or a PLAN.md note, so "all features" is demonstrably covered or consciously declined.
- **m2. docs/2.0.0 live-vs-frozen trade-off.** The recorded decision (sections/04:8-11) keeps `docs/2.0.0/` live while core's `docs/\d*/` dirs are frozen archives; the copied `check-freshness.py` will exempt infra-plane's *live* 2.0.0 pages from `Last verified` enforcement permanently. Defensible, but docs-10/docs/development should record the accepted governance trade-off (or a manual review cadence).
- **m3. OWASP lane wording inconsistent.** PLAN.md:189: "OWASP lane only if pom security-scan profile exists"; sections/04:127-128 adds "or is cheap to add". Verified: infra-plane pom has NO `security-scan` profile → Trivy-only is the de-facto outcome. Tighten to match the recorded decision, or explicitly authorize porting core's profile block (`core/pom.xml:663-682`).
- **m4. expl-02 conditional vs docker-02 unconditional.** sections/05:18 makes `execution-module.env.example` conditional on feat-02 "if it lands"; docker-02 (sections/05:36-37) ships `execution.env.example` unconditionally. feat-02 is mandated, and `EXECUTION_MODULE_*` is parsed by `ExecutionModule` config regardless of workload adoption (matrix:14,29). Drop the conditional.

## Spot-checks that PASSED (factual claims verified against core @646502d)

- 13 interfaces subpackages — confirmed exactly: `core/interfaces/{commands,configuration,environment,execution,lifecycle,logging,modules,network,performance,progress,registry,security,terminal}`.
- `LxDataLoadControllerInt` returns `ProcessingResult<Boolean>` on all four methods — confirmed (`interfaces/environment/LxDataLoadControllerInt.java:29-54`).
- `LogStatus.CORE` exists and routes to core-events — confirmed (`tools/debugging/ProcessingResult.java:75,276`).
- `tools/docs/` inventory matches plan (check-docs.sh, check-freshness.py, check-links.py, check-mermaid.mjs, list-md-files.sh, package.json/lock, puppeteer-config.json, README.md) — confirmed.
- `LxWorkloadInt`/`LxTaskInt` exist in `interfaces/execution/`; `LxModuleSecInt`/`LxSecurityPolicyInt` in `interfaces/security/` — confirmed.
- `ModuleManager.getNetworkClient()` (:457), `getExecutionManager()` (:758), `resetForTests()` (:153), `getPreferredHttpClient()` (:467) — all confirmed.
- Flat-import claim: 34 hits across 24 files (plan said ~34/~20 — accurate).
- Terminal posture: `Main.java:32` `.startTerminal(false)` + `:42` `initTerminal()`; daemon-default is correct for a web service (JVM kept alive by Spring, not the terminal thread). Decision sound.
- feat-03 scope (LxModuleSecInt on own modules, SecurityController/Token_Model HTTP authz untouched) — sound; contracts exist.
- expl/consumer-maven skip — sound (service, not library; SDK owns consumer proof).
- lic-01 — all 8 items verified against actual files (GPLv2 LICENSE, pom `<licenses>` GPL block, README §License, AGENTS.md:3, docs/2.0.0/arguments/core/README.md:10 stale GPL claim, CHANGELOG gap). Complete vs license-migration-map.md §3.
- Execution-engine failure-policy decision (per-item continue matching existing loops) and lazy-init/no-bootstrap-wiring — consistent with matrix and existing `rl-*`/`pg-*` loop semantics. Sound.
- OWASP/Trivy/CI-SHA-pinning/docs-gate coverage in ci-01 — matches core ci.yml structure; infra-plane pom lacks security-scan → Trivy-only correct.

## Unverified assumptions

- Did not audit all 59 commits individually; relied on the three research reports plus targeted source checks.
- Did not run any build; B1 is inferred from artifact provenance (rb-01 @035aeac) + absence of a rebuild step, not from a failed compile.

## Required before approval

1. Add core@646502d build+install step ahead of rb-16 (B1).
2. Rescope or verify-only feat-01 per B2.
3. Orchestrator updates STATUS.md step table for N1–N6 and supersessions (M1).
4. Extend doc-03 re-review / docs-11 scope for the @646502d env-var surface; sequence lic-01's edit to `arguments/core/README.md` after it (M2).
5. Address minors m1–m4 (dispositions/wording), none individually blocking.

Another critique round is recommended after planner revision of B1/B2/M1/M2 — B2 in particular changes a step's substance, not just its wording.
