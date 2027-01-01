# Review — uapi-mdc-02

- Step: uapi-mdc-02 (market-data-collector, stage: implementation)
- Review round: 1
- Date: 2026-12-22 (verified 2026-12-21 local)
- Reviewer: independent reviewer subagent (task-to-impl pipeline)

## Verdict: APPROVED

## Evidence inspected

Files read in full (both untracked `??` in git, so content read directly, not via diff):

- `market-data-collector/src/main/java/io/github/dp3510/market_data_collector/tools/parsers/TradesJsonParser.java` (105 lines)
- `market-data-collector/src/main/java/io/github/dp3510/market_data_collector/tools/parsers/BookTickerJsonParser.java` (101 lines)
- `market-data-collector/src/main/java/io/github/dp3510/market_data_collector/models/Trade.java` — `private long tradeTime` (line 21), `public long getTradeTime()` (line 56)
- `market-data-collector/src/main/java/io/github/dp3510/market_data_collector/models/BookTicker.java` — `private long transactionTime` (line 24), `public long getTransactionTime()` (line 61)
- `sections/consumer-steps.md` uapi-mdc-02 acceptance; `sections/consumer-contract.md` §1, §3; `PLAN.md` §7
- `git status --porcelain` — both parser files are untracked (pre-existing ~86-file dirty state, confirmed as claimed; no commits made, last commits are unrelated historical ones)
- Command run by reviewer: `cd /home/main/Projects/Repositories/own/apps/market-data-collector && mvn -B -ntp -f market-data-collector/pom.xml clean compile` → **BUILD SUCCESS**, 127 source files, Java 21, ~4.5s. (Reviewer-produced evidence, not reused.)

## Acceptance criteria check

1. `TradesJsonParser.toDocument` adds `documentNode.put("timestampUs", trade.getTradeTime())` — **VERIFIED** at `TradesJsonParser.java:88`, immediately after the `_id` put (line 87). `getTradeTime()` returns `long` (`Trade.java:56`); Jackson `ObjectNode.put(String, long)` emits a JSON integer — not a String.
2. `BookTickerJsonParser.buildDocument` adds `documentNode.put("timestampUs", bookTicker.getTransactionTime())` — **VERIFIED** at `BookTickerJsonParser.java:80`, immediately after the `_id` put (line 79). `getTransactionTime()` returns `long` (`BookTicker.java:61`).
3. Positional payload arrays unchanged — **VERIFIED**: `TradesJsonParser.java:90-96` still builds the 5-element `trade` array via five `String.valueOf(...)` adds (price, quantity, quoteQuantity, tradeTime, isBuyerMaker); `BookTickerJsonParser.java:82-88` still builds the 5-element `bookTicker` array (4 `emptyToBlank` Strings + `String.valueOf(transactionTime)`). Every element is a JSON String; `documentNode.set("trade"|"bookTicker", payloadNode)` unchanged.
4. Compile — **VERIFIED green** (see command above).

## Contract consistency (consumer-contract.md §1, §3)

- Field name `timestampUs`, top-level next to `_id`, BSON long µs — matches §1 decision and §3 step requirements exactly.
- Same-source-field duplication confirmed: `timestampUs` and `trade[3]` both derive from `trade.getTradeTime()` (`TradesJsonParser.java:88` vs `:94`); `timestampUs` and `bookTicker[4]` both derive from `bookTicker.getTransactionTime()` (`BookTickerJsonParser.java:80` vs `:87`). Values are guaranteed identical per document.
- Header comments updated in both files to document the new top-level field (TradesJsonParser lines 17-23; BookTickerJsonParser lines 17-24) — matches step output "class-header comments updated to mention the field".

## Scope / hygiene

- Only the two declared files were touched; no unrelated changes observed in them. Repo remains on pre-existing dirty state; no commits, no branch ops by this step.

## Findings

- **Blocking:** none.
- **Non-blocking observations:**
  1. `timestampUs` is emitted as a JSON integer via Jackson `put(String, long)` — for µs values ~1.7e15 this stays within int64 and serializes as a BSON long downstream; consistent with the contract. No issue.
  2. Doc-first ordering satisfied: uapi-mdc-01 (contract amendment) was APPROVED 2026-12-22 before this implementation step ran.

## Follow-up

No further review pass required for uapi-mdc-02. Next step in chain: uapi-mdc-03 (parser test assertions + full MDC verify + dev-tests).
