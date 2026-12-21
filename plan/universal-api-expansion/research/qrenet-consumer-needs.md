# QREnet consumer needs — missing document-access primitives in infra-plane

## 0. What exists today (baseline)

Infra-plane exposes exactly **8 id-keyed universal operations** — all reads/writes go through `_id` equality only:

- `infra-plane/.../controllers/Universal_Controller.java:32-178` — `chekExistanceById`, `checkExistanceManyById`, `fetchById`, `fetchManyById`, `place`, `placeMany`, `replaceById`, `replaceManyById`, `removeById`, `removeManyById`.
- `infra-plane/.../repositories/implementations/Universal_RepositoryImpl.java` — every query is `eq("_id", id)` / `in("_id", ids)` (lines 74, 113, 144, 178, 205, 272, 312, 339, 371). **There is no filter, range, sort, count, projection, or cursor primitive anywhere.** The controller is even marked `// TEMPORALLY NO SECURE LAYERS` (line 23).
- Client-side mirror: FE `interfaces/UniversalDocumentsGatewayInt.java:14-67` (`existDocsById`, `fetchDocById`, `fetchDocsById`, `placeDocs`, `replaceDocById`, `replaceDocsById`, `removeDocById`, `removeDocsById`), delegated 1:1 by `tools/gateways/InfraPlaneGateway.java` to the shared `InfraPlaneAdapter`.

## 1. THE KNOWN GAP — event-keyed series (`trades`, `bookTicker`)

### 1a. Exact stored document shapes (MDC)

Contract: `market-data-collector/market-data-collector/notes/binance-archive-series-contract.md` §4.2 (lines 164-178) and §4.6 (lines 244-260). Global rules (lines 145-155): `_id` is canonical unsigned decimal text; all values are Strings inside positional arrays; timestamps are µs (`...Us`).

**trades** — `_id` = `tradeId` (event id, not time):
```json
{ "_id": "<tradeId>",
  "trade": ["<price>", "<quantity>", "<quoteQuantity>", "<timestampUs>", "<isBuyerMaker>"] }
```
Writer: `tools/parsers/TradesJsonParser.java:76-99` — `documentNode.put("_id", String.valueOf(trade.getTradeId()))` (l.85), `payloadNode.add(String.valueOf(trade.getTradeTime()))` at index 3 (l.91), field name `"trade"` (l.93).

**bookTicker** — `_id` = `updateId` (per-symbol monotonic update id):
```json
{ "_id": "<updateId>",
  "bookTicker": ["<bestBidPrice>", "<bestBidQty>", "<bestAskPrice>", "<bestAskQty>", "<transactionTimeUs>"] }
```
Writer: `tools/parsers/BookTickerJsonParser.java:72-85` — `_id` from `bookTicker.getUpdateId()` (l.77), `transactionTime` at index 4 (l.84), field name `"bookTicker"` (l.85).

**Critical detail for the new primitive:** the only timestamp inside each document is a **String element inside a positional array** (`trade[3]`, `bookTicker[4]`). There is no top-level numeric time field and no secondary index. A range query must therefore either (a) match on the positional path (`"trade.3"` / `"bookTicker.4"` — lexicographic string compare, works only if zero-padded or numerically compared via `$expr`/type coercion) or (b) the contract must add a top-level `timeUs`/`timestampUs` field (contract change per §10, file lines 448-455). The `_id` itself (tradeId/updateId) is monotonic per symbol but *not* time-derivable.

### 1b. How FE loaders fetch today

Pipeline in `AbstractSeriesDataLoader.loadSeries` (`feature-engine/.../loaders/raw_market_data/AbstractSeriesDataLoader.java:216-320`):
1. Resolve `(dataBaseName, collectionName)` via `MarketDataStorageResolverInt` (l.235-244); absent `{market}_{series}_db_name` → WARNING clean skip (l.245-246).
2. `candidateDocumentIds(asset, rangeStartMicros, rangeEndMicros, interruption)` (l.248) — abstract; time-keyed series use `gridCandidateDocumentIds` (l.107-138) emitting one id per grid step.
3. Chunked `universalDocumentsGateway.fetchDocsById(chunkIds, db, collection)` paged by `maxIdsPerRequest` (l.262-271).
4. Per-chunk parse → filter `eventTimeMicros(item) ∈ [rangeStartMicros, rangeEndMicros)` (l.295-302) → global chronological sort (l.305-313).

The clean-skip path: `TradesDataLoader.java:50-58` and `BookTickerDataLoader.java:51-59` override `candidateDocumentIds` to return a WARNING `ProcessingResult.error` — `"the document id scheme is event-keyed and the documents gateway offers no bounded scan"`. Class comments (TradesDataLoader l.18-26, BookTickerDataLoader l.18-27) explicitly name the intended seam: *"a future secondary time index or range-scan gateway operation slots into candidateDocumentIds without touching the pipeline"*. Downstream, `processing/strategies/microstructure/MicrostructureSeriesExec.java:195` treats the absent series as a WARNING skip until "a bounded scan path exists".

All other FE loaders enumerate ids fine: `KlinesDataLoader`/`KlineVariantDataLoader`/`DerivativesMetricsDataLoader`/`BookDepthDataLoader` grid on `openTime`/`createTime`/`snapshotTime` µs; `FundingRateDataLoader` builds composite `"<symbol>:<calcTimeUs>"` ids via `documentIdForTimestamp` override; `AggTradesDataLoader` chunks explicit aggTradeId lists (`AggTradesDataLoader.java:28` `MAX_IDS_PER_REQUEST = 10000`, fetch at l.178).

### 1c. Query shape that would unblock

A **bounded time-range scan** per `(dataBaseName, collectionName)`:
- **Filter:** a time field in `[rangeStartMicros, rangeEndMicros)`. With today's shapes that's `trade.3` / `bookTicker.4` (string, µs) — needs numeric comparison; cleanest is a contract change adding a top-level numeric `timestampUs` field at write time, secondarily indexed.
- **Sort:** ascending on that time field (loaders re-sort anyway, but server-side order enables page cursors).
- **Bounding:** page/limit + continuation (cursor or `{fromId}` resume) — the FE contract §8.2.3 (`contract` lines 427-429) mandates *"no whole-window materialization"*; a day of `trades` is 10–100× aggTrades volume (`contract` l.351). Pages should default to ≤ `FEATURE_ENGINE_MAX_IDS_PER_REQUEST` (default/ceiling 10000, `FeatureEnginePerformanceConfigurations.java:30-31`).
- Optionally an **id-list projection variant** (`fetchIdsByTimeRange`) so the existing id-chunked fetch/parse pipeline is reused verbatim — ids feed straight into the current `fetchDocsById` chunk loop; this is the minimal-server-change design since FE already does per-chunk parse + range filter + sort.

## 2. All other universal-API usages — access-pattern census

**market-data-collector** (`src/main`):
- `processing/ProcessingValidator.java:275` — `existDocsById` batched existence (`validateSeriesIds`, also used by integrity validators for COUNT parity).
- `processing/handlers/DataHandler.java:623,736,1036` — `placeDocs` writes; `fetchDocsById` for kline/aggTrade content compare.
- `tools/writers/StreamingClusterWriteSupport.java:235` — `placeDocs` per full cluster (bounded `MDC_SAVE_BATCH_SIZE`).
- `tools/writers/DocumentWriteSupport.java:107,168` — `placeDocs`/`replaceDocsById` repair batches (used by `GenericSeriesIntegrityValidator.java:198,249`, `StreamingSeriesIntegrityValidator.java:326`, `GenericBinanceSeriesCollector.java:142`).
- `RemoteConfigurationsSetter.java:140,164` `fetchOwnedConfigById`; `RemoteReportSetter.java:183,253` `fetchOwnedReportById`/`replaceOwnedReportContentById`; `DateHandler.java:228` report content replace.

**feature-engine** (`src/main`):
- Series loads (above). `processing/handlers/SchemaDocumentPersistence.java:332,357,379` — `existDocsById` → `placeDocs` → `fetchDocById` verify.
- `processing/validators/GatewayDocumentIdsValidator.java:258` — `existDocsById`.
- `tools/persistence/ReconciledDocumentSynchronizer.java:194,241,257` — exist → place/replace reconcile.
- `tools/persistence/ReconciledDocumentRemover.java:418,544` — `existDocsById` → `removeDocsById` (feature docs are enumerable by id — time-keyed).
- `RemoteConfigurationsSetter.java:59,84`, `RemoteReportSetter.java:69,128`, `RemoteServiceReportCoordinator.java:1281` — owned entities.

**quant-research-engine** (`src/main`): all id-keyed. Chunked reads via `tools/loaders/ChunkedFetchSupport.java` (`fetchDocsById` l.153/167-198, `foldDocsById` l.251+ — streaming fold keeping residency O(chunkSize)). Repositories: `ArtifactsRepository` (fetch/fold chunks+positions, l.70,128,168-267), `ModelArtifactsRepository` (l.60,97,152,175), `ModelSearchRunsRepository`/`ModelTrainingRunsRepository` (fetch, place-or-replace guarded by exist check, remove; l.60,92,161-163,204), `ResearchTrialsRepository` (l.61,93,160), `SimulationsRepository`, `WorkspaceRepository` (incl. `REGISTRY_DOCUMENT_ID` l.69), `CandidatesRepository`, `EventsRepository` (l.58,126), `CheckpointsRepository`, `ConfigurationsRepository`, `DatasetHashesRepository` (l.54,126-150 — fetch → place-or-replace), `IdCountersRepository` (l.54-79 — fetch → replace-or-place counter doc), `InfraPlaneDocumentExistenceChecker` (`existDocById`, l.67), `DocumentBulkWriteSupport` (l.229 `existDocsById` partition → `placeDocs`/`replaceDocsById` batches; comment l.22-23 documents the "replace is not an upsert" retry discipline). Owned entities: `RemoteConfigurationsSetter`, `RemoteReportSetter`, `OwnRemoteReportRepository`.

**Missing primitives check:** the only uncovered pattern found is the event-keyed time-range scan. No consumer needs `count`, `delete-by-filter`, `fetch-all`, or `exists-by-filter` today — MDC integrity COUNT parity enumerates archive ids and uses batched `existDocsById`; FE deletion enumerates feature ids; QRE ids are deterministic.

## 3. QRE-specific needs — covered by fetch-by-id?

Yes, with one structural note. Every QRE document family is fetched by **caller-known ids**:
- Artifact ids are deterministic `<prefix>%06d` sequences generated and tracked by `tools/ids/SequentialIdRegistry` (`SimulationEngine.java:314-318` — `position-<simId>-`, `order-<simId>-`, `fa-chunk-<simId>-`; explicit-id cap `QRE_ID_REGISTRY_MAX_EXPLICIT_IDS` default 65536, `SimulationPerformanceConfigurations.java:67`).
- Resume path persists id registries *inside* checkpoint documents (`CheckpointDocumentBuilder.java:100-130` — `position_ids`, `order_ids`, `financial_action_chunk_ids` arrays; parsed back by `CheckpointDocumentParser.java:155` via `SequentialIdRegistry.formatId`).
- Trial/run/artifact ids are caller-supplied lists (`fetchResearchTrials`, `fetchModelSearchRuns`, `fetchModelTrainingRuns`, `fetchModelArtifacts` all take `List<String> ids`).
- `WorkspaceRepository` uses a single `REGISTRY_DOCUMENT_ID` doc as the workspace listing — no collection-list primitive needed.

So QRE needs **no new primitive for artifacts/trials/reports** — fetch-by-id + the deterministic-id + checkpoint-id-registry scheme covers everything. Caveat worth recording: this is why no "list ids in collection" requirement exists anywhere; if a future flow must enumerate documents of a collection without a registry doc, that would be a second gap, but nothing today requires it.

## 4. Volume / residency constraints (bounding requirements for the new primitive)

- **FE:** `FEATURE_ENGINE_MAX_IDS_PER_REQUEST` default/ceiling **10000** (`FeatureEnginePerformanceConfigurations.java:30-31`, env builder rejects >10000, `...Builder.java:87-88`). `FEATURE_ENGINE_PARALLEL_DAY_HEAP_BUDGET_MB` default 2048, min 256 (l.33-34) gates per-day parallelism. Contract §8.2.3 forbids whole-window materialization; §6 marks `trades` volume at **10–100× aggTrades** (`contract` l.351) and `book_ticker` moderate (l.355). ⇒ A scan endpoint MUST page; returning a whole day of trades in one response would violate the residency rule the loaders were built around.
- **MDC write side:** high-volume series stream in `MDC_SAVE_BATCH_SIZE` clusters, never materializing a day (`contract` l.138-141; `StreamingClusterWriteSupport.java:24-235`).
- **QRE:** mandatory streaming-batches rule (`AGENTS.md` l.23-41): RAM must be O(batch + live state); `foldChunks`/`foldPositions` keep residency O(chunkSize); `QRE_ARTIFACT_*_FETCH_CHUNK_SIZE`, `QRE_MODEL_ARTIFACT_FETCH_CHUNK_SIZE` (default 200), `QRE_DATASET_SLICE_*` bound every read. Any new scan primitive consumed by QRE must expose page size + cursor so folds stay O(page).

## 5. Recommended primitive (for the plan)

One operation suffices to unblock everything found: **`fetchDocsByTimeRange`** (or `fetchIdsByTimeRange` + existing `fetchDocsById`):

- request: `dataBaseName`, `collectionName`, time field (or fixed `timestampUs` convention), `fromInclusive`, `toExclusive`, `limit`, continuation token/`lastSeenId`;
- response: ordered page + `nextCursor`;
- server needs a supporting index — implies an MDC contract change adding a top-level numeric `timestampUs` to `trades`/`book_ticker` docs (or indexing `trade.3`/`bookTicker.4` with numeric coercion).

FE integration point is already reserved: implement `candidateDocumentIds` in `TradesDataLoader`/`BookTickerDataLoader` to call the scan (id-projection variant reuses the entire existing chunked pipeline and its `§8.2` compliance). No other consumer needs changes; QRE needs nothing new.
