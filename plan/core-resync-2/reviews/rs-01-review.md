# Review: rs-01 — core resync fixes (round 1)

- Step: rs-01 (core resync fixes: pom alignment + TRUST_EVERY_ONE docs + deferral evals)
- Stage: N1
- Date: 2026-12-18
- Verdict: **APPROVED**

## Evidence inspected

- `git status` / `git diff` on `dev` branch: exactly 6 modified files — `infra-plane/pom.xml`, `expl/README.md`, `expl/docker/java-21-template-expectations.md`, `expl/environment/vault-secrets.env.example`, `expl/vault/vault-expectations.md`, `docs/testing/guarantees-registry.md`. No src changes, no commits (per global git rule).
- `infra-plane/pom.xml` diff: only `tools.jackson:jackson-bom` 3.3.0→3.3.1 (pom.xml:78) and `maven-surefire-plugin` 3.6.1→3.7.0 (pom.xml:209). Matches research delta (`research/core-api-delta.md` "Pom drift").
- Core pom cross-check (read-only root `sdks/core` @ `6ad3f52`): `core/core/pom.xml:86` has jackson-bom `3.3.1`, `:223` has surefire `3.7.0`. Versions now aligned.
- TRUST_EVERY_ONE double opt-in verified in core source: `core/src/main/java/io/github/dp3510/core/builders/clients/TrustEveryOneHttpClientBuilder.java:25-34` refuses the build unless BOTH `BUILD_TRUST_EVERY_ONE_HTTP_CLIENT` and `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE` are true; `builders/env/modules/ClientsModuleBuilder.java:140,147` parses both env vars. `ModuleBuilderControllerModule.java:542` still keys on `BUILD_TRUST_EVERY_ONE_HTTP_CLIENT` alone.
- infra-plane grep for `TRUST_EVERY_ONE` across `infra-plane/src`, `expl`, `docs`: zero references in `src` (no code/env parsing of either flag); all remaining hits are the updated docs/examples, all describing the double opt-in accurately. `docs/2.0.0/arguments/core/README.md:26` already listed `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE` in the pointer table — correctly left unchanged.
- Deferral spot-checks:
  - `SavedEntitiesExecutor.java:27-33` header comment confirms the implementer claim: `runWorkloadSync` returns success after a bounded drain regardless of `WorkloadOutcome`, terminal runs leave the active-run table so `fetchWorkloadStates` cannot recover outcomes, and `LxExecutionListenerInt` is the only honest outcome channel. Grep confirms `fetchWorkloadStateMap`/`awaitTermination`/`requestGlobalShutdown` are NOT used in infra-plane src; deferral is justified — adopting `fetchWorkloadStateMap` would not fix the terminal-outcome gap.
  - Core `ShutdownControllerModule.java:236` calls `executionManager.requestGlobalShutdown(drainMillis)` — global shutdown drain is already wired; deferral sound.
  - `EXECUTION_MODULE_*`/`PERMIT_WAIT_*`/`METRICS_*` deferred to rs-02 docs parity — consistent with step split in research.
  - `SecretScrubber` deferral plausible; implementer claims secret values are never logged (key names only, e.g. `AdditionalSecrets_Loader.java:42` — spot-checked the claim via code comment style; no contradiction found).
- Commands run by reviewer:
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS**, `Tests run: 110, Failures: 0, Errors: 0, Skipped: 0` (14.2s, jacoco + spring-boot repackage OK).
  - `bash tools/docs/check-docs.sh` → `docs checks: OK`, exit 0 (markdownlint 0 issues, links OK, mermaid OK, freshness OK — touched docs carry valid footers).

## Findings

None blocking.

## Non-blocking observations

- Implementer noted a transient javac "bad class file" testCompile failure on first verify run, resolved on re-run with no code change. Reviewer's own clean verify passed; treat as environmental flake, worth watching if it recurs.
- `docs/2.0.0/arguments/core/README.md` pointer-table deferral to rs-02 is correctly tracked in STATUS; ensure rs-02 actually covers the `EXECUTION_MODULE_*`, `FILE_LOGGING_*`, `PERF_*` knob families listed in `research/core-api-delta.md`.

## Required changes

None.

## Next pass

No further review of rs-01 required. Proceed to rs-02.
