# st-15b review — Chunked reload refetch in SavedEntitiesReloadTask (P5 part 2)

- Step: st-15b (implementation)
- Review round: 1
- Date: 2026-12-22
- Reviewer evidence: `git diff` of the six touched files + full read of `SavedEntitiesReloadTask.java`; reviewer-ran `mvn -B -ntp -f infra-plane/pom.xml test -Dtest='SavedEntitiesReload*Test,SavedEntityStoreAdaptersTest'` → **30 tests, 0 failures, BUILD SUCCESS** (self-produced evidence). Wave-gate `mvn clean verify` reported GREEN by orchestrator.

## Verdict: APPROVED

## Evidence inspected

- `SavedEntityStoreInt.java` — new `default int refetchItems(List<String>)` (lines 41-63): null-safe, per-item `refetchItem` fallback loop. BC-safe (default method, source + binary compatible for external implementers).
- `SavedEntitiesReloadTask.java` — full file read (321 lines): wipe once at line 141 before the chunk loop; per-chunk cancellation checkpoint `saved-<key>-reload-chunk` (line 150); `refetchItems(subList)` per chunk (line 156); resolved count clamped to `[0, chunkIds.size()]` (lines 162-165); per-chunk `items` metric += chunk size (line 175); throttled `updateSteps(chunkEnd)` (line 181); NEW post-loop `saved-<key>-reload-finish` checkpoint (line 190) catches a cancel that arrived during the final chunk's fetch — strictly better than the old per-item loop, which had no post-loop checkpoint; `resolveBatchSize()` (lines 225-232) prefers the 3-arg ctor override, else lazily resolves `InfraPlanePerformanceModule.getUniversalBatchSize()` (same knob the st-15a repository impls chunk by), non-positive degrades to 1 — no infinite-loop risk.
- All four `Saved*StoreAdapter.java` — identical override shape verified in each diff: `ModuleManager.requireModule(<Repo>Int.class)` → WARNING + return 0 on missing module or failed/null `fetchByIds` result; models mapped by `getId()` into `HashMap` (null model/null id skipped); inserted via `Saved*.addBatch`; returns `resolved.size()`. Repository exceptions are not caught — they escape to the task exactly like a throwing `fetchById` did (parity confirmed; `FakeTokensRepository.fetchByIds` throwingIds path exercises this in `SavedEntitiesExecutorEngineTest`).
- `FakeSavedEntityStore.java` — `refetchItems` override counts `batchFetchCalls`/`batchFetchSizes` and delegates per-id to `refetchItem`, so `failingIds` semantics carry into batches.
- `SavedEntitiesReloadTaskTest.java` — 13 tests incl. new: 5 ids @ batch 2 → 3 fetches sized `[2,2,1]` with all values re-fetched and metrics asserted; cancel between chunks → exactly 1 batch fetch, 2 cached; unresolved aggregated across chunks (2 unresolved / 5 items); adapter end-to-end via real `SavedTokensStoreAdapter` + `FakeTokensRepository` asserting `assertSame` repo instances land in `SavedTokens` and 1 unresolved; legacy mid-loop cancel test pinned to batchSize=1 to preserve checkpoint granularity.
- `SavedEntitiesReloadGuardTest.java` — diff is unrelated mongo-state refactor (MongoDBModuleState); reload-guard semantics unchanged.
- Grep for `-reload-item` / `-reload-chunk` / `-reload-finish` consumers: only `SavedEntitiesReloadTask.java`, its test, `docs/service/saved-entities.md` (stale doc — see observations), and `target/` build artifacts. No code/test consumer depends on the old label.

## Checklist results

1. **Wipe-before-refetch**: `store.wipe()` still runs exactly once, before the loop (line 141); pre-wipe `-reload-start` checkpoint preserved. Cancel mid-run leaves wiped+partially-refetched cache — same exposure class as the old per-item loop (which also left partial state on cancel); chunk granularity is coarser but is the spec-sanctioned design ("checkpoints per chunk"). No new data-loss window.
2. **Cancellation**: per-chunk checkpoint before each fetch + new `-reload-finish` after the last chunk. The finish checkpoint fixes a real hole (cancel during final fetch previously reported success). `-reload-finish` is genuinely added and exercised by the engine cancelled-run path.
3. **Batch size resolution**: lazy `resolve()` at run time (module registered after construction still honored), ctor seam for tests, non-positive → 1. Verified `InfraPlanePerformanceModule.resolve()` falls back to defaults with WARNING when unregistered; default `universalBatchSize` is positive.
4. **Adapters**: all 4 overrides present and identical in shape; WARNING + 0 on module-missing and fetch-failure; exceptions propagate (parity with per-item). Consistent.
5. **Resolved-count clamp** `[0, chunkSize]`: correct defensive bound; prevents counter corruption from a misbehaving store.
6. **Metrics**: `items` counter increments by chunk size per chunk → totals identical to per-item; `unresolved` aggregated once at end; `fetch-nanos` recorded per chunk.
7. **BC**: default method keeps external `SavedEntityStoreInt` implementers source- and binary-compatible; the 2-arg ctor is retained and still used by `SavedEntitiesReloadWorkload` (line 81).
8. **Tests**: chunk boundaries, inter-chunk cancel, cross-chunk unresolved aggregation, and one real-adapter end-to-end test all present and reviewer-verified green (30/30).
9. **Label rename**: no external consumers of `-reload-item`; only `docs/service/saved-entities.md` still names it — explicitly deferred to st-26 (docs step depends on st-15b).

## Non-blocking observations

1. Only the Tokens adapter's `refetchItems` is exercised end-to-end; the other three adapters are untested copies of the identical pattern. Acceptable given byte-for-byte structural parity, but a parameterized sweep would be cheap insurance if a future step touches them.
2. Per-id "does not exist" WARNINGs from `QuickEntitiesAccess.fetchX` are gone on the batch path — missing ids are now surfaced only via the aggregate "reload finished with [n] unresolved entities" WARNING. This matches the st-15a contract ("no per-id error channel — st-15b counts unresolved by diff") and keeps skip reasons observable; noted for completeness.
3. `docs/service/saved-entities.md` lines ~148-156 still describe the per-item `-reload-item` checkpoint and `store.refetchItem(id)` loop — stale until st-26 syncs docs (in scope there).
4. Cancel now only observes cancellation between chunks, so up to `batchSize-1` extra fetches can complete after a cancel request vs. the old per-item granularity — inherent to the approved chunked design.

## Follow-up review required?

No — unless the orchestrator routes the doc-sync or adapter-sweep observations into a later step.
