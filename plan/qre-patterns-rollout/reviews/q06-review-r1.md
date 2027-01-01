# Review — q06-auth-hash-sweep (round 1)

- Step: q06-auth-hash-sweep
- Stage: implementation → review r1
- Date: 2026-12-13
- Verdict: **APPROVED**

## Evidence inspected

- Spec: `plan/qre-patterns-rollout/sections/05-auth-clear-key-hash-sweep.md` (read in full),
  `PLAN.md` step q06 (~line 307), `STATUS.md` implementer report + deviation log.
- New file: `infra-plane/src/main/java/io/github/dp3510/infra_plane/tools/AuthHashSupport.java` (full read).
- Diffs: `git diff` on all five controllers (Configs, ServiceReports, Services, Tokens, Universal) — full diff read for Configs/ServiceReports/Services/Universal; Tokens diff + HEAD comparison for `approveAccessToEndPoint`.
- Original (HEAD) `Tokens_Controller.java:97` confirmed via `git show`: it passed
  `Parse.toSha256(authClearKey).getData()` AND `Parse.toSha256(id).getData()` unchecked.
- Reviewer-run acceptance greps (own evidence):
  - `grep -rn "toSha256" .../controllers/` → **0 hits**.
  - `grep -rc "hashAuthClearKey" .../controllers/` → Configs 8, ServiceReports 9, Services 6,
    Tokens 7, Universal 11 = **41**; plus 1 `hashHeaderValue` at Tokens_Controller:125.
  - `grep -rn "Parse\." .../controllers/` → 0 hits (unused `Parse` import removed from all 5).
  - `grep -rn -A1 "hashAuthClearKey(authClearKey)" .../controllers/` → 41/41 followed by
    `if (!authHashResult.getSuccess())`; `authHashResult.getData()` used exactly 41 times;
    `idHashResult.getData()` used once (Tokens_Controller:129).
  - `grep -rn "toSha256" infra-plane/src/main/java -l` (excluding controllers) → only
    `tools/AuthHashSupport.java` itself.
  - `// TEMPORALLY NO SECURE LAYERS` marker preserved verbatim at `Universal_Controller.java:24`.
- Reviewer-run build: `mvn -B -ntp -f infra-plane/pom.xml verify` → **BUILD SUCCESS**,
  `TestInfrastructureSmokeTest` 2/2 green (own evidence, not reused from implementer).

## Findings

### Blocking — none.

### Spec conformance — verified

- Every endpoint hashes exactly once via `AuthHashSupport.hashAuthClearKey`, checks
  `authHashResult.getSuccess()`, returns `ProcessingResult.error(authHashResult.getLog())`
  on failure, and passes `authHashResult.getData()` to the service — the uniform pattern
  from spec §2.2. Identical SHA-256 hex reaches services on the success path
  (same underlying `Parse.toSha256`); no auth semantics change for valid keys.
- Error paths trigger only where the old unchecked `.getData()` could yield null/garbage
  or where the header was null/empty — exactly the "already-broken path" tightening the
  spec §2.2 sanctions ("flag in review; acceptable because the old path was undefined").
- `AuthHashSupport.hashAuthClearKey` matches spec §2.1 verbatim in behavior (null/empty
  check, `getSuccess()` check, EXCEPTION catch), with params split one-per-line per
  DP-3510 formatting. `// CONSTRUCTORS` / `// OTHER` section comments present;
  `ProcessingResult<T>` returns throughout; no exceptions thrown; English messages with
  square-bracketed values.

### Deviation — `hashHeaderValue` (justified, correctly implemented)

- Spec counted ~41 `toSha256(authClearKey)` sites, but acceptance demands **0**
  `toSha256` hits in `controllers/`. `Tokens_Controller` `approveAccessToEndPoint`
  (HEAD line 97) also hashed the `Id` header via unchecked
  `Parse.toSha256(id).getData()`. Leaving it would fail acceptance; routing a non-auth
  value through `hashAuthClearKey` would mislabel it. The generic
  `hashHeaderValue(value, variableName)` is the minimal correct fix: same checked-result
  contract, same `Parse.toSha256` → identical hash value reaches
  `tokensService.approveAccessToEndPoint(...)` in the same argument position.
- Failure path now returns explicit ERROR instead of propagating a possibly-null hash —
  same spec-sanctioned tightening as the auth-key path. Deviation is within step scope
  (same new file, same sweep goal) and was disclosed in STATUS.md deviation log.

### OQ-4 marker — preserved

`// TEMPORALLY NO SECURE LAYERS` comment untouched on `Universal_Controller` class
declaration (line 24); spec §3 scope boundary respected.

## Non-blocking observations

- Every successful hash logs `LogStatus.INFO` ("Auth clear key hashed successfully."),
  adding one log line per REST call. This is verbatim from the spec §2.1 sketch, so it is
  plan-conformant; noted only as log-volume awareness for a future pass.
- `hashHeaderValue` success message embeds `variableName` — harmless, aids debugging.
- Spec §2.1 suggested the helper could alternatively live in `security/`; `tools/` was
  the primary suggestion and matches existing `tools/` layout (e.g., `tools/saved_entities/`).

## Verification evidence produced by this review

- All acceptance greps re-run by reviewer (results above).
- `mvn -B -ntp -f infra-plane/pom.xml verify` re-run by reviewer → BUILD SUCCESS, tests 2/2.

## Next review pass

Not required — no changes requested.
