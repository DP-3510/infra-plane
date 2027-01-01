# sec-01 review — round 1

- Step: sec-01 (IMPLEMENTATION)
- Stage: REVIEW
- Date: 2026-12-18
- Verdict: **APPROVED**

## Evidence inspected

- `git diff` on the two touched files (uncommitted working tree, branch `dev`).
- Full reads: `infra-plane/src/main/java/io/github/dp3510/infra_plane/security/SecurityController.java`,
  `infra-plane/src/main/java/io/github/dp3510/infra_plane/tools/AuthHashSupport.java`.
- Core (read-only): `/home/main/Projects/Repositories/own/sdks/core/core/src/main/java/io/github/dp3510/core/tools/Parse.java:285-304`
  — `toSha256(String)` produces canonical lowercase hex via `Integer.toHexString` (lowercase, zero-padded to 64 chars).
- Request-side hash provenance: every controller (`Tokens_Controller`, `ServiceReports_Controller`,
  `Configs_Controller`, `Services_Controller`, `Universal_Controller`) produces `authHashResult`
  via `AuthHashSupport.hashAuthClearKey` → `Parse.toSha256`. Stored side: `Service_Model.authHashKey`
  is populated from Mongo `authHashKey` field (`Services_RepositoryImpl.java:72,163,248`), written
  from service registration which uses the same `hashAuthClearKey` path. Both sides are therefore
  `Parse.toSha256` output — encoding-consistent.
- Grep for sibling secret comparisons in `infra-plane/src/main`: only `Boolean.TRUE.equals` on a
  boolean flag (`MongoDBSetter.java:61`) and non-secret name/id `.equals` in `ValidateAction.java`.
  No other `String.equals`/`contentEquals` on hashes, keys, or secrets. No missed site.
- `git status --porcelain`: only the two intended files modified; no test or unrelated changes.
- `mvn -q compile -o` in `infra-plane/`: exit 0, clean.

## Findings

No blocking findings.

### Verified against checklist

1. **Constant-time comparison is real.** `AuthHashSupport.compareAuthHashes`
   (`AuthHashSupport.java:55-79`) delegates to `MessageDigest.isEqual` on UTF-8 bytes
   (`:70-73`). No early-exit `equals`/`contentEquals` remains on the hash path —
   `SecurityController.isServiceAuthorized` (`SecurityController.java:107-111`) now calls the
   support method; raw `MessageDigest` lives only in `AuthHashSupport`, not in the controller.
2. **Encoding sound.** Both sides are lowercase-hex `Parse.toSha256` output (verified in core
   `Parse.java:291-296` and all controller call sites). `MessageDigest.isEqual` is
   content-constant-time; it is length-dependent only (returns false on length mismatch without
   content leak). Both operands are fixed 64-char hex in practice; a malformed stored value of
   different length still fails closed. Acceptable — noted, not a defect.
3. **Null/empty guards.** Stored side: explicit null-or-empty guard at
   `SecurityController.java:102-105` → `LogStatus.SECURITY` → `false` (fixes the prior NPE on
   `service.getAuthHashKey().equals(...)`). Request side: null checked at `:90-93`; empty request
   hash flows into `compareAuthHashes` → `SECURITY` error → `!getSuccess()` → denial at `:108-111`.
   Every failure branch returns `false`; no path returns true on null/empty. Fail-closed.
4. **LogStatus / secret hygiene.** All denial paths log `LogStatus.SECURITY`; messages contain
   service id only — no hash values, no secret material. `compareAuthHashes` logs `SECURITY` for
   null/empty inputs and `EXCEPTION` with the throwable on catch — consistent with the
   ProcessingResult discipline.
5. **Style.** Import added inside the existing `// own` section, correctly grouped
   (`AuthHashSupport` before `QuickEntitiesAccess`, alphabetical). `// java` imports
   (`StandardCharsets`, `MessageDigest`) correctly placed and ordered. Multi-line signature with
   `) {` on its own line, 4-space indent, same-line braces, `catch` on new line — matches DP-3510
   style. No stray refactoring; identifiers unchanged.
6. **Scope.** Diff touches only the hash-compare path and the stored-hash guard; nothing else in
   `isServiceAuthorized` or the file was altered.

## Non-blocking observations

- `compareAuthHashes` emits an INFO log ("Auth hashes compared.") on every auth check via
  `ProcessingResult.success` construction — one extra log line per authorized request. Harmless;
  consistent with the repo's log-everything convention.
- `LogStatus.SECURITY` inside a `tools/` helper is slightly unusual (tools typically use `ERROR`),
  but it was an explicit documented design decision in STATUS.md and produces the correct
  fail-closed behavior at the call site. Acceptable.
- `Boolean.TRUE.equals(compareResult.getData())` is defensive against a null payload; fine.

## Follow-up

No further review pass required for sec-01. Proceed to sec-02 (tests).
