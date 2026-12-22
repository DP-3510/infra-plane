# st-19 review — Token surface normalization (S4/A5, D5)

- Step: st-19 — "raw token _id convention + @RequestParam id transport"
- Stage: implementation — review round 1 — 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- `git diff` on `controllers/Tokens_Controller.java`, `services/Tokens_Service.java`, `models/token/Token_Model.java`; full read of `Tokens_Controller.java` and new `TokensControllerTransportTest.java` (7 tests).
- `repositories/implementations/Tokens_RepositoryImpl.java` — write path (`place` line ~156, `replaceById` line ~213) appends `token.getId()` as `_id` RAW; all reads (`checkExistanceById`, `fetchById`, `fetchManyById` chunked `in("_id")`, `removeById` line 294, `replaceById` line 247) use `eq("_id", id)` RAW. No hashing anywhere in the repository — the `// HASH` model comment was stale.
- `security/SecurityController.java` approve path: `isAuthorizedTokenUsage` (line 310) → `approveTokenOwnerShip` → `QuickEntitiesAccess.fetchToken(tokenId)` → `Tokens_RepositoryInt.fetchById` — raw `_id` end-to-end; removing the controller-side SHA-256 is correct because stored `_id`s are raw.
- SDK read-only verification: `infra-plane-integration-sdk/.../AdditionlRequestsBuilder.java:29-60` sends `GET .../approve-access-to-end-point?endPoint=…` with headers `Token-Owner` and `Id` carrying the CLEAR token id; `InfraPlaneAdapter.java:653-689` is the only caller. Grep across SDK main sources confirms NO call to token CRUD endpoints (`TOKENS_EXIST_BY_ID`/`FETCH_BY_ID`/`REMOVE_BY_ID` appear only in the SDK's own `EndPointModule` constants). Wire format unchanged for approve; `@RequestParam` transport change on the 3 CRUD endpoints is safe per D5.
- Spec check: `sections/remediation-design.md` §S4 (lines 176-218) and decision ledger D5 (line 765) explicitly approved "raw id + `@RequestParam`" and documented the hashed-`_id` data-migration note as deferred to docs (st-26). The header→param change was anticipated, not a surprise BC break; no BC veto applies.
- `AuthHashSupport.hashHeaderValue` — now unused by main code (only its own class + `AuthHashSupportTest` reference it). Public utility retained with test coverage; acceptable residual, flagged for st-26 docs.
- `Tokens_Service.java` diff also contains `MongoDBConfig` snapshot rewiring (`MongoDBModule.config()` getters) and `hasPermittionForManagementWrite` on place/replace/remove — these belong to the cumulative working tree (st-15a/st-17 scope), not st-19's changes; the st-19-relevant hunk is the null/empty `tokenId` guard in `approveAccessToEndPoint` (line ~148-153) returning `ProcessingResult.error(LogStatus.ERROR, ...)` before `isAuthorizedTokenUsage`.

## Reviewer-produced verification

- Ran `mvn -B -ntp -f ./infra-plane/pom.xml test -Dtest='TokensControllerTransportTest' -q`: **7/7 PASS** (surefire report `Tests run: 7, Failures: 0, Errors: 0`).

## Findings

1. **D5 compliance — PASS.** Raw `_id` end-to-end verified: SDK sends clear id in `Id` header; controller passes it un-hashed; service guards null/empty then calls `isAuthorizedTokenUsage`; lookup resolves raw `_id` via `SavedTokens`/repository. No path stores hashed ids (`place`/`replaceById` write `getId()` verbatim), so no migration blocker inside this step; the hashed-doc data-migration note is correctly deferred to st-26 per spec.
2. **approveAccessToEndPoint hash removal — PASS.** Correct ONLY because stored `_id` is raw — independently confirmed in repository write/read paths; no hashed-id write path exists.
3. **@RequestParam vs @RequestHeader — PASS.** Real transport change on 3 CRUD endpoints, but explicitly approved by D5 and the spec states SDK does not call token CRUD (independently verified). Reflection test locks the contract.
4. **Null/empty guards — PASS.** Controller rejects null/empty `id` with `LogStatus.ERROR` before service call; service repeats the guard for `tokenId` covering non-controller callers; repository already guards CRUD read ids. Test covers all four layers' rejection.
5. **@Sensitive retained — PASS.** `id` is now a clear identifier, not a credential; keeping `@Sensitive` is conservative (log scrubbing) and harmless. No secret-ish field exists in `Token_Model` to strip under D12 — correctly no `sanitizedCopy` analogue.
6. **Tests — PASS.** 7 tests prove: raw-id approve succeeds end-to-end through the real service+repository+`Saved*` chain (a server-side hash would miss the lookup); sha256(id) is denied as unknown id; null/empty rejected at controller AND service; absent token → SECURITY deny; `fetchById`/`checkExistanceById` raw-id round-trip via real `repository.place()`; reflection contract asserts `@RequestParam("id")` on 3 CRUD methods and unchanged header contract on approve.
7. **Deviation (Token_Model comment-only) — ACCEPTABLE.** `// HASH` → raw-`_id` documentation comment; outside the named touches list but comment-only, factually corrects a comment that would contradict landed behavior, zero behavioral impact. Recorded in STATUS deviation log.
8. **AuthHashSupport.hashHeaderValue residual — ACCEPTABLE.** Unused in main, still unit-tested public util; noted for st-26 docs. No action required.
9. **Style — PASS.** Constructor injection, `ProcessingResult` discipline, `LogStatus.ERROR` for validation, WARNING/SECURITY for domain denials, in-code st-19/D5 rationale comments consistent with repo convention.

## Non-blocking observations

- `removeById`/`checkExistanceById`/`fetchById` service methods have no service-layer id guard (repository guards); consistent with pre-existing layering — not a defect.
- `Token_Model.validate()` only checks `id == null` (not empty); pre-existing, outside step scope.
- Full `mvn clean verify` deferred to wave-gate per implementer; focused test run green.

## Re-review required?

No — verdict is final for round 1.
