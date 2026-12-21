# Review — uapi-mdc-04 (docs sync: stored-document shapes)

- Step: uapi-mdc-04 — stage docs — review round 1 — 2026-12-21
- Repo: `/home/main/Projects/Repositories/own/apps/market-data-collector` (branch `main-dev`, uncommitted)
- Verdict: **CHANGES_REQUESTED**

## Evidence inspected

- `docs/service/data-models.md` lines 103–122 ("Stored trade document") and
  180–200 ("Stored bookTicker document"): both JSON examples show
  `"timestampUs": <integer>` between `_id` and the payload array — matching the
  landed field order (`_id`, `timestampUs`, payload). Prose states it is a
  top-level JSON number duplicating `trade[3]` / `bookTicker[4]` as a numeric
  value for indexed range scans, citing contract §10 amendment A-1.
  Footer: `**Last verified:** 2.0.0-beta-01 — 2026-12-21` — real system date
  is 2026-12-21 (verified via `date`), so no future-date freshness issue.
- Landed code: `tools/parsers/TradesJsonParser.java` ~line 88
  `documentNode.put("timestampUs", trade.getTradeTime());` and
  `tools/parsers/BookTickerJsonParser.java` ~line 80
  `documentNode.put("timestampUs", bookTicker.getTransactionTime());` — both
  getters return `long` (`models/Trade.java:56`, `models/BookTicker.java:61`),
  so Jackson emits a JSON integer (BSON long). `timestampUs` and the payload
  timestamp element read the SAME source field, so the doc claim "duplicating"
  is literally true per document. Payload arrays unchanged (5 Strings).
- Contract cross-check: `sections/consumer-contract.md` §1–§3 (BSON long µs,
  indexed range scans, amendment A-1 rationale, empty-DBs-no-migration) — all
  prose claims in data-models.md match.
- Reviewer-run verification: `cd market-data-collector && bash
  tools/docs/check-docs.sh` → `docs checks: OK` (markdownlint 0 issues / 121
  files, links OK, mermaid OK, freshness OK 0 warnings).
- Reviewer-run sweep: `grep -rn '"trade":\|"bookTicker":\|timestampUs' docs/
  README.md market-data-collector/notes/ expl/` — stored-doc JSON examples
  under `docs/` exist ONLY in `docs/service/data-models.md` (both updated);
  `notes/binance-archive-series-contract.md` already carries `timestampUs`
  (§4.2/§4.6 + amendment A-1, from uapi-mdc-01). Frozen `docs/2.0.0/` exempt
  and contains no such examples.
- Git state: repo on `main-dev`, large pre-existing dirty state; this step's
  file (`docs/service/data-models.md`, tracked `M`) shows no commits; no
  branch ops observed.

## Findings

### Blocking

1. **Stale stored-shape table missed by the implementer's sweep.**
   `market-data-collector/notes/stored-document-contract.md` lines 141–148,
   "Stored document shapes validated" table, still describes the `trades` and
   `book_ticker` stored documents WITHOUT the new field:
   - line 143: `{_id: tradeId, trade: [price, quantity, quoteQuantity,
     tradeTimeUs, isBuyerMaker]}`
   - line 147: `{_id: updateId, bookTicker: [bestBidPrice, bestBidQty,
     bestAskPrice, bestAskQty, transactionTimeUs]}`

   These are stored-document shape summaries in a committable contract note
   (linted by `check-docs.sh` — it is in the 121-file set). After uapi-mdc-02
   every newly written doc carries top-level `timestampUs`, so these rows no
   longer describe the landed shape. The implementer's completion note claims
   "`notes/stored-document-contract.md` has no trade/bookTicker shape
   examples" — that claim is incorrect; the table rows ARE shape descriptions
   of exactly those two series. The step goal is "Evergreen docs describe the
   landed document shape exactly"; this note is part of the same contract-doc
   family as `binance-archive-series-contract.md` (already amended).

   Requested change (precise): update the two table rows to include the
   top-level `timestampUs` field, e.g.
   `{_id: tradeId, timestampUs: <µs int64>, trade: [...]}` and
   `{_id: updateId, timestampUs: <µs int64>, bookTicker: [...]}` — or add a
   one-line note under the table stating both event-keyed series additionally
   carry the numeric `timestampUs` query field (contract §10 amendment A-1).
   Keep the COUNT-level validation semantics text unchanged (content is never
   compared for these series — `timestampUs` presence does not alter that).

### Non-blocking observations

- `docs/service/data-models.md` is tracked `M` with ~183 changed lines in the
  pre-existing dirty state, so the step's exact diff cannot be isolated via
  `git diff`; the `timestampUs` sections were verified by direct content read
  and match landed code. Acceptable given the repo-hygiene constraint
  (uncommitted dev work everywhere).
- The `<integer>` placeholder style in data-models.md matches the contract
  note's `<integer>` convention — consistent.

## Re-review requirement

Yes — one focused re-review after the implementer updates
`notes/stored-document-contract.md` (or explicitly justifies exclusion in
STATUS.md with orchestrator sign-off). Everything else verified clean; the
fix is a two-row table edit plus `bash tools/docs/check-docs.sh`.
