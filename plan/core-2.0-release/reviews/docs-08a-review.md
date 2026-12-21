# Review — docs-08a (data-models.md)

- **Step:** docs-08a — `docs/service/data-models.md` + `docs/service/README.md` + `docs/README.md` index row
- **Stage:** N4 docs parity (spec: `plan/core-2.0-release/sections/04-docs-parity.md` docs-08 SPLIT / docs-08a block, lines 145–149)
- **Review round:** r1
- **Date:** 2026-12-18
- **Reviewer:** independent subagent (did not implement)

## Verdict: APPROVED

## Evidence inspected

Artifacts:
- `docs/service/data-models.md` (284 lines, read in full)
- `docs/service/README.md`
- `docs/README.md` (service/ index row, line 19)

Source verified against (all under `infra-plane/src/main/java/io/github/dp3510/infra_plane/`):
- `models/service/Service_Model.java`, `models/config/Config_Model.java`,
  `models/service_report/ServiceReport_Model.java`, `models/token/Token_Model.java`,
  `models/service/{Permissions_Model,Report_Model,DataBase_Model,Collection_Model}.java`,
  `models/token/AllowedEndPoints_Model.java`
- `repositories/implementations/{Services,Configs,ServiceReports,Tokens,Universal}_RepositoryImpl.java`
- `loaders/env/MongoDBModule_EnvLoader.java`, `loaders/env/MongoDBSecrets_EnvLoader.java`,
  `modules/MongoDBModule.java`, `setters/MongoDBSetter.java`

Commands run by reviewer:
- `bash tools/docs/check-docs.sh` → **EXIT 0** (markdownlint 60 files / 0 issues;
  check-links OK with 3 pre-existing KNOWN-VIOLATIONs for planned docs/2.0.0 pages;
  check-mermaid OK, 6 blocks; check-freshness OK, 0 warnings)
- `grep -rn "createIndex\|Indexes\.\|createIndexes" repositories/` → **no hits**
  (confirms "no indexes" claim; only implicit `_id` index)

## Spot-check results (≥8 claims re-verified)

1. **Services BSON shape** — `Services_RepositoryImpl.place` (lines 161–221) /
   `fetchById` (lines 70–139): `_id`, `isActive`, `authHashKey`, `ownedConfigs`
   (array; empty `ArrayList` written when null/empty, lines 167–168),
   `ownedServiceReports` (embedded doc keyed by report id → permission-string
   arrays, lines 172–186), `ownedTokens` (array, lines 189–191), `dataBaseList`
   → dbName → `{collectionList: {collectionName → [perm strings]}}`
   (lines 193–221). Doc table matches exactly, including the two-level keying
   note and the empty-name skip (`continue` at lines 199/208).
2. **`dataBases` → `dataBaseList` rename** — Java field is `dataBases`
   (`Service_Model.getDataBases`); BSON key is `dataBaseList`. Confirmed.
3. **Configs / ServiceReports** — both write `_id`, `isActive`, `owners`
   (string array), `content` (embedded doc from `Map<String,Object>`);
   `Configs_RepositoryImpl` lines 98–102/130–134,
   `ServiceReports_RepositoryImpl` lines 96–102/128–134. Match.
4. **Tokens** — `_id`, `isActive`, `owners`, `allowedServices` embedded doc keyed
   by service id → `{allowedEndPoints: ...}`; `Tokens_RepositoryImpl` lines
   115–132 / 157–174 / 74–92. Match.
5. **Permissions as enum-name strings** — `Permissions_Model` is enum
   `READ/WRITE/DELETE`; writes use `.toString()`
   (`Services_RepositoryImpl` lines 181/213/262/294), reads use
   `Permissions_Model.valueOf(...)` (lines 90/127). Match.
6. **`validate()` requirements per model** — `Service_Model.validate()` requires
   id/authHashKey/ownedConfigs/ownedServiceReports/ownedTokens/dataBases
   (isActive never validated — primitive, always written);
   `Config_Model`/`ServiceReport_Model` require id/owners/content;
   `Token_Model` requires id/owners/allowedServicesMap. All match the doc's
   "Required" columns.
7. **`@Sensitive` annotations** — present on `Service_Model.authHashKey` and
   `Token_Model.id` (comment `// HASH`). Match.
8. **Namespace env mapping** — `MongoDBModule_EnvLoader.tryToLoad()` parses
   exactly the 8 documented vars into identically-named `MongoDBModule` static
   fields; `MONGO_DB_USE=false` skips and `clearDependentModules()` nulls the
   rest; `validate()` rejects nulls → "required when USE=true, no defaults"
   confirmed. `MongoDBSecrets_EnvLoader.processing()` loads
   `MONGO_DB_AUTH_{DATA_BASE,USER,PWD}` via `parseCharArray` into
   `LxSecretStoreInt`, skipped when `VaultModule.VAULT_USE` or auth disabled —
   all match.
9. **`MongoCollectionFactory.getCollection` never creates namespaces** —
   `collectionExistenceCheck` uses `listDatabaseNames()`/`listCollectionNames()`
   and `getCollection` returns error result otherwise
   (`MongoDBSetter.java` ~lines 158–178). Match.
10. **Universal repo guard** — body must be non-empty and contain non-empty
    `_id` string (`Universal_RepositoryImpl` lines 179–184). Match.
11. **place duplicate-`_id` behavior** — configs/service-reports check
    existance first (`Configs_RepositoryImpl:93`, `ServiceReports_RepositoryImpl:93`);
    services/tokens do not → rely on `_id` uniqueness. Match.
12. **Tokens write/read asymmetry (documented open question)** —
    `Tokens_RepositoryImpl.place:128` and `replaceById:170` append the
    `AllowedEndPoints_Model` **instance** under `"allowedEndPoints"`, while
    `fetchById:87` decodes it via `getList("allowedEndPoints", String.class)`.
    The doc's caveat (lines 157–166) is accurate, correctly hedged as an open
    question, and does not overstate certainty.

## Findings

**Blocking:** none.

**Non-blocking observations:**

- The mermaid `erDiagram` types embedded/array fields (`ownedConfigs`,
  `owners`, `allowedServices`, `dataBaseList`, `content`) as `string`. Cosmetic
  only; mermaid check passes and the prose tables carry the real types.
- `Service_Model` doc row for `dataBaseList` says "`{}` written on replace";
  `place` also writes the (possibly empty) document — wording is slightly
  narrower than reality but not wrong.
- Source bug noticed (out of scope, no doc change needed):
  `Tokens_RepositoryImpl.replaceById:179` returns
  `ProcessingResult.error(LogStatus.INFO, ...)` on the success path, and
  `Token_Model.validate()` returns `ProcessingResult.error(..., true)` for a
  null `allowedServicesMap` (payload `true` on an error result). The doc's
  neutral phrasing ("abort with the validator's WARNING log on failure")
  remains accurate; flagging for a future code step, not this one.
- `docs/service/README.md` marks `module-security.md` as "planned — docs-08b"
  while the plan assigns it to docs-08b's scope — consistent with the split;
  no issue.

## Acceptance criteria check

- All 9 models documented field-by-field vs `models/**` — PASS (9 model classes
  covered: Service, Config, ServiceReport, Token + 5 embedded).
- BSON wire shapes verified against repository impls — PASS (spot-checked
  above; wire keys genuinely differ from Java names as claimed).
- Namespace env mapping — PASS.
- No indexes claim — PASS (grep-verified).
- Mermaid erDiagram — PASS (check-mermaid OK).
- Tokens asymmetry documented honestly — PASS.
- `check-docs.sh` green, footers present — PASS (EXIT 0; both pages end
  `**Last verified:** 2.0.0-beta-01 — 2026-12-18`).
- `docs/README.md` index row accurate — PASS ("partially populated …
  docs-08a"; links resolve under check-links).

## Follow-up

No further review pass required for docs-08a. Recommended next action:
mark docs-08a APPROVED in STATUS.md and proceed to docs-08b/c per wave order.
