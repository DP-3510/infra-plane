# st-13 review — Universal input validation (S6): namespace guard, placeMany `_id`s, no-match honesty

- Step: st-13 (implementation)
- Stage: implementation
- Review round: 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/services/Universal_Service.java` (full diff + complete method inventory — 20 public `ProcessingResult` endpoints)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/repositories/implementations/Universal_RepositoryImpl.java` (diff: placeMany `_id` pre-validation ~:315-330, replaceById matched-count check ~:408-414, removeById deleted-count check ~:725-731; surrounding st-09 ordered-bulk code reviewed only for interaction, owned by st-09)
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/services/UniversalServiceNamespaceValidationTest.java` (new, 344 lines, 7 tests)
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/repositories/UniversalInputValidationRepositoryTest.java` (new, 418 lines, 4 tests + proxy fake)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/controllers/Universal_Controller.java` (routes only through `Universal_Service` — no repository bypass)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/modules/InfraPlaneBuildModulesCommand.java` + `setters/MongoDBSetter.java` (only other references to `Universal_RepositoryImpl`/`Universal_Service` — bean reset/wiring, not data paths)
- Plan artifacts: `sections/step-decomposition.md` st-13 entry, `sections/remediation-design.md` §S6
- Reviewer-run verification: `mvn -B -ntp -f infra-plane/pom.xml test -Dtest='UniversalServiceNamespaceValidationTest,UniversalInputValidationRepositoryTest'` → surefire reports **Tests run: 11, Failures: 0, Errors: 0** (service 7/7, repository 4/4). Wave-gate `mvn clean verify` reported green by orchestrator.

## Acceptance-criteria check

- **Illegal/over-length names → WARNING, no Mongo call** — `namespaceViolation`/`namespaceNameViolation` (`Universal_Service.java:546-585`) rejects null-or-blank, length > `MAX_NAMESPACE_NAME_LENGTH = 120`, and control chars (`<0x20`, `0x7F`) with `LogStatus.WARNING` naming the offending variable. Matches §S6's conservative rule exactly ("reject only clearly-illegal: empty, over-length >120, control chars"). The service test proves zero `RecordingCollectionFactory` calls on rejection across all 20 endpoints.
- **Guard coverage — all 20 endpoints** — verified by independent method inventory: exactly 20 public `ProcessingResult` endpoints (`chekExistanceById`, `checkExistanceManyById`, `fetchById`, `fetchManyById`, `fetchIdsByTimeRange`, `fetchDocsByTimeRange`, `place`, `placeMany`, `replaceById`, `replaceManyById`, `upsertById`, `incrementField`, `removeById`, `removeManyById`, `placeBinaryArtifact`, `fetchBinaryArtifact`, `fetchBinaryArtifactMetadata`, `checkBinaryArtifactExistence`, `removeBinaryArtifact`, `createCollection`) and 20 `namespaceViolation` call sites — one per endpoint, including `createCollection` under its `hasPermittionToCreateCollection` branch. No bypass: the controller reaches the repository only through the service.
- **Guard ordering vs permission gate and caps** — guard sits INSIDE the permission `if` in every endpoint, before the st-12 cap checks and before any repository call. Precedence contract is uniform: denied caller → `SECURITY`; permitted + illegal namespace → `WARNING`; permitted + legal namespace + over-cap payload → cap `WARNING`. `deniedCallerGetsSecurityBeforeNamespaceValidation` pins the SECURITY-first ordering; namespace-before-cap ordering is uniform across all six capped endpoints.
- **`place-many` doc without `_id` → whole-request WARNING** — `placeMany` (`Universal_RepositoryImpl.java:~315-330`) validates EVERY document before any `bulkWrite`: absent `_id`, non-string `_id`, empty `_id`, and `null` documents all count as offenders; rejection reports `[N] of [M]` and issues zero writes (test asserts `bulkWriteCallCount()==0` and empty store). No partial accept — validation precedes chunking entirely.
- **No-match remove/replace → WARNING not silent success** — `replaceById` checks `UpdateResult.getMatchedCount()==0` (correct: warns when matched==0 even though modified==0 is possible on identical-doc replace; a matched replace with `modifiedCount==0` still succeeds — right semantics). `removeById` checks `DeleteResult.getDeletedCount()==0` (equivalent to no-match for `deleteOne`). Both emit `WARNING` naming the id; response shape unchanged (`ProcessingResult<String>`), exactly as §S6 prescribes. `upsertById` correctly untouched — test proves cold-id upsert still inserts.
- **Repository reachable outside service boundary** — service-only coverage is acceptable: `Universal_Controller` injects only `Universal_Service`; the only other `Universal_RepositoryImpl`/`Universal_Service` references are bean wiring/cache-reset in `InfraPlaneBuildModulesCommand`/`MongoDBSetter`, not data paths. Repository-level `_id`/count validation is defense-in-depth behind the service boundary, consistent with the step's touches and prior steps' layering.
- **Tests cover all branches incl. precedence** — service suite: over-length db AND collection on all 20 endpoints, exact-120 boundary delegation (20 factory calls), blank names (SECURITY fail-closed upstream + create-collection `"  "` WARNING via `"*"` allowlist), control chars on representative read/write/delete/binary/create spread, null names, denied-caller precedence. Repository suite: offender-count variants (`[4] of [6]` incl. null doc, `Integer` `_id`, empty `_id`), valid payload lands, removeById/replaceById WARNING-on-miss + success-on-hit, upsert unchanged. Implementer's 112/112 regression claim is plausible; the two new suites were independently re-run green (11/11).
- **Style/logging discipline** — section markers, comment style, generic `<T> ProcessingResult<T>` helpers, honest WARNINGs, no secrets, no exceptions escaping internals (all new paths return `ProcessingResult.error`). Consistent with st-12 cap-helper shape.

## Findings

None blocking.

## Non-blocking observations

1. `replaceManyById` still accepts `_id`-less documents (`chunkBodies.get(j).getString("_id")` yields `null` → `eq("_id", null)`). §S6 and the st-13 spec scope `_id` validation to `placeMany` only — this asymmetry is pre-existing and out of scope, but a future hardening step could extend the same whole-request check to `replaceManyById` for consistency.
2. `placeMany`'s `_id` check uses `isEmpty()` — a whitespace-only `" "` `_id` passes. This matches the spec's literal "non-empty string" wording and Mongo permits such `_id`s; noted for completeness only.
3. Null/blank `dataBaseName`/`collectionName` resolve to `SECURITY` (fail-closed upstream in the permission check / create-collection allowlist) rather than the guard's `WARNING` — the guard's blank branch is defense-in-depth, correctly documented in the test header and implementer note. Consistent with the st-12 caps precedent.
4. `namespaceViolation` returns `null` on success (callers early-return on non-null) — an unusual but deliberate shape matching the step's minimal-diff constraint; each call site declares the concrete `ProcessingResult<T>` type so generic inference is sound.

## Re-review required?

No — verdict is final for this round.
