# Review — uapi-mdc-01 (round 1)

- Step: uapi-mdc-01 — Contract amendment: `timestampUs` on trades + book_ticker
- Stage: docs (consumer side, market-data-collector)
- Review round: 1
- Date: 2026-12-22
- Reviewer: independent reviewer subagent (prior reviewer lost in crash; this is a fresh review of the on-disk state)

## Verdict: APPROVED

## Evidence inspected

- `sections/consumer-steps.md` uapi-mdc-01 acceptance criteria (lines 39-56).
- `sections/consumer-contract.md` §1-§3 (decided contract: BSON-numeric `long timestampUs` duplicating `trade[3]`/`bookTicker[4]`; doc-first per contract §10 change control; empty series DBs → no migration).
- `market-data-collector/market-data-collector/notes/binance-archive-series-contract.md` — the only in-scope file (untracked, as expected: created by prior mdx work, amended by this step).
- `git status --porcelain` — 131 dirty entries, consistent with the documented pre-existing dev work (consumer-steps.md line 17: "~130 dirty files"); no commits beyond `248877b` on the current checkout.
- Docs gate run by reviewer: `cd /home/main/Projects/Repositories/own/apps/market-data-collector && bash tools/docs/check-docs.sh` → `docs checks: OK` (markdownlint 121 files 0 issues, links OK, mermaid OK, freshness OK).

## Acceptance-criteria verification

1. **§4.2 trades JSON example** — PASS. Lines 169-183: example contains `"timestampUs": <integer>` as a sibling of `"_id"` and `"trade"`; prose at lines 181-183 states it "is a top-level JSON number duplicating `trade[3]` as a numeric value: it exists so consumers can run indexed range scans on event time without parsing positional array elements". Matches consumer-contract.md §1/§3 verbatim in semantics.
2. **§4.6 book_ticker JSON example** — PASS. Lines 254-268: `"timestampUs": <integer>` present; prose at 267-268 states it duplicates `bookTicker[4]` "as a numeric value for indexed range scans".
3. **§4 preamble JSON-number rule** — PASS. Lines 149-151: "JSON numbers appear only for counts, the funding interval, and the top-level `timestampUs` query field on the event-keyed series (§4.2, §4.6)." The carve-out is explicit and no longer says "only counts and the funding interval".
4. **§10 change control / amendment record** — PASS. New `### Amendments` subsection (lines 465-480) records A-1 (2026-12-21) with full rationale: numeric indexable time field required by the bounded scan primitive; positional String elements cannot serve it (µs not fixed-width → lexicographic range broken; `$expr` coercion would force collection scans at 10-100× aggTrades volume, correctly cross-referencing the §6 COUNT policy table at line 359); **no migration** because series DBs were provisioned empty; payload arrays unchanged; doc-first per this section; implementation deferred to uapi-mdc-02/03.
5. **Docs gate green** — PASS, verified independently (command above).

## Contract consistency check

- Field name `timestampUs`, JSON-number (BSON long) type, and the two affected collections match `consumer-contract.md` §1-§3 and provider decision `api-and-security.md` §7.
- Scan endpoint referenced only generically ("universal API's bounded time-range scan primitive"); no incorrect endpoint/path claims in the doc. The provider contract (`POST /infra-plane/universal/fetch-ids-by-time-range`) is not contradicted anywhere in the amended text.
- Positional payload arrays documented unchanged (`trade[0..4]` all Strings; `bookTicker[0..4]` all Strings) — consistent with "what does NOT change" in consumer-contract.md §5.

## Scope / hygiene check

- Only the contract file is this step's scope; it is the sole file named in `touches` and the only file the implementer reported. The 131 dirty entries are the documented pre-existing dev state; this step is docs-only so no code could have been touched. No commits made (git log unchanged; file remains untracked, which is correct for this initiative's no-commit rule).

## Findings

None blocking. Non-blocking observations:

- The contract file remains untracked (`??`) — expected under the initiative's no-commit rule; flag for the publication stage only.
- Amendment A-1 references "§6 `COUNT` policy table" — verified §6 exists (line 329) and the trades COUNT rationale (line 359) supports the claim. Accurate.
- The file was created by earlier mdx-* work and is untracked, so there is no git diff to inspect; verification was by direct read of the current content. Content matches every acceptance criterion, so this is acceptable evidence.

## Re-review required?

No. Step approved as-is.
