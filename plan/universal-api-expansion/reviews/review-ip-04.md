# Review — ip-04 (round 1)

- Step: ip-04 — Service methods with READ permission gate
- Stage: implementation → review
- Date: 2026-12-21
- Verdict: **APPROVED**

## Evidence inspected

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/services/Universal_Service.java` (full file; new methods at lines 103-137, imports at 15-17)
- `git diff` of `Universal_Service.java` (only change: +3 imports, +2 methods after `fetchManyById`)
- `repositories/interfaces/Universal_RepositoryInt.java` diff — signatures `fetchIdsByTimeRange(dataBase, collection, TimeRangeScanRequest)` / `fetchDocsByTimeRange(...)` present (ip-03 output)
- `repositories/implementations/Universal_RepositoryImpl.java:216-258` — impl signatures confirmed `(String dataBaseName, String collectionName, TimeRangeScanRequest request)` matching the service call order
- `models/universal/{TimeRangeScanRequest,TimeRangeIdsPage,TimeRangeDocumentsPage,UniversalScanCursor}.java` exist (ip-01/ip-02 outputs)
- `plan/universal-api-expansion/sections/api-and-security.md` §8 (security mapping), §9 (error semantics)
- `PLAN.md` step ip-04 acceptance criteria
- `STATUS.md` implementer report (ip-04 IMPLEMENTED entry)
- `/home/main/.codex/skills/dp3510-java-style/SKILL.md`
- Reviewer-run verification: `cd /home/main/Projects/Repositories/own/apps/infra-plane && mvn -B -ntp -f infra-plane/pom.xml clean compile -DskipTests` → **BUILD SUCCESS**, Java 21 (clean compile, not incremental)
- `git diff --check` on the touched file → clean; branch `main-dev`, no commits; only the assigned file changed in this step's diff (other dirty files belong to ip-01..ip-03/ip-06 in-flight work)

## Acceptance-criteria verification

| Criterion | Result |
|---|---|
| Both methods gate on `SecurityController.hasPermittionForActionInCollection(..., Permissions_Model.READ)` — READ only, no new enum | PASS — lines 111 and 129 use `Permissions_Model.READ`; identical call shape to `fetchById`/`fetchManyById` (lines 75, 93); no changes to `Permissions_Model` |
| Denial → `ProcessingResult.error(LogStatus.SECURITY, "Access denied.")` — exact existing convention | PASS — lines 114 and 132, byte-identical string to every sibling method |
| Repo `ProcessingResult` propagated; catch-all → EXCEPTION | PASS — repo result returned directly (112, 130); `catch (Exception e)` → `ProcessingResult.error(LogStatus.EXCEPTION, "...", e)` (116-118, 134-136) — identical structure to `fetchManyById` |
| Signatures/param order match ip-05 controller call and mirror `fetchManyById` | PASS — `(requestMakerId, authHashKey, dataBaseName, collectionName, TimeRangeScanRequest request)` is the exact `fetchManyById` pattern with the payload swapped; ip-05 will call these service methods after `AuthHashSupport.hashAuthClearKey`; repo impl signatures confirmed matching |
| No validation/auth-hash duplication at service layer (§8) | PASS — no hashing, no request validation in service; controller pre-hashes, repo validates per §8/§9 |
| `mvn -B -ntp -f infra-plane/pom.xml -DskipTests compile` green | PASS — reviewer ran `clean compile -DskipTests` → BUILD SUCCESS |

## Deep-check results

- **Side-by-side `fetchManyById` comparison**: identical structure — try block, single `if (hasPermittion...)` guard returning repo result, blank line, SECURITY denial, catch → EXCEPTION with context message. New methods differ only in generic type, message text ("fetching ids/documents by time range"), and payload type. PASS.
- **Security invariants**: permission check occurs before any repo access; denial path never touches the repository; `hasPermittionForActionInCollection` signature and snapshot semantics untouched; no new shared mutable state introduced. PASS.
- **Exception boundary**: all fallible work (permission check, repo call) inside try; nothing can escape as a raw exception. PASS.
- **Imports**: three explicit `models.universal.*` imports placed after `models.service.*` wildcard in the `// own` section — consistent with file convention.
- **Style**: 4-space indent, `catch (Exception e)` on new line matching the dominant `fetchManyById` style, `// READ` section placement correct (before `// WRITE`), methods placed immediately after `fetchManyById` inside READ. PASS.
- **Scope**: diff touches only `Universal_Service.java` (+imports, +2 methods); no scope creep into controller (ip-05) or repo (ip-03).

## Non-blocking observations

1. The service injects the concrete `Universal_RepositoryImpl` (not the interface) — this is the pre-existing convention (`Universal_Service.java:19,22`), explicitly documented in api-and-security.md §5 F7 correction and the implementer deviation note. The interface additions from ip-03 remain consistent-only. No action.
2. `fetchIdsByTimeRange` returns `ProcessingResult<TimeRangeIdsPage>` while the repo impl builds it from a `TimeRangeDocumentsPage` scan internally — an implementation detail of ip-03, invisible to this layer. No action.
3. Error messages omit db/collection context ("Exception while fetching ids by time range" vs repo's richer context) — mirrors the existing service-layer convention exactly (`fetchManyById` does the same). Consistent; no action.

## Conclusion

All acceptance criteria satisfied with direct evidence. APPROVED. No further review pass required for ip-04; ip-05 (controller) may proceed against these signatures.
