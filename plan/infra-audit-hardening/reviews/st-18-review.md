# st-18 review — authHashKey sanitization (S1-safe / D12)

- Step: st-18 — "Strip `authHashKey` from service REST responses (S1 safe sub-fix)"
- Stage: implementation review, round 1
- Date: 2026-12-22
- Verdict: **CHANGES_REQUESTED**

## Evidence inspected

- `plan/infra-audit-hardening/sections/step-decomposition.md` `### Step st-18` (goal, touches, acceptance).
- `plan/infra-audit-hardening/sections/remediation-design.md` S1 "Safe sub-fixes" item 1 and decision D12 (STATUS.md:193).
- `plan/infra-audit-hardening/research/api-security-audit.md` §3.2 (fetch-by-id hash disclosure).
- Implementer STATUS.md entry (STATUS.md:245).
- Actual diff: `git diff` on `models/service/Service_Model.java` and `services/Services_Service.java`; new test `src/test/.../services/ServicesServiceSanitizeTest.java`.
- Serialization-point sweep: `grep` for `Service_Model` / `ProcessingResult<Service_Model>` / `Document` across `controllers/`, `services/`, `security/`; read `Services_Controller.java` (all 6 endpoints), `Services_Service.java` (full), `Universal_Service.java` permission gates, `ValidateAction.serviceToCollection`, `SecurityController` usage, `Services_RepositoryImpl.fetchById/fetchByIds`, `Token_Model`, `Universal_Controller` Document-returning endpoints.
- Verification run by reviewer: `mvn -f ./infra-plane/pom.xml surefire:test -Dtest=ServicesServiceSanitizeTest` → **5/5 PASS** (surefire report `Tests run: 5, Failures: 0, Errors: 0`). Full `mvn test` currently fails at test-compile on an unrelated untracked file from another in-flight step (see observations).

## What is correct (verified, not just claimed)

1. `Service_Model.sanitizedCopy()` (`Service_Model.java:88-100`) copies every field (`id`, `isActive`, all four list fields with null-safe `ArrayList` defensive copies) and nulls `authHashKey`; the source is never mutated.
2. `Services_Service.fetchById` (`Services_Service.java:46-72`) sanitizes only on the authorized success path (`fetchResult.getSuccess() && getData() != null`), propagates repository WARNING/ERROR results unchanged, and returns `ProcessingResult.successWithoutOutput(...)` — correct core API (verified via `javap` on core 2.0.0-beta jar: `successWithoutOutput(LogStatus, String, T)` keeps `data` in the envelope while suppressing data output — actually preferable here since it also keeps the pre-sanitize model out of terminal logs).
3. `Services_Controller` verified: `place`/`replaceById`/`removeById`/`checkExistanceById` all return `ProcessingResult<String>`/`Boolean` — no model echo, matching the design's "cover echoing write responses" clause (nothing to cover).
4. `fetchById` is confirmed the ONLY REST surface returning a `Service_Model`-typed body; `fetchByIds` is repository-internal (SavedServices reload path) and correctly keeps the full model. Internal auth paths (`SecurityController.isServiceAuthorized` → `QuickEntitiesAccess` → `SavedServices` cache) bypass the service and keep the cached full model — proven by the test asserting `cached.getAuthHashKey()` survives and `isServiceAuthorized` still passes.
5. Tests cover the leak path (null `authHashKey` on response), auth regression, per-call copy independence, SECURITY denial with zero repository calls, repository error pass-through, and the `sanitizedCopy` field/defensive-copy contract. Edge cases (null data, error envelope, null list fields) handled.
6. Style conforms: section comments, `// st-18` traceability, try/catch → `ProcessingResult.error(EXCEPTION)` boundary discipline, no secrets in logs.

## Blocking findings

1. **The same `authHashKey` still leaks to any caller with READ on the services collection via the universal REST surface — the disclosure st-18 exists to stop is not actually closed.**
   - `Universal_Controller` exposes `GET /universal/fetch-by-id`, `fetch-many-by-id`, and `fetch-docs-by-time-range` (plus other Document-returning reads) that return raw Mongo `Document`s (`Universal_Controller.java:77-130`; `Universal_Service.java:91-172`).
   - `Universal_Service` gates these only by `hasPermittionForActionInCollection(requestMakerId, authHashKey, dataBaseName, collectionName, READ)` → `ValidateAction.serviceToCollection` (`ValidateAction.java:20-75`), which matches the caller's `Service_Model.dataBases` grants for **any** db/collection pair. There is no management-collection denylist anywhere (verified: no `INFRASTRUCTURE`/protected-collection check in `Universal_Service`, `Universal_Controller`, or `SecurityController`).
   - The stored services document carries the field verbatim as `authHashKey` (confirmed by `serviceDocument()` fixture and `Services_RepositoryImpl` parsing), so `GET /infra-plane/universal/fetch-by-id?dataBaseName=<infraDb>&collectionName=<services>&id=<victim>` returns the credential hash in cleartext JSON — under **exactly the same precondition** as the original leak (READ grant on the infra services collection, which any service can hold per the S1 grant model).
   - Consequence: the implementer's STATUS claim "fetch-by-id is the ONLY REST surface returning a full Service_Model" is true only for `Service_Model`-typed bodies; the universal surface returns the identical data as raw `Document`. st-18 as implemented reduces but does not remediate the audit finding (api-security-audit §3.2).
   - Required action is **plan-level, not implementer rework within current touches** (Universal_Service is outside st-18's declared touch domain): either (a) amend the plan to extend sanitization — strip the `authHashKey` field from universal `Document` responses when `(dataBaseName, collectionName)` resolves to the configured services collection (names are env-driven via `MongoDBConfig`, so the check must use the configured values, not literals), in st-18 or a new step; or (b) record an explicit user decision accepting the residual leak (not recommended — it defeats D12's purpose). No other planned step covers universal-read sanitization of management collections: st-17 (BLOCKED) gates only the 12 management write/remove endpoints, not universal reads.

## Non-blocking observations

1. `sanitizedCopy()` shallow-copies lists but shares the mutable element objects (`DataBase_Model`, `Report_Model`) with the cached source. Serialization never mutates, so risk is theoretical; a deep copy would be marginally safer but is not required.
2. `Token_Model.id` is `@Sensitive // HASH` (`models/token/Token_Model.java:15`) and `/tokens/fetch-by-id` returns the full model — the same disclosure class for token ids. Outside st-18 scope (S4/st-19 territory); flag for plan awareness.
3. Current working tree fails `mvn test` test-compile at `UniversalPlaceAtomicRepositoryTest.java:371` (`InsertOneResult.acknowledged()` called with no args; signature requires `BsonValue`). File is untracked and belongs to another in-flight step — already flagged by the st-23 reviewer; not an st-18 defect, but the wave-gate green predates this breakage.
4. The `MongoDBModule.config()`/`MongoDBConfig` getter changes inside `Services_Service` belong to other landed steps (st-04/st-07 family); reviewed only for interference — none found.

## Review-pass requirement

Another review pass IS required after the blocking finding is dispositioned — either the plan is amended and the sanitization extension implemented+tested, or an explicit accepted-risk decision is recorded in STATUS.md. The code landed for the declared scope is approved-quality and should not need rework unless the scope is extended.
