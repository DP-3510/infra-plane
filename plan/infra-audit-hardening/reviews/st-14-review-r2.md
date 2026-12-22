# st-14 review round 2 — Evict-before-write cache ordering in entity repositories (C3)

- Step: st-14 fix-r1 (post-write evict + in-window-fetch regression tests)
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- Prior verdict: `reviews/st-14-review.md` (round 1, CHANGES_REQUESTED —
  read-through re-warm hole, false "no post-commit window" comment).
- All four entity impls re-read in full around the write paths
  (`repositories/implementations/{Services,Configs,ServiceReports,Tokens}_RepositoryImpl.java`):
  - `Services_RepositoryImpl.java:336-363` (replaceById), `:383-410` (removeById)
  - `Configs_RepositoryImpl.java:161-183` / `:208-230`
  - `ServiceReports_RepositoryImpl.java:161-183` / `:207-229`
  - `Tokens_RepositoryImpl.java:207-229` / `:254-276`
- `EntityRepositoryCacheOrderingTest.java` full read (823 lines, 28 `@Test`
  methods counted): 17 original + 8 in-window re-warm tests (:478-719) +
  3 new replace-failure coverage variants (:721-774).
- `WriteTestFakes.java:524-539` (`gateWrite`: scripted failure first, then
  hook — hook fires after pre-write evict, before store mutation) and
  `:575-592` (`failNextWrite`/`setWriteHook`).
- `plan/infra-audit-hardening/sections/remediation-design.md` §C3 (:384-397)
  and §S7 (:266-274).
- `STATUS.md` fix-r1 note (:236).
- Self-run verification: `mvn -q test -Dtest=EntityRepositoryCacheOrderingTest`
  in `infra-plane/` → **Tests run: 28, Failures: 0, Errors: 0**
  (surefire report `target/surefire-reports/...EntityRepositoryCacheOrderingTest.txt`).

## Round-1 finding resolution

### Finding 1 (BLOCKING) — RESOLVED

- Post-commit `Saved*.delete(id)` is present in all 8 write sites
  (replaceById + removeById × 4 repos), placed immediately after the driver
  call (`replaceOne`/`deleteOne`) and before the matched/deleted-count
  checks — i.e. it runs on **every non-exception outcome**.
- The false comment is replaced: each site now carries an honest two-part
  comment — pre-evict "closes the read-through re-warm hole" plus an
  explicit "Residual: a fetch straddling the post-commit evict can still
  cache pre-commit data — same class as the F14 check-then-act TOCTOU,
  documented in remediation-design S7".
- In-window-fetch regression tests genuinely simulate the race: inside
  `setWriteHook` (which fires post-pre-evict, pre-store-mutation) the test
  calls `repository.fetchById(id)` — reading the pre-write DB document —
  then `Saved*.add(id, model)`, exactly reproducing
  `QuickEntitiesAccess.fetch*`'s miss→fetch→add sequence. The test then
  asserts the re-warmed entry held PRE-write data
  (`inWindowWasPreWrite` / post-delete un-fetchable) and that the
  post-commit evict removed it; the follow-up `fetchById` confirms
  committed state is served. All 8 variants (replace+remove × 4 repos)
  present and green.
- Failure-coverage asymmetry (round-1 non-blocking F2) also closed:
  `serviceReplaceWriteFailureLeavesCacheEmpty`,
  `tokenReplaceWriteFailureLeavesCacheEmpty`,
  `serviceReportReplaceWriteFailureLeavesCacheEmpty` added (:721-774).

## Judgment calls requested by the orchestrator

- **Post-write evict on the 0-match WARNING path:** correct. A 0-match
  `replaceOne`/`deleteOne` means the entity does not exist in the DB at
  commit time; any entry re-warmed inside the window is definitionally
  stale (it holds a document that was concurrently removed or never
  existed post-race). Evicting is idempotent and self-healing — the next
  fetch repopulates from authoritative DB state. Keeping the evict
  unconditional also avoids a check-then-act gap between the count check
  and a conditional evict.
- **Pre-write evict still needed:** yes. Without it the old cached entry
  would be served for the whole evict→commit window; with both evicts the
  stale-serve window is bounded to the fetch DB-read→`add` straddle
  (microseconds-scale, F14-class), versus TTL-scale before.
- **Remaining stale path:** a fetch whose DB read precedes commit but
  whose `Saved*.add` lands after the post-commit evict can still cache
  pre-write data until idle-TTL. This is inherent to read-through
  caching without per-id locking/versioning and is the same class as the
  documented F14 authz TOCTOU; it is now honestly documented in-code at
  all 8 sites and covered by the S7 known-limitation framing. Acceptable
  residual — closing it would require a locking or versioning redesign
  outside this step's scope.
- **In-window test fidelity:** the hook observes the true pre-write store
  state (scripted failure fires before the hook, hook fires before store
  mutation), and the in-window `fetchById` reads the un-mutated store —
  a faithful single-threaded simulation of the interleaving. Green run
  self-verified.

## Non-blocking observations

- `remediation-design.md` §C3/S7 does not spell out the post-commit-evict
  straddle residual verbatim; the in-code comments carry the honest bound
  and reference S7/F14. A one-line doc touch-up could be folded into a
  later docs step (e.g. st-26 security-model docs) — not required here.
- Round-1 non-blocking F3 (`gateWrite` also gates `findOneAndUpdate`) was
  not addressed; still harmless — hooks filter by method name and no test
  scripts a failure on that name. Left as-is per non-blocking status.

## Verification evidence (self-produced)

- `mvn -q test -Dtest=EntityRepositoryCacheOrderingTest` → 28/28 PASS
  (surefire report inspected).
- Source inspection of all 8 post-commit evict sites, comment text, and
  test bodies as cited above.

## Required after fixes

No — step approved. No further review pass required for st-14.
