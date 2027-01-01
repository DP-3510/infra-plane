# Review — uapi-mdc-04 (docs sync: stored-document shapes) — round 2

- Step: uapi-mdc-04 — stage docs — review round 2 (focused re-review of the
  round-1 delta) — 2026-12-21
- Repo: `/home/main/Projects/Repositories/own/apps/market-data-collector`
  (branch `main-dev`, uncommitted)
- Prior verdict: `reviews/review-uapi-mdc-04.md` — CHANGES_REQUESTED (one
  blocking finding: `notes/stored-document-contract.md` table rows ~143/147
  lacked `timestampUs`).
- Verdict: **APPROVED**

## Scope of this re-review

Only the delta requested in round 1: the two table rows in
`market-data-collector/notes/stored-document-contract.md`, confirmation that
COUNT-level validation text is unchanged, a repo-wide sweep for any other
stored-shape description still missing `timestampUs`, and a fresh
`check-docs.sh` run. Everything else was verified clean in round 1 and was not
re-litigated.

## Evidence inspected (all produced by this reviewer)

1. `market-data-collector/notes/stored-document-contract.md` read in full
   (185 lines):
   - Line 143 (`trades` / `trade` row):
     `{_id: tradeId, timestampUs: <µs int64>, trade: [price, quantity,
     quoteQuantity, tradeTimeUs, isBuyerMaker]}` — trailing clause states
     `timestampUs` is "the top-level numeric copy of `trade[3]` for indexed
     range scans (binance-archive-series-contract.md §10 amendment A-1)".
   - Line 147 (`book_ticker` / `bookTicker` row):
     `{_id: updateId, timestampUs: <µs int64>, bookTicker: [bestBidPrice,
     bestBidQty, bestAskPrice, bestAskQty, transactionTimeUs]}` — trailing
     clause states `timestampUs` is "the top-level numeric copy of
     `bookTicker[4]` for indexed range scans (binance-archive-series-contract.md
     §10 amendment A-1)".
   - Field order `_id` → `timestampUs` → payload array matches landed code
     (`TradesJsonParser.java:88`, `BookTickerJsonParser.java:80`, verified in
     round 1). `<µs int64>` is a numeric µs placeholder consistent with the
     note's contract-note style; the duplicated positional time element is
     correctly named (`tradeTimeUs` / `transactionTimeUs` at index 3 / 4).
     Both rows cite amendment A-1 by name and file — exactly the requested
     remediation.
   - COUNT-level text (lines 153–159) unchanged: "COUNT (trades, book_ticker,
     book_depth) stops at presence + doc-count parity — stored content is
     never fetched or compared." No edits there; semantics intact.
2. Reviewer-run docs gate:
   `cd /home/main/Projects/Repositories/own/apps/market-data-collector &&
   bash tools/docs/check-docs.sh` → `docs checks: OK` (markdownlint 0 issues
   / 121 files, internal links OK, mermaid OK, freshness OK 0 warnings).
   Exit code 0.
3. Reviewer-run sweep for residual stale shapes:
   - `grep -rn "timestampUs" --include="*.md" . | grep -v "docs/2.0.0/"` —
     all mentions are in `docs/service/data-models.md` (round-1 verified),
     `market-data-collector/notes/stored-document-contract.md` (the two fixed
     rows), and `market-data-collector/notes/binance-archive-series-contract.md`
     (uapi-mdc-01 amendment, §4.2/§4.6 + A-1). No orphaned description.
   - `grep -rEn '\{_id: (tradeId|updateId)|"trade": \[|"bookTicker": \[|
     trade: \[price|bookTicker: \[bestBid' --include="*.md" .` — every hit is a
     shape that already carries `timestampUs` (data-models.md:117/194,
     stored-document-contract.md:143/147,
     binance-archive-series-contract.md:172/257). Frozen `docs/2.0.0/`
     snapshots contain no such examples and are exempt.
   - No other markdown in the repo describes the trades/bookTicker stored
     document shape; `README.md` and `expl/` show no stored-doc JSON.

## Findings

### Blocking

None.

### Non-blocking observations

- The fix used the "add the field to the two rows" option (preferred over the
  table-note fallback) and matches the implementer's completion note exactly.
- Pre-existing dirty state untouched; no commits or branch ops observed for
  this step.

## Re-review requirement

No further pass required. uapi-mdc-04 acceptance is fully satisfied:
data-models.md examples (round 1) + contract-note table rows (round 2) now
describe the landed stored shape exactly, COUNT-level semantics preserved,
docs gate green.
