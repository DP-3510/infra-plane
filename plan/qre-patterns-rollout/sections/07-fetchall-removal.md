# Section 07 — `fetchAll` removal (user ruling, former OQ-1)

## 1. Ruling

User: "fetch all is unsecure, remove it from infra-plane and sdk" + "Remove endpoint + SDK
method". Interpreted as **all five `fetchAll` endpoints** — Universal plus the four domain
controllers share the identical unbounded-read exposure; the ruling is categorical
("fetch all"), not Universal-specific. If the user intended Universal-only, the domain
part of q09 is mechanically separable (same edit shape, independently revertable) —
recorded here so the interpretation is explicit, not silent.

## 2. Verified blast radius (disk-checked 2026-12-13)

**infra-plane server — 5 vertical slices, identical shape:**

| Layer | Files | Surface |
|---|---|---|
| Endpoints | `controllers/{Universal,Services,Configs,Tokens,ServiceReports}_Controller.java` | `@GetMapping(..._FETCH_ALL_END_POINT)` + `fetchAll(...)` method each (`Universal_Controller.java:76-84`, `Services_Controller.java:44-50`, `Configs_Controller.java:44-50`, `Tokens_Controller.java:51-57`, `ServiceReports_Controller.java:52-58`) |
| Constants | `additional_modules/configs/EndPointConfigurations.java` | `SERVICES_FETCH_ALL_END_POINT` :17, `CONFIGS_...` :30, `TOKENS_...` :45, `SERVICE_REPORTS_...` :58, `UNIVERSAL_...` :78 |
| Services | `services/{Universal,Services,Configs,Tokens,ServiceReports}_Service.java` | `fetchAll(...)` pass-through methods |
| Repository contracts | `repositories/interfaces/*_RepositoryInt.java` | `fetchAll()` decls (`Universal_RepositoryInt.java:18`, domain ints :14 each) |
| Repository impls | `repositories/implementations/*_RepositoryImpl.java` | `fetchAll()` bodies (`Universal_RepositoryImpl.java:145`, domain impls e.g. `Services_RepositoryImpl.java:147`) |

**Internal consumers: NONE.** Verified — `QuickEntitiesAccess` (`tools/QuickEntitiesAccess.java:28-90`)
fetches per-id via `fetchService/fetchConfig/fetchServiceReport/fetchToken`; `Saved*.
reloadAll()` iterates ids → `QuickEntitiesAccess.fetchX(id)` (`SavedServices.java:100-110`);
`SecurityController`/`ValidateAction` use only `QuickEntitiesAccess`. No service, command,
or loader calls `fetchAll`. Removal is a pure dead-surface delete — **no replacement logic
needed**.

**SDK (`sdks/infra-plane-integration-sdk`) — write scope EXTENDED for this removal only:**

- **No `fetchAll` client method exists.** `InfraPlaneAdapter` exposes `fetchDocById`,
  `fetchDocsById`, `fetchOwnedConfigById`, `fetchOwnedReportById` — nothing calls
  `/fetch-all`. QRE grep for `fetchAll`/`FETCH_ALL` = 0 hits; sibling apps unaffected.
- Only residue: 5 dead constants in SDK `configs/EndPointConfigurations.java`
  (`SERVICES/CONFIGS/TOKENS/SERVICE_REPORTS/UNIVERSAL_FETCH_ALL_END_POINT`, lines ~14-75).
  Remove them — they are the "SDK method" surface that existed.

**Consumer-app refactor: separate initiative (recorded break).** No in-ecosystem caller
uses fetch-all today; any external/legacy client calling `GET .../fetch-all` will get 404
after deploy. Recorded in CHANGELOG (q09 acceptance) — consumer migration is explicitly
out of scope per user instruction.

## 3. Step spec (q09)

One step, one concern (vertical dead-surface removal), DP-3510 style:

1. Delete the 5 controller `fetchAll` methods + their `@GetMapping` annotations (keep
   surrounding methods/imports tidy — remove now-unused imports per file, e.g.
   `List<...>`/`Document` only if no other method needs them).
2. Delete the 5 `*_FETCH_ALL_END_POINT` constants from infra-plane `EndPointConfigurations`.
3. Delete `fetchAll` from the 5 `*_Service` classes.
4. Delete `fetchAll` decls from the 5 `*_RepositoryInt` interfaces and bodies from the 5
   `*_RepositoryImpl` classes.
5. SDK repo (`sdks/infra-plane-integration-sdk/infra-plane-integration-sdk/`): delete the 5
   dead `*_FETCH_ALL_END_POINT` constants from `configs/EndPointConfigurations.java`.
   **Only** this file in the SDK — nothing else.
6. `CHANGELOG.md` (repo root): entry under unreleased/current version documenting the
   removed endpoints as a **breaking REST change**.

Ordering inside the step: bottom-up (impls → ints → services → controllers → constants)
keeps the tree compilable at each edit; final state is what matters for `clean verify`.

## 4. depends_on / conflicts

- `depends_on: [q04-bounded-ops, q06-auth-hash-sweep]` — q04 and q06 edit
  `Universal_RepositoryImpl.java` and all 5 controllers respectively; q09 deletes methods
  in the same files. Serializing avoids textual conflicts.
- q09 vs q05 (`Saved*`): no file overlap (verified — Saved* never calls fetchAll).

## 5. Acceptance

- `grep -rn "fetchAll\|FETCH_ALL\|fetch-all" infra-plane/src` → 0 hits.
- `grep -rn "FETCH_ALL" /home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk/infra-plane-integration-sdk/src` → 0 hits.
- `git diff` on SDK limited to `configs/EndPointConfigurations.java` only.
- `mvn -B -ntp -f infra-plane/pom.xml clean verify` green (infra-plane).
- SDK still compiles: `mvn -B -ntp -f /home/main/Projects/Repositories/own/sdks/infra-plane-integration-sdk/infra-plane-integration-sdk/pom.xml clean verify` — **verify exact module path/pom at execution** (SDK repo layout: module dir `infra-plane-integration-sdk/`; confirm pom location before running).
- `CHANGELOG.md` contains a breaking-change entry naming the removed `/fetch-all` routes.
