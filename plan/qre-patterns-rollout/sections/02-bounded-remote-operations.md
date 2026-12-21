# Section 02 — Server-side bounded remote operations

## 1. Problem

`Universal_RepositoryImpl` (and its `Universal_RepositoryInt` contract) exposes caller-sized
batch operations with **no internal bounding**. Exactly **5** chunkable ops (method
declaration lines; one line-ref convention used across all plan docs):

| Method | Decl line | Current behavior |
|---|---|---|
| `checkExistanceManyById` | `Universal_RepositoryImpl.java:63` | single `find(in("_id", ids))` over the whole list |
| `fetchManyById` | `:124` | single `find(in("_id", ids)).into(new ArrayList<>())` |
| `placeMany` | `:188` | `bulkWrite(InsertOneModel list, ordered(false))` over the whole list (:199-205) |
| `replaceManyById` | `:243` | `bulkWrite(ReplaceOneModel list, ordered(false))` (:253-262) |
| `removeManyById` | `:295` | single `deleteMany(in("_id", ids))` (:306) |

`fetchAll` (:145) is a separate explicit non-goal — see §5. The four domain repos expose
only single-id ops plus unbounded `fetchAll()` (e.g., `Services_RepositoryImpl.java:147`);
they are out of scope.

Unbounded `$in` lists and bulk writes risk BSON 16 MB document limits, driver-side memory
spikes, and Mongo query-planner degradation on very large caller batches (SDK
`ChunkedFetchSupport` consumers already chunk client-side at 100–500 ids —
`research/qre-pattern-catalog.md` §2.2 — but the server must not rely on that).

## 2. Contract decision

**DECIDED: internal-only chunking — wire-compatible.**

- Repository **signatures do not change**; `Universal_RepositoryInt`, services, controllers,
  and the `ProcessingResult` REST envelope are untouched. SDK clients see identical request
  and response shapes.
- Each of the **5** ops loops over `List.subList` chunks of
  `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` (default **1000** — result-equivalent, bounds each
  Mongo round trip), runs the **existing per-op Mongo logic** per chunk, and merges results
  per the per-op rules in §3.2.
- **Behavior preservation is the rule, not just envelope preservation**: per-chunk ops keep
  the exact same driver calls (`bulkWrite` with `BulkWriteOptions().ordered(false)`,
  `deleteMany`, `find(in(...))`) — no `insertMany`, no ordering guarantees introduced, no
  validation-order changes. One residual partial-failure delta is inherent to chunking and
  is recorded as **OQ-8** — APPROVED by user as RAM-reduction hardening (return-correctness acceptance added to q04).

**Rejected alternatives:**

- *REST-visible hard caps* — breaks wire compat for legitimate large batches; violates the
  hard requirement (`plan/core-alignment/PLAN.md:43`).
- *Mandatory pagination params* — additive wire change requiring SDK coordination; out of
  scope.

## 3. Design

### 3.1 New pure helper — `tools/BatchingSupport.java`

Static, no Spring, no Mongo imports — fully unit-testable without a database (test infra
lands via core-alignment s06-02):

```java
public final class BatchingSupport {
    private BatchingSupport() { }

    // splits [0, size) into [start, end) index pairs of at most batchSize
    public static ProcessingResult<List<int[]>> chunkRanges(int size, int batchSize);
}
```

DP-3510 style: `ProcessingResult` return, try/catch body, one-param-per-line signatures,
`// TOOLS` section comment. `batchSize <= 0` or `size < 0` → `ProcessingResult.error`.

**Call-site contract (F4 fix — no unchecked `.getData()`):** the repository must handle
the result explicitly, same two-line pattern as every other repo method:

```java
ProcessingResult<List<int[]>> rangesResult = BatchingSupport.chunkRanges(ids.size(), batchSize);
if (!rangesResult.getSuccess())
    return ProcessingResult.error(rangesResult.getLog());

for (int i = 0; i < rangesResult.getData().size(); i++) {
    int[] range = rangesResult.getData().get(i);
    ...
}
```

(Enhanced-for is banned by DP style — index loop as shown.) This initiative removes 41
unchecked `.getData()` sites in q06; new code must not add a 42nd.

### 3.2 Repository changes — `Universal_RepositoryImpl` only

Common skeleton per op:

1. Resolve collection **once** via `FACTORY.getCollection(...)` (unchanged).
2. Read batch size from a **cached** config holder — see §3.3. Never call
   `InfraPlanePerformanceConfigurations.resolve()` per request (log spam —
   `ModuleManager.getAdditionalModules` logs 2× INFO per call; `sections/03` §3.5).
3. `BatchingSupport.chunkRanges(list.size(), batchSize)` with explicit result handling
   (§3.1), then per chunk `list.subList(range[0], range[1])`.

Per-op merge rules — **each preserves the existing driver call verbatim, per chunk**:

| Op | Per-chunk logic | Merge / result |
|---|---|---|
| `checkExistanceManyById` | `find(in("_id", chunkIds))` | pre-fill `HashMap` `false` for **all** ids upfront (existing behavior), set `true` per found doc across chunks |
| `fetchManyById` | `find(in("_id", chunkIds)).into(...)` | `documents.addAll(chunkDocs)` in chunk order; overall order = per-chunk driver order (same class of ordering as today — see OQ decision in `sections/01` §4 / PLAN §13) |
| `placeMany` | build `InsertOneModel` list over the chunk → `bulkWrite(models, new BulkWriteOptions().ordered(false))`, result ignored | static success message unchanged; **no ordering guarantee added, unordered partial-failure semantics preserved per chunk** |
| `replaceManyById` | **validate `_id` presence for ALL bodies upfront** (existing :255-258 loop runs before any write — must NOT move inside the chunk loop, or chunk 1 would commit before a later chunk's validation fails), then per chunk build `ReplaceOneModel`s → `bulkWrite(..., ordered(false))` | static success message unchanged |
| `removeManyById` | `deleteMany(in("_id", chunkIds))` per chunk | sum `getDeletedCount()` across chunks into the **same message shape** `"Successfully removed many data by id, [<total>]."` (:308) |

Failure semantics: any chunk throwing → `ProcessingResult.error(...)` propagates immediately
(same message conventions). **Recorded residual delta (OQ-8):** with N chunks, a failure in
chunk k means chunks k+1..N are never attempted, whereas today's single unordered
`bulkWrite`/`deleteMany`/`find` attempts the whole set server-side before reporting. The
`ProcessingResult` envelope outcome (error) is identical; the partial-write surface differs
only when a mid-list failure occurs. Approved by user (OQ-8); return-correctness review is a q04 acceptance item.

### 3.3 Cached config resolution (no per-request `resolve()` spam)

`ModuleManager.getAdditionalModules(key)` logs 2× INFO **per call** (core
`ModuleManager.java:266-278`). `Saved*.tryToClear()` runs per REST request and repo many-ops
run per REST call — uncached `resolve()` would flood logs on the hottest paths.

Spec (applies to `Universal_RepositoryImpl`, all four `Saved*` classes — see
`sections/04` §2.1, `sections/03` §3.5):

```java
private volatile InfraPlanePerformanceConfigurations performanceConfig;

private InfraPlanePerformanceConfigurations performanceConfig() {
    if (this.performanceConfig == null)
        this.performanceConfig = InfraPlanePerformanceConfigurations.resolve();
    return this.performanceConfig;
}
```

(`Saved*` classes use `private static volatile` + static accessor — same idiom.) Benign
race on first concurrent use is acceptable (resolve() is side-effect-free, WARNING logged
at most once per racer). This preserves QRE's "resolve() for consumers without injected
instances" pattern while honoring the log-volume contract — QRE's own call sites are
per-run setup, not per-request; infra-plane's are per-request, so caching is mandatory
here.

### 3.4 What is NOT changed

- `Universal_RepositoryInt` signatures, services, controllers — pass-through already.
- `MongoCollectionFactory.getCollection` per-call `listDatabaseNames`/
  `listCollectionNames` round trips (`MongoDBSetter.java:158-178`) — separate perf item,
  not this step.
- Domain repos — only unbounded `fetchAll`, covered by §5 non-goal.

## 4. depends_on / sequencing

- `depends_on: [q03-perf-config]` (external `core-alignment:s03-03` gate WAIVED per OQ-7;
  same-file ordering vs the `replaceById` sweep is preserved indirectly — q09, which also
  edits this file, serializes after q04).

## 5. `fetchAll` — removed entirely by q09 (user ruling, former OQ-1)

User ruled "fetch all is unsecure, remove it from infra-plane and sdk" — ALL five
`fetchAll` endpoints (Universal + 4 domain) are deleted by step `q09`, not bounded. This
section's scope is therefore exactly the 5 many-ops above; `fetchAll` (:145) is cited only
as evidence of the unbounded-read problem that motivated the ruling. See
`sections/07-fetchall-removal.md` for the removal spec and blast radius.

## 6. Acceptance evidence

- `grep -n "chunkRanges" infra-plane/src/main/java/io/github/dp3510/infra_plane/repositories/implementations/Universal_RepositoryImpl.java` → exactly **5** call sites (one per op in §1 table).
- `git diff` on `Universal_RepositoryInt.java`, `services/`, `controllers/` → empty.
- `grep -n "ordered(false)" .../Universal_RepositoryImpl.java` → still `ordered(false)` per chunk for placeMany/replaceManyById (no `insertMany`, no `ordered(true)`).
- `grep -n "getData()" .../Universal_RepositoryImpl.java` near `chunkRanges` call → result handled via `getSuccess()` check first.
- Unit tests (q08): `chunkRanges` edge cases — size 0, size == batchSize,
  size % batchSize == 0, size < batchSize, batchSize > size.
