# Critic verdict — focused re-check (round 2)

- Initiative: `spring-lifecycle-commands`
- Plan reviewed: `plan/spring-lifecycle-commands/PLAN.md` + `sections/{architecture-lifecycle,commands,verification}.md` + `STATUS.md` (revised 2026-12-19, post round-1 critics)
- Lens: focused re-check of round-1 findings only (ecosystem findings 1–4, completeness findings 1–3, new parallel-docs-step risk, test-style consistency). Prior verdicts: `reviews/critic-ecosystem.md` (CHANGES_REQUESTED), `reviews/critic-completeness.md` (CHANGES).
- Verdict: **APPROVED**

## Finding-by-finding resolution

### Ecosystem finding 1 (BLOCKING) — RESOLVED

The revised design reseeds all wiped secrets via BOTH controllers in boot order:

- `architecture-lifecycle.md:44-45` declares two `LxDataLoadControllerInt` fields — `coreDataLoadController` (`DataLoadControllerModule`) and `l2DataLoadController` (`L2DataLoadController`).
- `start()` step 3 (`architecture-lifecycle.md:73-91`) specifies the exact order: core `loadEnvSecrets()` → core `loadRemoteSecrets()` → L2 `loadEnvSecrets()` → L2 `loadRemoteSecrets()`, each failure aborting before `run()`.
- API verified against real code: `DataLoadControllerModule` is `public`, `implements LxDataLoadControllerInt`, constructor `DataLoadControllerModule(LxEnvironmentInt)` at `sdks/core/core/src/main/java/io/github/dp3510/core/loaders/DataLoadControllerModule.java:13-25`; its `loadEnvSecrets()`/`loadRemoteSecrets()` cover `KEY_STORE_PWD`/`TRUST_STORE_PWD`/Vault (`:40-70`, delegating to `NetworkSecretsEnvLoaderModule`, `VaultSecretsEnvLoaderModule`, `NetworkSecretsLoaderModule`). `L2DataLoadController(LxEnvironmentInt)` exists at `infra-plane/.../loaders/L2DataLoadController.java:30-34`. `LxDataLoadControllerInt` has exactly the four methods used (`interfaces/environment/LxDataLoadControllerInt.java:29-54`).
- Boot-order claim verified: `CoreStarterModule` loads core env secrets then remote secrets (`CoreStarterModule.java:~192-243`) before `L2AppStarterImpl` runs `L2DataLoadController.loadEnvSecrets()`/`loadRemoteSecrets()` (`L2AppStarterImpl.java:~54-72`). The plan's reseed mirrors the secrets portion of boot order; correctly skips `loadEnvData`/`loadRemoteData` (non-secret statics persist across restart by design).
- PLAN.md §3 (:31-34), §6 (:199-202), step `holder-module` outputs+acceptance (:331-346: "start() invokes core controller before L2 controller before run()"), hazard-table row 3, and `commands.md:80-83` are all consistent.

### Ecosystem finding 2 — RESOLVED

`removeStaleRepositoryModules()` (removeModule ×4) is now specified on BOTH paths:

- `stop()`: unconditional once the close attempt resolves, including the already-stopped WARNING path (`architecture-lifecycle.md:125-138`; "running it when already stopped is a safe heal"). `removeModule` idempotency verified at `ModuleManagerModule.java:371-399` (returns false when absent).
- Every `launch` failure path: `start()` step 4 and `launchInitial` both route through private `launch`, whose failure branch runs the cleanup before returning (`architecture-lifecycle.md:92-98, 113-114`; hazard-table row 2). Step `holder-module` acceptance (:345-346) requires it on `stop()` AND every launch failure path; `tests` step + verification.md cases 8/8b assert it.
- Repository self-registration verified: exactly four `addModule(X_RepositoryInt.class, this)` call sites in `repositories/implementations/`; `Universal_RepositoryImpl` does not self-register.

### Ecosystem finding 3 + completeness finding 2 — RESOLVED

Boot-failure contract is now explicit in three places:

- `architecture-lifecycle.md:107-114`: `launch` converts runner exceptions to error `ProcessingResult`; on `!getSuccess()` Main calls `ShutdownControllerModule.shutdown(1)` preserving today's fail-fast (`Main.java:65-68`); `clearSecrets()` NOT called on boot failure (same as today); module cleanup still runs.
- `main-wiring` step (`PLAN.md:353-358`, acceptance :364-368): `launchInitial` result checked, `shutdown(1)` on failure, `clearSecrets()` only on success and owned by the holder.
- Hazard-table row 11 (`architecture-lifecycle.md:268`).

Matches verified current behavior: `Main.main` catch → `shutdown(1)` (`Main.java:65-68`), `clearSecrets()` at `:54` skipped when `springBootStart` throws.

### Ecosystem finding 4 — RESOLVED

Corrected wording present in PLAN.md §4 (:104-109) and `architecture-lifecycle.md:213-222`: Spring Boot 4.2.0 (`infra-plane/pom.xml` parent) already defaults `server.shutdown=GRACEFUL` + `timeout-per-shutdown-phase=30s`; the `setDefaultProperties` pin is kept as redundant-but-harmless drift protection. PLAN.md §14 open question 1 narrowed to confirming the 30s bound only. Consistent.

### Completeness finding 1 (BLOCKING) — RESOLVED

Docs step split into `docs-registry` + `docs-narrative` (PLAN.md §11 :419-463). Coverage verified against real files (all 21 touched paths exist):

- `docs-registry` touches: `docs/operations/terminal.md` (verified stale: "16 registrations" at :31), `docs/reference/conventions/command-naming.md` (verified stale: I3 "15 commands" :44, I6 "16 registrations" :51), `docs/service/saved-entities.md`, `docs/testing/guarantees-registry.md` (Status vocabulary `covered`/`partial` verified at :22-34), `docs/2.0.0/components/README.md`, `docs/operations/README.md`, `CHANGELOG.md`. Acceptance explicitly requires the I2 prefix-family amendment for the `spring-` lifecycle family, I3/I6/I7 count updates, registry rows, and a guarantees-registry row with valid Status.
- `docs-narrative` touches: `docs/architecture/boot-sequence.md` (mermaid block verified at :17), `docs/architecture/README.md`, `docs/architecture/module-orientation.md`, `docs/2.0.0/getting-started.md`, `docs/guides/getting-started.md` (the completeness critic's flagged help-enumeration page), `docs/guides/configuration.md`, `docs/operations/known-issues.md`, and all four docker READMEs (`docker/README.md`, `docker/development/README.md`, `docker/production-balanced/README.md`, `docker/production-memory-bound/README.md`).
- Count arithmetic verified: `L1CommandSetter` currently has 15 `placeCommand` + 1 `replaceCommand` = 16 registrations; +2 commands → 18 total / 17 placeCommand — matches plan's "16→18, 15→17".

### Completeness finding 3 (footer example) — RESOLVED

`verification.md:132-136` now shows the required `**Last verified:** 2.0.0-beta-01 — <YYYY-MM-DD>` format and cites `check-freshness.py` rule 1.

### Completeness finding 4 (optional DEFAULT_PROPERTIES test) — RESOLVED

`SpringBootApplicationRunner.DEFAULT_PROPERTIES` is a package-private static `Map` (`architecture-lifecycle.md:190-194`); verification.md:51-54 requires a content assertion; `tests` step lists it.

## New-risk check: parallel docs steps

- Touches are file-disjoint (verified lists above; no shared path). No content dependency between them: help text is owned by `L1HelpCommand` (landed in `commands` step), not by either docs file; `terminal.md` verbatim-description sync is a docs-registry concern only.
- Both depend only on `tests` and read the landed code state — correct.
- Sizing: docs-registry = 7 files of registry/count edits; docs-narrative = 11 files but each is a small targeted edit (one-line docker notes, mermaid block update, footer refreshes). Acceptable for one fresh-context session each; not split-worthy.

## Test-style consistency (mandate item 7)

- Two hand-rolled recording `LxDataLoadControllerInt` fakes (interface has 4 methods — implementer stubs the two `load*Data` no-ops), fake `SpringApplicationRunnerInt` returning `AnnotationConfigApplicationContext`/`GenericApplicationContext`, `ModuleManager.resetForTests()`, `java.lang.reflect.Proxy` for repository-module assertions — all consistent with repo's JUnit-5/no-Mockito/fake-based style (`MongoDBSecrets_EnvLoaderTest` precedent, pom `useModulePath=false`, `-Werror`).
- Required cases cover both-layer order, per-step reseed failure abort, launchInitial no-reseed, launch-failure cleanup, stop-on-empty cleanup heal, concurrency serialization, null-holder command path, `DEFAULT_PROPERTIES`.

## Non-blocking observations (no action required)

1. Step `inputs` cite "sections/verification.md (gap inventory)" but verification.md contains no section literally named that; the inventory effectively lives in PLAN.md §6/§9. Cosmetic citation inaccuracy only — `touches` are explicit.
2. Boot nuance (verified, no hazard): real boot interleaves HTTP-client building between core env and remote secret loads (`CoreStarterModule` `buildCustomHttpClient` block); on restart the core HTTP clients persist and SSL config is unchanged, so secrets-only reseed is sufficient — correctly omitted from the plan.
3. `private volatile String[] launchArgs` field (`architecture-lifecycle.md:49`) preserves boot args for later `$ spring-start` — good catch by planner; `launchInitial` stores them.

## Open questions

None blocking. PLAN.md §14 open questions (30s bound confirmation, naming, optional jcstress) are properly deferred to the user and do not affect plan soundness.
