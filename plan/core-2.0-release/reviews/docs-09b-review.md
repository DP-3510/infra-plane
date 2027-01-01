# Review — docs-09b (API interfaces/components contract pages)

- Step: docs-09b — stage: docs — review round: r1 — date: 2026-12-18
- Verdict: **CHANGES_REQUESTED** (one trivial factual fix; everything else verified clean)

## Evidence inspected (all produced by this reviewer, not reused)

Read in full: `docs/api/interfaces/repositories.md`, `docs/api/interfaces/services.md`,
`docs/api/interfaces/{README,endpoints-adjacent}.md` index, `docs/api/README.md`,
`docs/api/components/{security-controller,auth-hash-support,quick-entities-access,
mongo-collection-factory,universal-repository,performance-module,README}.md`.

Spot-checks vs source (infra-plane `src/main/java/io/github/dp3510/infra_plane/` +
core read-only `sdks/core`):

1. **Repository contracts (repositories.md)** — verified against
   `repositories/interfaces/*_RepositoryInt.java` (all 5 signatures match,
   `Universal_RepositoryInt` 10 methods incl. `HashMap<String,Boolean>` and
   `List<Document>` payloads) and all 5 `*_RepositoryImpl.java`:
   - `Tokens_RepositoryImpl.replaceById` returns
     `ProcessingResult.error(LogStatus.INFO, "Token replaced by id successfully.")`
     at line 179 — documented quirk CONFIRMED; no existence pre-check; `SavedTokens.update` still runs.
   - `Tokens_RepositoryImpl.place` writes the `AllowedEndPoints_Model` instance
     under `allowedEndPoints` (line 128) vs `fetchById` reading
     `getList("allowedEndPoints", String.class)` (line 87) — write/read asymmetry CONFIRMED.
   - `ServiceReports_RepositoryImpl.checkExistanceById` not-found branch returns
     `error(INFO, …, false)` at line 45 — CONFIRMED.
   - `Services_RepositoryImpl`: `place` null→`WARNING` (line 153, vs `ERROR` siblings),
     no duplicate `_id` pre-check, `replaceById`/`removeById` no existence pre-check,
     `fetchById`/`removeById` reject only `null` (empty passes), `isActive` defaults
     `false` (line 71) — all CONFIRMED.
   - `Configs_RepositoryImpl`/`ServiceReports_RepositoryImpl`: null/empty→`ERROR`,
     `validate()` propagation, duplicate→`WARNING`, missing-on-replace/remove→`WARNING`,
     `Saved*.update/delete` mirroring — CONFIRMED.
   - Self-registration: `ModuleManager.addModule(X_RepositoryInt.class, this)` in the
     4 fixed constructors; `Universal_RepositoryImpl` has none — CONFIRMED.
   - `SavedServices.update` no-op for uncached ids (`SavedServices.java:113-122`) — CONFIRMED.

2. **Service contracts (services.md)** — grep-verified every guard call:
   `Services_Service` 5 methods all `hasPermittionForActionInCollection` READ/WRITE/DELETE;
   `Configs_Service` same 5 + `fetchOwnedById`→`hasAccessForConfig` + `fetchOwnedList`→
   `isServiceAuthorized` + per-item `isActive ∧ approveConfigOwnerShip` (lines 138-151);
   `ServiceReports_Service` 8 methods incl. `fetchOwnedById` denial at `WARNING`
   (line 128) and `fetchOwnedList` always falling through to
   `error(SECURITY,"Access denied.")` (line 154) with `requestMarketId` typo param;
   `Tokens_Service.approveAccessToEndPoint`→`isAuthorizedTokenUsage` (line 122);
   `Universal_Service` `chekExistanceById` typo (line 29), no `dataBaseName`/
   `collectionName` fields, all 10 ops guarded on caller-supplied namespace;
   `Base_Service` confirmed NOT `@Service`. All CONFIRMED.

3. **security-controller.md** — `SecurityController.java` has exactly **8** public
   static boolean methods (approveConfig/ServiceReport/TokenOwnerShip,
   isServiceAuthorized, hasPermittionForActionInCollection, hasAccessForConfig,
   hasAccessForServiceReport, isAuthorizedTokenUsage) — inventory CONFIRMED.
   `String.equals` non-constant-time compare (line 101), bidirectional ownership,
   `isAuthorizedTokenUsage` two-principal check (tokenOwnerId credentials not
   required) — CONFIRMED. `ValidateAction`: null args→`ERROR`, unmatched
   dataBase/collection→`SECURITY` log, `serviceToServiceReport` non-matching id→bare
   `false` without log — CONFIRMED.

4. **auth-hash-support.md** — `hashAuthClearKey`/`hashHeaderValue` signatures and
   error contract match `tools/AuthHashSupport.java` exactly. Call-site counts
   grep-verified: `hashAuthClearKey` = Services 5, Configs 7, ServiceReports 8,
   Tokens 6, Universal 10 → **36** (+1 `hashHeaderValue` in `Tokens_Controller`
   for the `Id` header, ~line 112) — CONFIRMED. Core `Parse.toSha256(String)` at
   `core/tools/Parse.java:187`, lowercase zero-padded hex over UTF-8 — CONFIRMED.

5. **quick-entities-access.md** — 4 symmetric fetchers via
   `ModuleManager.requireModule`, `Saved*.contains` refreshes `lastActivity` +
   `tryToClear()` (`SavedServices.java:74-80`), WARNING "does not exist" on repo
   failure, no negative caching — CONFIRMED.

6. **mongo-collection-factory.md** — `MongoCollectionFactory` lines 152-181,
   `mongoClient()` 36-69, bean 147-150 — line refs CONFIRMED; live existence check
   (`listDatabaseNames`/`listCollectionNames` per call), `getCollection` error at
   `LogStatus.INFO`, no namespace creation, `mongoClient` null when
   `!WERE_LOADED`, credential gated on `MONGO_DB_AUTH` + 3 secrets — CONFIRMED.

7. **universal-repository.md** — `Universal_RepositoryImpl` + `BatchingSupport` +
   `InfraPlanePerformanceModule` fully read: per-call `getCollection`, chunked
   `in("_id",…)`/`bulkWrite(ordered(false))`/`deleteMany` for all five "many" ops,
   `placeMany` no `_id` validation, `replaceManyById` validates all bodies up front
   naming the index, `checkExistanceById`/`fetchById` `error(INFO,…)` on missing,
   `fetchById` `error(INFO,"No data found.")`, volatile cached `performanceConfig`
   + `resolve()` fallback default — ALL CONFIRMED.

8. **performance-module.md** — `InfraPlanePerformanceModule` defaults
   600000/10000/1000, `ARE_SET` semantics, builder `parseLong`/`parseInt`
   fallbacks + `UNIVERSAL_BATCH_SIZE <= 0` all-or-nothing failure
   (`InfraPlanePerformanceModuleBuilder.java:44-58`), `L2DataLoadController`
   non-fatal fallback (lines 52-63), `upsertPerformanceModule`
   existModule→replace|add + WARNING, BuilderRegistry key
   `INFRA_PLANE_PERFORMANCE_MODULE_KEY = "infra-plane-performance"` (line 22),
   addBuilder-first/replaceBuilder-same-class-only — ALL CONFIRMED.
   `SAVED_ENTITIES_MAX_SIZE < 0` skips bound (`SavedServices.enforceSizeBound`).

9. **Footers/links/gate** — all 8 new pages + 3 index READMEs end with
   `**Last verified:** 2.0.0-beta-01 — 2026-12-18`. `endpoints.md` untouched
   (mtime 07:57 predates docs-09b writes at 08:04-08:05). No docs-09b edits to
   `docs/2.0.0/**` or `infra-plane/src/**` attributable to this step.
   `bash tools/docs/check-docs.sh` run by reviewer → **EXIT 1**, but the single
   broken link is `docs/reference/conventions/coding-style-pointer.md:17 →
   result-statuses.md` — a docs-11-scope file created at 08:06-08:07, AFTER the
   docs-09b pages (08:04-08:05) and outside this step's touch domain (docs-11 is
   still PENDING in STATUS; likely a concurrently-running implementer). Zero
   link/markdownlint/mermaid/freshness violations in any docs-09b file.

## Findings

### Blocking

1. **`docs/api/interfaces/README.md` — "The six `@Service` contracts" is factually
   wrong.** There are exactly **five** `@Service` beans (`Services_Service`,
   `Configs_Service`, `ServiceReports_Service`, `Tokens_Service`,
   `Universal_Service`); `Base_Service` is explicitly documented in
   `services.md` itself as *not* a `@Service` (static helper, no credentials, no
   guard). Fix: reword to "The five `@Service` contracts plus the `Base_Service`
   status helper" or "The six service-layer contracts". One-line change.

### Non-blocking observations

- `check-docs.sh` is currently red repo-wide due to the docs-11 file above — not
  attributable to docs-09b, but the orchestrator must ensure docs-11 lands
  `result-statuses.md` (or fixes the link) before the N4 wave gate is declared
  green. Re-run `bash tools/docs/check-docs.sh` after that lands.
- `repositories.md` Tokens table lists parameter name `tokenId` while impls use
  `id`/`tokenToPlace` — matches the interface signature, acceptable.
- Doc consistently and accurately flags source quirks (INFO-level error
  payloads, `chek`/`requestMarketId` typos, `TEMPORALLY NO SECURE LAYERS`,
  allowedEndPoints asymmetry) rather than papering over them — good docs-sync
  discipline.

## Re-review requirement

Focused re-review of the single README wording fix; no full re-pass needed. All
other acceptance criteria verified independently against source.

---

## Re-review r2 — 2026-12-18 — verdict: APPROVED

Focused re-review of the single r1 blocking finding.

- `docs/api/interfaces/README.md:15` now reads "The five `@Service` contracts
  plus the unannotated `Base_Service` helper" — factually correct (5
  `@Service` beans + `Base_Service`, matching `services/` source and
  `services.md`'s own convention note).
- Count audit of the same file: `repositories.md` row says "five
  `*_RepositoryInt` contracts" — correct (5 interfaces); `endpoints.md` row
  "All 37 REST endpoints across 6 controllers" — correct (docs-09a, approved).
  No other numeric/`@Service` claims in `docs/api/README.md` or
  `docs/api/components/README.md`.
- `services.md` itself contains no "six @Service" claim.
- No other changes observed in scope; footers intact.

r1 non-blocking note resolved: at r1 `check-docs.sh` was EXIT 1 due to the
out-of-scope docs-11 file `coding-style-pointer.md:17 → result-statuses.md`.
For r2 the reviewer re-ran `bash tools/docs/check-docs.sh` → **EXIT 0**
(markdownlint 72 files 0 issues; check-links OK, 3 pre-existing
KNOWN-VIOLATIONs; check-mermaid OK 12 blocks; check-freshness OK 35 scanned /
25 exemptions) — `result-statuses.md` now exists (docs-11 work landed).

**docs-09b: APPROVED.**
