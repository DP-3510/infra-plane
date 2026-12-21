# Review — docs-08c (saved-entities.md)

- **Step:** docs-08c — saved-entities page
- **Stage:** docs parity (section 04)
- **Review round:** r1
- **Date:** 2026-12-18
- **Verdict:** APPROVED

## Evidence inspected

Artifacts:
- `docs/service/saved-entities.md` (new, 232 lines, read in full)
- `docs/service/README.md` row for `saved-entities.md` (landed docs-08c)
- `docs/README.md` service-row update mentioning saved-entities.md (docs-08c)
- `docs/architecture/saved-entities.md` (untracked new tree; command-trigger table now routes `$ rl-*`/`$ pg-*` through `SavedEntitiesExecutor` + `SavedEntities{Reload,Purge}Workload`)

Source spot-checks (all independently verified, ≥10 claims):

1. **Four stores, identical shape** — `tools/saved_entities/Saved{Services,Configs,ServiceReports,Tokens}.java`: `private static HashMap<String,T>` + `HashMap<String,Long> lastActivity`, plain unsynchronized maps; API surface `contains/get/keySet/lastActivityList/add/update/delete/deleteAll/reloadAll` confirmed on `SavedServices.java:74-152` (other three identical per feat-02b review + matching grep).
2. **`reloadAll()` unused by commands** — grep shows no caller outside the four store classes; adapters call `deleteAll()` + per-id `QuickEntitiesAccess.fetchX` instead. Doc claim accurate.
3. **Env knobs** — `builders/env/modules/InfraPlanePerformanceModuleBuilder.java:40-44`: `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` parseLong default `600000L`, `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` parseInt default `10000`, plus `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` `1000`; all-or-nothing `getSuccess()` gate at :46-48; loader fallback to `new InfraPlanePerformanceModule()` at `loaders/L2DataLoadController.java:56-60`. Module fields `SAVED_ENTITIES_IDLE_TTL_MS`/`SAVED_ENTITIES_MAX_SIZE`/`UNIVERSAL_BATCH_SIZE` confirmed `modules/InfraPlanePerformanceModule.java:36-38`; `resolve()` WARNING fallback at :241-246.
4. **`-1` disables MAX_SIZE** — `SavedServices.java:48` `if (maxSize < 0) return;` (any negative disables; `-1` is the documented escape hatch — accurate).
5. **TTL/MAX_SIZE eviction** — `tryToClear()`/`enforceSizeBound()` at `SavedServices.java:29-72`: oldest-`lastActivity` eviction loop + WARNING "Saved services cache exceeded [max], evicted oldest entries." Confirmed.
6. **All 15 commands + interfaces** — `setters/L1CommandSetter.java:80-179`: 5×`ls-*`, 5×`rl-*`, 5×`pg-*` = 15 `placeCommand` calls. Interface check via grep: 4 list commands `extends SavedEntitiesListCommandBase` (`LxNonInteractiveCommandInt`), `$ ls-entities` implements `LxNonInteractiveCommandInt` directly, 5 `rl-*` implement `LxCommandInt`, 5 `pg-*` implement `LxNonInteractiveCommandInt`. Matches the doc table exactly.
7. **Fan-out order** — `ReloadSavedEntitiesCommand`/`PurgeSavedEntitiesCommand`/`SavedEntitiesListCommand` all fan out services → configs → reports → tokens. Confirmed.
8. **Output rows** — reload prints `TOTAL_ELEMENTS` (post-run `SavedServices.keySet().size()`), `WORKLOAD_RUN_ID`, `MESSAGE`; purge prints `PURGED_ELEMENTS`, `WORKLOAD_RUN_ID`, `MESSAGE`; list prints `TOTAL_ELEMENTS` + per-id seconds-remaining vs `PURGE_TIMEOUT_MS = 60_000L * 10L` = 600000 (`SavedEntitiesListCommandBase.java:19,46,63-65`). Empty-cache "no saved ... in RAM" messages confirmed in the four list commands.
9. **`SavedEntityStoreInt` 6-method contract** — `execution/SavedEntityStoreInt.java`: `getEntityKey`, `getStoreName`, `snapshotIds`, `wipe`, `refetchItem`, `purge`; no `ProcessingResult` wrapper; comments match doc description.
10. **4 store adapters** — `Saved{Tokens,Services,Configs,ServiceReports}StoreAdapter`: `public static final ... INSTANCE`, private ctor, entity keys `tokens/services/configs/reports`, store names `Saved tokens/services/configs/reports`, `refetchItem` → `QuickEntitiesAccess.fetch{Token,Service,Config,ServiceReport}(id) != null`, `purge()` = `keySet().size()` + `deleteAll()`.
11. **Engine internals** — `SavedEntitiesExecutor.java`: static `ENGINE_LOCK` (:49,:63,:104), `RUN_RESULT_AWAIT_MILLIS=2000`/`POLL=10` (:43-44), map bound 128 remove-on-read (:45,:290-293,:308), COMPLETED-only success (:234), non-COMPLETED → ERROR naming outcome (:235), unknown → WARNING "outcome unknown, check [$ exe-status]" (:232), purge count `<0` → ERROR (:147-148), `clearResults()` on engine re-creation (:187-193), identity check `{manager, workload, store}` (:173).
12. **Workload/task ids + internals** — `saved-<key>-reload`/`saved-<key>-purge` workload ids, `reload-saved-<key>`/`purge-saved-<key>` task ids; sorted `snapshotIds()` per run; checkpoint `saved-<key>-reload-start` BEFORE `wipe()` (`SavedEntitiesReloadTask.java:109,122`); per-item `reload-item` checkpoint + continue-on-failure; unresolved>0 → success-WARNING (:168-169); nested `saved-<key>-reload-items` bar throttled 250 ms (:30,152); metrics `.items`/`.unresolved`/`.fetch-nanos`; purge checkpoint `saved-<key>-purge-start` before wipe, per-run `AtomicLong` count channel reset in `fetchTasks()` (`SavedEntitiesPurgeWorkload.java:80-84`), metric `saved-<key>-purge.items`.
13. **architecture/saved-entities.md correction** — command table now states `$ rl-*` submits `SavedEntitiesReloadWorkload` via `SavedEntitiesExecutor.reload` and `$ pg-*` submits `SavedEntitiesPurgeWorkload` via `SavedEntitiesExecutor.purge`; verified accurate against `commands/entities/{reload,purge}/` sources (all call `SavedEntitiesExecutor.*` with the matching `*StoreAdapter.INSTANCE`).
14. **`bash tools/docs/check-docs.sh`** — run independently by reviewer: markdownlint 90 files 0 issues; check-links OK; check-mermaid OK (16 blocks); check-freshness OK; **EXIT 0**.
15. **Footer** — `**Last verified:** 2.0.0-beta-01 — 2026-12-18` present; freshness gate green.
16. **`PURGE_TIMEOUT_MS` claim** — `60_000L * 10L` = 600000 ms; doc calls it "hardcoded `PURGE_TIMEOUT_MS = 600000`" — value correct (expression form, same semantics).

## Findings

Blocking: none.

Non-blocking observations:

1. The doc sentence "any parse failure or **out-of-range value** fails the whole build" is precise only for `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` (the sole range-checked knob, `>= 1`); the two `SAVED_ENTITIES_*` knobs have no range validation — negative values are accepted by design (`MAX_SIZE < 0` = unlimited, negative TTL degenerates to evict-all). Identical loose phrasing already exists in the per-var pages under `docs/2.0.0/arguments/infra-plane/` (approved earlier), so this is consistent, not a new defect — noted for a possible future wording pass, not worth holding the step.
2. `RegisteredWorkload` is described as a "record"; it is a `private static final class` — the `{manager, workload, store}` field list is accurate; "record" reads as a data record, acceptable.
3. TTL boundary: code evicts when `keepTime >= idleTtlMs` (i.e. "idle for TTL or longer"), doc says "idle longer than this" — off-by-equality nit, immaterial.

## Verification commands run by reviewer

- `bash tools/docs/check-docs.sh` → EXIT 0 (all four gates green).
- `git status`/`git diff` on docs tree; full reads of `SavedEntitiesExecutor`, both workloads, both tasks, `SavedEntityStoreInt`, `SavedEntitiesListCommandBase`, one reload + one purge command, `L1CommandSetter` registration block, `L1HelpCommand` groups, `InfraPlanePerformanceModuleBuilder`, `L2DataLoadController`, `InfraPlanePerformanceModule`, `SavedServices`, all four store adapters, `SavedEntitiesPurgeResult`.

## Recommendation

Approve. No re-review required.
