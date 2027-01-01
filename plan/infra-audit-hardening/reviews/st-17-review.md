# st-17 review — Management-plane write allowlist (D1 deny-all + D2)

- Step: st-17 (stage: implementation, review round 1)
- Date: 2026-12-22
- Reviewer verdict: **APPROVED**

## Evidence inspected

- `plan/infra-audit-hardening/sections/step-decomposition.md` — `### Step st-17` acceptance criteria.
- `plan/infra-audit-hardening/sections/remediation-design.md` — S1 design (lines ~55-110) and decision ledger D1/D2.
- `plan/infra-audit-hardening/STATUS.md` — decision ledger (D1 deny-all, D2 allowlist-only) and implementer report.
- Diff of `security/SecurityController.java` — only additive: `MANAGEMENT_WRITERS_ENV_KEY`, `hasPermittionForManagementWrite`, `isServiceInManagementWriters`, `hasPermittionForServiceSelfModify`. No existing method touched.
- Diff of `services/{Services,Configs,Tokens,ServiceReports}_Service.java` — permission-gate swaps on write/remove endpoints only (the `mongoConfig` snapshot reads are st-04's, already landed pattern).
- Full reads of `Services_Service.java`, `ServiceReports_Service.java` (incl. `replaceContentOfOwnedById` at :354), `Configs_Service.java`, `Tokens_Service.java`.
- Controller enumeration: `Services_Controller` (5 endpoints), `Configs_Controller`, `ServiceReports_Controller` (incl. `SERVICE_REPORTS_REPLACE_CONTENT_BY_ID_END_POINT` PUT), `Tokens_Controller` — 12 management write/remove endpoints total, all gated.
- New test files: `security/SecurityControllerManagementWriteTest.java` (12 tests), `services/ManagementWriteAllowlistTest.java` (8 tests) — read in full.
- `commands/status/InfraPlanePerformanceStatsCommand.java:24` — `INFRA_PLANE_MANAGEMENT_WRITERS` stats row present (st-07).
- Reviewer-ran verification: `mvn -B -ntp -f infra-plane/pom.xml test -Dtest='SecurityControllerManagementWriteTest,ManagementWriteAllowlistTest'` → **Tests run: 20, Failures: 0, Errors: 0 — BUILD SUCCESS** (evidence produced by this reviewer, not reused).

## Checklist results

1. **Coverage — all 12 management write/remove endpoints gated.** Enumerated every `@PostMapping/@PutMapping/@DeleteMapping` across the four entity controllers: place + replaceById (WRITE) + removeById (DELETE) × {services, configs, service-reports, tokens} = 12, each now calling `hasPermittionForManagementWrite` with the same permission as before. No bulk variants exist on these controllers. `Tokens_Controller.approve-access` is an auth check, not a collection write. `SecurityController` is not a REST controller (no mappings). READ paths (`checkExistanceById`, `fetchById`, `fetchOwned*`, `fetchOwnedListPage`) still call `hasPermittionForActionInCollection`/`hasAccessFor*` unchanged — verified in diffs and by `readPathsAreUnaffectedByTheAllowlist` / `readEndpointsAreUnaffectedByUnsetAllowlist` tests.
2. **Deny-all semantics — correct.** `isServiceInManagementWriters` returns false on null/empty id, null environment, null/blank env value, and on any exception (fail-closed, logged at EXCEPTION). Matching is `entry.trim().equals(id)` — exact, trimmed, case-sensitive, whole-entry, no wildcard (deliberately stricter than the ADMIN_DATABASES parser's `*`/namespace forms, which is correct for service-id allowlists). Tests cover unset/empty/blank/comma-only/unmatched.
3. **Grant check preserved — ANDed, not replaced.** `hasPermittionForManagementWrite` runs the unchanged `hasPermittionForActionInCollection(id, authHashKey, dataBase, collection, requiredPermission)` first; the allowlist leg only adds a second requirement. Proven by `collectionGrantIsStillRequiredForListedService` and `deleteGrantAloneDoesNotSatisfyWriteRequirement` (WRITE vs DELETE preserved per endpoint).
4. **D2 self-modify — correct literal implementation.** `hasPermittionForServiceSelfModify(requestMakerId, targetServiceId)` permits everything except `targetServiceId.equals(requestMakerId)`, which requires allowlist membership. Wired only into `Services_Service.replaceById` (target = `serviceToReplace.getId()`, the document `_id` = service id — verified against `Services_RepositoryImpl` which keys documents by `serviceToPlace.getId()`) and `removeById` (target = path `id`). `place` needs no guard: the repository rejects duplicate `_id` and a caller's own document always exists while it is authorized. Null target → permitted, repository validates downstream. Note: the guard is currently defense-in-depth — the management gate already requires allowlist membership for every write, so it can only ever tighten a hypothetical future path; this matches the approved D2 wording and the implementer's disclosure.
5. **Per-call env read — fine.** `ModuleManager.getEnvironment()` + `environment.get(KEY)` per invocation; same precedent as `isNamespaceAllowedForCreation` (ADMIN_DATABASES). `EnvironmentModule.of(...)` swap in tests proves a `[$ env-edit]`/`[$ rb-modules]` refresh is honored without restart (`allowlistValueIsReReadOnEveryCall`). Thread-safety: read-only env access, no shared mutable state introduced.
6. **READ paths untouched** — confirmed by diff inspection and tests.
7. **Tests prove zero repository calls on deny** — `assertManagementWritesDenied` asserts `LogStatus.SECURITY` on all 12 results AND `factory.getCalls().isEmpty()` for all four `RecordingCollectionFactory`s plus empty in-memory stores. Allowlisted round-trip place→replace→remove verified against real in-memory collections on all four services.
8. **Bypass classes** — the only REST write path into the four management collections not gated by the allowlist is `Universal_Service` (`/universal/*` WRITE/DELETE endpoints on arbitrary collections), already tracked as **st-17b** per PLAN AMENDMENT 2 — not re-flagged as blocking. No other bypass class found: `SavedEntitiesExecutor`/`QuickEntitiesAccess` are internal non-REST tooling; `SecurityController` has no endpoints; no other controller touches the four services.
9. **Style** — matches repo conventions (ProcessingResult/LogStatus boundary discipline, comment style, `Permittion` naming consistent with existing methods, SECURITY-status denials). New code adds no secrets handling, no shared mutable state, no exception escapes.

## Findings

No blocking findings.

## Non-blocking observations

1. `ServiceReports_Service.replaceContentOfOwnedById` (PUT `/service-reports/replace-content-by-id`, service :354) remains an ownership-scoped write into the service-reports management collection that does NOT require allowlist membership — it requires `hasAccessForServiceReport(..., WRITE)` (bidirectional ownership). This is explicitly sanctioned by the approved design ("ownership-scoped operations keep the bidirectional-ownership model") and disclosed by the implementer; recorded here for plan-level awareness only — a non-allowlisted service can still write the `content` field of reports it owns.
2. `hasPermittionForServiceSelfModify` is currently unreachable-as-a-distinct-denial (the management gate denies non-allowlisted callers first), so its independent value is defense-in-depth/documentation of D2 intent. Acceptable as implemented; if a future step adds a non-allowlist write path to `/services`, the guard is already wired.
3. `isServiceInManagementWriters` re-parses the CSV per call — negligible cost (one `environment.get` + small split per request), consistent with the ADMIN_DATABASES precedent; no action needed.

## Verification evidence produced by this reviewer

- `mvn -B -ntp -f infra-plane/pom.xml test -Dtest='SecurityControllerManagementWriteTest,ManagementWriteAllowlistTest'` → 20/20 PASS, BUILD SUCCESS.
- Static enumeration of all write mappings and permission-gate call sites via grep/read (results above).

## Recommendation

APPROVED. No further review pass required for st-17 itself. The universal-surface bypass remains owned by st-17b; the owned-report content write is design-sanctioned.
