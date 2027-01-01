# st-30 review — TLS-disabled boot warning + stats line

- Step: st-30 (implementation stage, review round 1)
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- `plan/infra-audit-hardening/sections/step-decomposition.md` `### Step st-30` (lines 537-549) and `remediation-design.md` S2-safe-now.
- `git status` / `git diff` of the working tree; st-30's owned surface isolated from already-approved st-07 (stats knobs/per-call env rows) and st-31 (SpringBootApplicationRunner pins + `defaultPropertiesPinServerLimits` test).
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/SpringRuntimeModule.java` — full diff: +35 lines, `reportTransportTlsState()` called inside `launch()` after every successful `runner.run(...)` (line ~408), so it fires on boot (`Main.java:89 launchInitial`), `spring-start`, and `restart` (`performStart` → `launch`).
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/status/InfraPlanePerformanceStatsCommand.java` — `TLS_ENABLED` row via `effectiveTlsState()`; prints on both REGISTERED and NOT_REGISTERED paths.
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/modules/SpringRuntimeModuleTest.java` — 3 new launch tests + shared `runWithCapturedOutput` helper.
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/commands/status/InfraPlanePerformanceStatsCommandTest.java` — 3 new TLS row tests (UNKNOWN/false/true).
- Read-only ecosystem verification: `sdks/core/core/src/main/java/io/github/dp3510/core/modules/NetworkModule.java` (`SSL_ENABLED` public final field, no-arg ctor = false), `sdks/core/.../core/ModuleManager.java:338` (`getNetworkModule()` null-safe via `getModule`), `sdks/core/.../setters/SslSetterModule.java:26-34` (Tomcat `ssl.setEnabled(networkModule.SSL_ENABLED)` — the flag IS the effective transport TLS state, no invented detector), `sdks/core/.../modules/DebuggingModule.java:29-33` (defaults: INFO off, MESSAGE on, WARNING on — both emitted statuses are boot-visible).
- `sdks/core/.../tools/debugging/ProcessingResult.java` — constructor emits the log line; discarded-result logging is the codebase norm; `success(LogStatus.WARNING, ...)` precedent exists (`L1CommandSetter.java:29`, `SavedEntitiesReloadTask.java:206`).

## Reviewer-produced verification

- Ran `mvn -B -ntp -f ./infra-plane/pom.xml test -Dtest='SpringRuntimeModuleTest,InfraPlanePerformanceStatsCommandTest'` myself: **SpringRuntimeModuleTest 23/23 PASS, InfraPlanePerformanceStatsCommandTest 9/9 PASS** (surefire reports). Matches the implementer's claim; `mvn clean verify` remains deferred to the orchestrator wave-gate per pipeline convention.
- Live log output during the test run shows the TLS lines actually emitted (`Transport TLS state cannot be determined ...`, `Transport TLS is disabled/enabled`).

## Acceptance check

1. **Warning path exists and is honest about what it reads** — PASS. Reads `ModuleManager.getNetworkModule().SSL_ENABLED`, the exact flag `SslSetterModule` wires into the embedded Tomcat connector; three honest states: disabled → WARNING naming plaintext + Auth-Clear-Key exposure, enabled → MESSAGE (INFO is default-gated off, correctly avoided), module absent → WARNING "cannot be determined" rather than guessing false.
2. **`mvn clean verify` green** — targeted suites self-verified green (32/32); full verify is wave-gate scope, consistent with every prior step.
3. **Stats `tlsEnabled` line** — PASS as `TLS_ENABLED` = `"true"`/`"false"`/`"UNKNOWN"`, informational only (ownership table line 95 marks it st-30's, not a knob).
4. **No invented detector / no accessor gap** — PASS; core accessor exists and was verified in source.

## Findings

No blocking findings.

## Non-blocking observations

1. The absent-NetworkModule case emits a WARNING ("cannot be determined") rather than staying silent. Spec required a WARNING only for the disabled case, but warning on unknown is the honest fail-visible choice for a security audit and matches the stats row's UNKNOWN semantics; acceptable.
2. `runWithCapturedOutput` swaps global `System.out`/`System.err`; safe under surefire's sequential default but would be fragile if parallel test execution is ever enabled. Same pattern already used by st-31-approved tests.
3. st-30 and st-31 share `SpringRuntimeModuleTest.java`; the additions are cleanly separable (st-30: TLS launch tests + `runWithCapturedOutput`; st-31: `defaultPropertiesPinServerLimits`) and st-31's round-2 review already confirmed no scope bleed.

## Re-review required?

No. Step approved; wave-gate `mvn clean verify` remains the orchestrator's pending verification for the whole initiative.
