# Review — repos-lazy-collections (round 1)

- Step: `repos-lazy-collections` (stage: implementation)
- Date: 2026-12-19
- Reviewer: independent reviewer subagent
- Verdict: **APPROVED**

## Evidence inspected

- Full `git diff HEAD` of the 8 step files:
  `repositories/implementations/{Configs,Services,ServiceReports,Tokens}_RepositoryImpl.java`,
  `services/{Configs,Services,ServiceReports,Tokens}_Service.java`.
- `sections/design-decisions.md` §1 (target shape), PLAN.md §11 step acceptance.
- Reference pattern `Universal_RepositoryImpl.java:69-70` and its `ProcessingResult.error(collectionResult.getLog())` idiom (identical usage at lines 70, 92-93, 140, 163, 195-196, 224, 262-263).
- Core `ProcessingResult` (`sdks/core/.../ProcessingResult.java:138` `getLog()` → String; `error(String)` overload exists and is the same call Universal_RepositoryImpl uses).
- Fail-closed path: `security/ValidateAction.java:33-41` — null `requiredDataBase`/`requiredCollection` → error log + `false` → service returns `LogStatus.SECURITY "Access denied."`.
- External-consumer grep for removed `dataBaseName`/`collectionName` fields: only `Universal_Service` local params and `Universal_Controller` `@RequestParam`s remain — no consumers of the removed public fields.
- Self-produced verification: `mvn -B -ntp -f ./infra-plane/pom.xml -q compile` → exit 0 (2026-12-19).

## Verification against acceptance criteria

1. **No `COLLECTION` field or `static` collection remains; per-call resolution with `getSuccess()` guard** — PASS.
   All four repos store `private final MongoDBSetter.MongoCollectionFactory FACTORY` (Configs:23, Services:25, ServiceReports:24, Tokens:29). `Tokens_RepositoryImpl`'s `private static` COLLECTION is gone entirely. Every public op (checkExistanceById, fetchById, place, replaceById, removeById — 5 ops × 4 repos = 20 sites) calls `collection()` first and returns `ProcessingResult.error(collectionResult.getLog())` on failure before touching `getData()`. Grep confirms zero remaining `COLLECTION` identifiers in the four files.

2. **Services read `MongoDBModule` names per call; no `public final` captured fields** — PASS.
   All four services dropped `public final String dataBaseName/collectionName`; each of the 5 permission checks per service now reads `MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME` + the correct `<X>_COLLECTION_NAME` static inline (Configs_Service:37,53,70,86,103; Services_Service:34,50,67,83,100; ServiceReports_Service:39,55,73,88,105; Tokens_Service:34,50,67,83,100). `MongoDBModule` import already present in all four.

3. **Compile** — PASS, `mvn -B -ntp -q compile` exit 0 (self-produced).

4. **Error propagation honest** — PASS. `collection()` helper (e.g. Configs_RepositoryImpl:188-201) null-guards both statics with `LogStatus.ERROR "MongoDB configurations are not loaded."` (distinguishes unconfigured from missing collection per design §1), delegates to `FACTORY.getCollection`, and wraps in try/catch → `LogStatus.EXCEPTION`. Callers propagate the inner log verbatim — same idiom as `Universal_RepositoryImpl`.

5. **No behavioral regression** — PASS. Query bodies unchanged (`find(eq("_id", id))`, `insertOne`, `replaceOne`, `deleteOne`, same Saved* cache updates, same validation order, same messages). Only difference: collection resolution moved from ctor to per call — intended.

6. **Self-heal** — PASS. Names come from `MongoDBModule` statics per call and `FACTORY.getCollection` re-probes existence per call, so a collection created while running is usable on the next call without restart.

7. **Permission semantics unchanged** — PASS. Same `hasPermittionForActionInCollection` calls, same permission enum per op; null names now fail closed via `ValidateAction.serviceToCollection` null guards (previously a null bake-in would NPE or silently deny — now a clean deny).

8. **Style** — PASS. `// OTHER` section, `ProcessingResult<T>` everywhere, try/catch→`ProcessingResult.error(LogStatus.EXCEPTION, ...)`, `) {` on own line, no streams/lambdas/var, message punctuation consistent with file conventions.

9. **Diff scope** — PASS for this step. The working tree contains other wave-1/2 steps' files (MongoDBSetter, SpringRuntimeModule, L1CommandSetter, etc.) which belong to their own steps; the 8 files attributed to this step contain only the described refactor.

## Findings

None blocking.

## Non-blocking observations

- `Tokens_RepositoryImpl.replaceById` returns `ProcessingResult.error(LogStatus.INFO, "Token replaced by id successfully.")` (pre-existing oddity at ~line 195) — unchanged by this step; out of scope.
- `ServiceReports_RepositoryImpl.checkExistanceById` failure branch also uses `LogStatus.INFO` (~line 48) — pre-existing, unchanged.
- Per design §1 cost note: every repo op now pays `listDatabaseNames()`+`listCollectionNames()` round-trips via `collectionExistenceCheck`; accepted in plan, docs step must state the cost.
- `MongoDBModule` statics are non-volatile (cross-thread visibility caveat) — already tracked for the docs-narrative step per STATUS critic notes.

## Re-review required?

No. Step is approved as implemented.
