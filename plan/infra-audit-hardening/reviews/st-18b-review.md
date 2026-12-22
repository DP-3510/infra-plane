# st-18b review — sanitize authHashKey on universal Document responses

- Step: st-18b (plan amendment, S1/D12 extension of st-18)
- Stage: implementation review, round 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- Spec: `sections/step-decomposition.md` `### Step st-18b`; motivation `reviews/st-18-review.md` finding 1.
- Diff surface (isolated from earlier approved st-12/st-13/st-17b changes in the same file): `AUTH_HASH_KEY_FIELD` (Universal_Service.java:40), `isServicesNamespace` (:648-663), `sanitizeDocumentResponse`/`sanitizeDocumentListResponse`/`sanitizeDocumentsPageResponse` (:730-806), `rebuildQuietly` (:816-826), `redactAuthHashKey`/`redactAuthHashKeyValue` (:834-887), and the four call-site wrappings (`fetchById` :114, `fetchManyById` :141, `fetchDocsByTimeRange` :187, `fetchBinaryArtifactMetadata` :486).
- New test: `infra-plane/src/test/java/io/github/dp3510/infra_plane/services/UniversalServiceAuthHashKeyRedactionTest.java` (378 lines, 9 tests).
- Endpoint census: `Universal_Controller.java` — all 20 endpoints enumerated and return types checked against `BinaryArtifactDownload`, `TimeRangeIdsPage`, `TimeRangeDocumentsPage`.
- `MongoDBModule.java` / `MongoDBConfig.java` / `MongoDBModuleState` — config() null-safety and ctor arg order verified against test usage.
- `Universal_RepositoryImpl.java` — all error paths of the four Document-returning methods inspected for data-carrying errors.
- Core `ProcessingResult` (2.0.0-beta-01-SNAPSHOT jar, javap): confirmed `successWithoutOutput(LogStatus,String,T)` and `errorWithoutOutput(LogStatus,String,T)` signatures exist.
- Reviewer-run verification (not reused): `javac` clean compile of Universal_Service.java + the new test against `/tmp/st15a-cp.txt`; JUnit platform launcher run — **9/9 PASS**; regression spot-check — UniversalServiceNamespaceValidationTest 7/7, UniversalServiceRequestCapsTest 8/8, UniversalServiceScanTest 7/7, UniversalControllerScanTest 7/7 PASS.

## Acceptance criteria check

1. **All Document-returning universal endpoints covered.** Independent census of the 20 controller endpoints: only four return BSON `Document` payloads — `fetchById` (`Document`), `fetchManyById` (`List<Document>`), `fetchDocsByTimeRange` (`TimeRangeDocumentsPage.documents`), `fetchBinaryArtifactMetadata` (`Document`, synthesized GridFS file doc incl. user `metadata`). All four are wrapped. `fetchIdsByTimeRange` returns `TimeRangeIdsPage` = `List<String>` ids + cursor only — confirmed no Document. `fetchBinary` returns `BinaryArtifactDownload` (artifactId/InputStream/length/contentType — no Document; content is streamed bytes). All other endpoints return `String`/`Boolean`/`Long`/`HashMap<String,Boolean>`. **No missed path.**
2. **Redaction scope.** `isServicesNamespace` requires BOTH `getInfrastructureDataBaseName()` and `getServicesCollectionName()` exact-equals; `MongoDBModule.config()` is never null (STATE initialized to `empty()`, `publish(null)` resets to empty) and unloaded config fields are null → equals checks fail → pass-through. Same-named collection under a different DB is untouched (tested). Services collection is the only configured namespace carrying `authHashKey`. See observation O1 re: tokens.
3. **Copy-on-write.** `redactAuthHashKey` iterates the ORIGINAL `entrySet()` and only materializes `new Document(document)` on first actual removal; nested `Document`/`List` values recurse with the same same-instance-on-miss contract. Verified by test: source document retains the key at all depths and response is a different instance. `authHashKey` present with ANY value (incl. `null`) triggers removal+copy — the same-instance fast path cannot leak. BSON values from Mongo are trees (no cycles possible; nesting bounded by the driver's/BSON limits), so unbounded recursion is not reachable.
4. **rebuildQuietly / error paths.** `ProcessingResult` has no `withData` seam (javap-verified); re-wrap via `successWithoutOutput`/`errorWithoutOutput` preserves success flag, LogStatus and message. The throwable-dropping branch is only reachable for error results carrying non-null data — I verified every error return in the four wrapped repository methods (`fetchById` :184-194, `fetchManyById` :207-229, `scanByTimeRange` :877-979, `fetchBinaryArtifactMetadata` :1174-1202) attaches no data, so stackTrace loss is unreachable today and is documented in-code (:808-815). Acceptable per the ProcessingResult contract.
5. **Ordering.** Redaction sits inside the existing `hasPermittionForActionInCollection` gate, after the repository call; SECURITY-denied callers return before any repo/redaction work (test asserts zero factory calls). `namespaceViolation`/st-12 caps still precede the repo call unchanged.
6. **Tests.** 9 tests cover: services hit with top-level + nested-subdocument + array-element keys and source non-mutation; miss on other collection (same instance); miss on same collection name under other DB (same instance); fetchMany hit/miss; time-range hit (incl. nested `payload` doc, cursor/hasMore preserved) / miss; denied caller; clean-doc same-instance. Matches acceptance "hit + miss + nested/array docs".

## Findings

No blocking findings.

## Non-blocking observations

- **O1 — tokens `_id` disclosure remains (plan-tracked, not st-18b scope).** `Token_Model.id` is `@Sensitive // HASH` (`models/token/Token_Model.java:15`) and `/tokens/fetch-by-id` plus universal Document reads on the tokens collection can return the token id — the same disclosure class st-18 fixed for services. Already recorded as st-18 review finding 2 and owned by S4/st-19 (remediation-design D5); flagged here only for completeness — st-18b's services-only scope matches its spec.
- **O2 — `fetchBinaryArtifactMetadata` has no dedicated test.** It shares `sanitizeDocumentResponse` with `fetchById`, so behavior is covered transitively; a one-test addition would close the loop but is not required by the acceptance criteria.
- **O3 — no error-pass-through or unloaded-config test.** Repository-error and pre-env-load (no-redact fail-safe) branches are untested; both are simple early-returns verified by inspection.
- **O4 — minor allocation nit.** `sanitizeDocumentsPageResponse` always allocates the sanitized list even when nothing changed (returns original result after the loop); negligible, page sizes are capped.
- **O5 — `rebuildQuietly` also resets `createdAt`** on re-wrapped results (new ProcessingResult instance). Cosmetic; consistent with the st-18 `sanitizedCopy` precedent.

## Re-review requirement

None — approved as-is.
