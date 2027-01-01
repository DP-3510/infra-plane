# st-16 review — Scan-index creation policy (P4, D6=allowlist)

- Step: st-16 — "Scan-index creation policy (P4)" — implementation stage, review round 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/repositories/implementations/Universal_RepositoryImpl.java`
  — env-key constants + comments (lines 92–122), `ensureScanIndex` (1114–1154),
  `scanIndexCreationSkipReason` (1161–1203), `markScanIndexSkipWarned` (1209–1219),
  scan call site (1034), count call site (330–332), `performanceConfig()` fallback
  (~1554).
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/repositories/UniversalScanRepositoryTest.java`
  — full `git diff` (+145 lines): setUp env pin + 6 new tests + `setScanIndexEnv` helper.
- Follow-up pins (orchestrator-approved touches expansion):
  `UniversalCountByTimeRangeRepositoryTest.java:55-59` (untracked new file, read directly),
  `UniversalServiceScanTest.java` diff (+7 lines),
  `UniversalServiceCountByTimeRangeTest.java:61-65` (untracked new file, read directly).
- Spec: `plan/infra-audit-hardening/sections/step-decomposition.md` st-16 entry;
  `sections/remediation-design.md` P4 (lines 614–633); STATUS.md D6 line 187
  (default = `allowlist`).
- Precedent: `security/SecurityController.java:130-158` (ADMIN_DATABASES per-call
  env read + fail-closed exception pattern — st-16 mirrors it exactly).
- `modules/InfraPlanePerformanceModule.java` — `getScanIndexCacheMaxSize()` (line 227),
  no-arg default 1024 (line 84); builder range check `>=1 or -1` (builder line 139).

## Commands run (reviewer-produced evidence)

- `mvn -B -ntp -f ./infra-plane/pom.xml test -Dtest='UniversalScanRepositoryTest,UniversalCountByTimeRangeRepositoryTest,UniversalServiceScanTest,UniversalServiceCountByTimeRangeTest' -DfailIfNoTests=false`
  → **Tests run: 59, Failures: 0, Errors: 0 — BUILD SUCCESS** (self-run, this session).
  Test output visibly shows the policy-skip WARNING firing once per key.
- Wave-gate `mvn clean verify` reported GREEN by orchestrator (not re-run — full-suite cost).

## Findings

No blocking findings. All nine assigned checks verified:

1. **Policy matrix correct.** `scanIndexCreationSkipReason` (1161–1203): `auto` →
   create; unset/blank/`allowlist` → FIELDS membership check (trimmed comma-separated
   entries, `equals(timeField)` — dotted paths like `meta.ts` match verbatim, pinned
   by test); `never` → skip; ANY other non-empty value → skip with reason naming the
   bad value (fail-closed); env-eval exception → skip "policy evaluation failed".
   `environment == null` → auto is a documented defensive dead-path (core always
   registers EnvironmentModule; verified consistent with SecurityController precedent).
2. **Per-call env read honors rb-modules.** `ModuleManager.getEnvironment()` is
   invoked on every `ensureScanIndex` cache-miss (line 1165) — no caching of the
   decision; the `policyIsReadPerCallSoAnEnvChangeTakesEffectImmediately` test proves
   never→auto takes effect on the next call on the same repository instance.
3. **Map bounds honest.** `ensuredScanIndexes` capped by
   `SCAN_INDEX_CACHE_MAX_SIZE` (line 1143–1146): overflow stops caching so the
   idempotent `createIndex` re-issues next call — exactly the P4 spec text
   ("on overflow stop caching new markers … repeated calls acceptable, documented").
   `warnedScanIndexSkips` is additionally bounded by the same knob (1209–1219);
   overflow stops recording so extra keys re-warn per call — bounded RAM, honest
   repeat. Re-issue-on-overflow is spec-sanctioned, not a defect.
4. **Skip path keeps scan/count alive.** Skip returns
   `success(WARNING,…,true)` first time / `success(INFO,…,true)` after — both
   non-error, so `scanByTimeRange` (1034) and `countByTimeRange` (330) proceed
   unindexed. Verified live: 59/59 tests pass including count-path tests.
5. **One-time WARNING dedup correct.** `warnedScanIndexSkips` is a
   `ConcurrentHashMap.newKeySet()`; `markScanIndexSkipWarned` returns true only for
   the first warn per indexKey; second+ calls get INFO "(warning already emitted)".
6. **st-22 interplay correct.** `countByTimeRange` shares `ensureScanIndex` — under
   skip it counts unindexed with the same WARNING semantics; under auto the
   once-per-key cache is shared (st-22 review already verified the 1-createIndex
   sharing; unchanged by st-16).
7. **Env-pin follow-ups minimal and correct.** All three files pin
   `INFRA_PLANE_SCAN_INDEX_POLICY=auto` via
   `ModuleManager.setEnvironment(EnvironmentModule.of(Collections.singletonMap(...)))`
   in `setUp` after `resetForTests()` — identical mechanism, imports only, zero
   assertion or production changes. Coverage not weakened: the pins restore the
   pre-st-16 behavior those tests were written against; the new policy modes are
   covered by UniversalScanRepositoryTest's own matrix.
8. **Tests cover all modes + bound.** +6 tests: never-skip+scan-executes (incl.
   repeat-scan stays skipped), unset→allowlist default with empty FIELDS,
   allowlist creates only listed fields incl. dotted `meta.ts`, unrecognized
   fail-closed, per-call env reload, and `CACHE_MAX_SIZE=1` bound (uncached
   overflow key re-creates, cached key does not — 3 createIndex attempts asserted).
   `auto` mode is covered by the pinned setUp + all pre-existing index-ensure tests.
9. **Style conforms.** DP-3510 conventions: ProcessingResult returns, exceptions
   caught at method boundary, honest comments documenting bounds/semantics, kebab
   env keys, `Locale.ROOT` lowercase, no secrets, no new shared mutable state beyond
   the two bounded concurrent sets.

## Non-blocking observations

- The WARNING→INFO dedup branch and the env-evaluation-exception fail-closed branch
  are not directly asserted in tests (the two-scan never-policy test exercises the
  second call but asserts only success/no-createIndex, not the LogStatus downgrade).
  Behavior verified by code inspection; acceptable residual.
- `markScanIndexSkipWarned` has a benign check-then-act race: two threads on the same
  new key can both emit the one-time WARNING. Duplicate WARNING under race is
  harmless and consistent with the file's documented racy-first-access semantics.
- The `size() < max` → `putIfAbsent`/`add` sequence can overshoot the cap by the
  in-flight concurrency degree; still bounded (never O(history)) and the overflow
  path degrades honestly.
- In `scanIndexCreationSkipReason`'s catch, the `ProcessingResult.error(...)` result
  is discarded without logging — identical to the ADMIN_DATABASES precedent
  (SecurityController.java:153-157), so consistent, though the underlying exception
  detail is lost in both places.

## Follow-up review required?

No — single-round approval. Recommend the orchestrator proceed; wave-gate `mvn
clean verify` already reported green covering this diff.
