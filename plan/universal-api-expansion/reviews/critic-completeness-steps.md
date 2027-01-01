# Critic verdict — completeness / step-sizing / verification-realism lens

- Initiative: universal-api-expansion
- Plan version reviewed: PLAN.md + sections/{api-and-security,consumer-contract,consumer-steps,sdk-surface}.md + research/* as of 2026-12-21 (STATUS: DRAFT, pre-approval)
- Lens: completeness of the end-to-end path, step sizing for fresh-context implementers, realism of acceptance criteria and verification commands, PLAN.md format compliance, consistency of deviation-sensitive decisions.

## Verdict: APPROVE

The plan is complete, correctly decomposed, and verifiable for this lens. Findings below are advisory (non-blocking); none requires a plan revision before user approval, though two are worth a planner touch-up.

## Verified end-to-end trace (all links present)

1. **MDC write**: `TradesJsonParser.toDocument` (`market-data-collector/src/main/java/.../tools/parsers/TradesJsonParser.java:76-98`) and `BookTickerJsonParser.buildDocument` (:72-88) are the only doc builders for the two series; `uapi-mdc-02` adds `timestampUs` as JSON integer via Jackson-3 `ObjectNode.put` — `trade.getTradeTime()`/`bookTicker.getTransactionTime()` return `long` (`models/Trade.java:56`, `models/BookTicker.java:61`). Contract doc-first step `uapi-mdc-01` precedes it correctly.
2. **Stored-shape safety**: integrity validation for `trades`/`book_ticker`/`book_depth` is COUNT-level only (`StreamingSeriesIntegrityValidator.java:35-42` header, verified); `ArchiveContentValidator` validates archive file content, not stored docs — the new field cannot break it. Parser tests exist (`TradesJsonParserTest.toDocumentBuildsContractShape`, `BookTickerJsonParserTest`) and are inside `uapi-mdc-03` touches with an explicit escape clause for any shape-asserting test. Dev tests live under `src/main/java/.../dev_tests/` for MDC — matches the step's touches.
3. **FE scan**: `UniversalDocumentsGatewayInt` (`feature-engine/src/main/java/.../interfaces/UniversalDocumentsGatewayInt.java:14-67`) gains one method; the only production implementor is `InfraPlaneGateway` (`tools/gateways/InfraPlaneGateway.java:20`), and exactly three test fakes implement the interface (`fakes/InMemoryInfrastructureGateway.java:27`, `dev_tests/fakes/PersistentFakeDocumentsGateway.java:28`, `dev_tests/fakes/NonRetainingScaleGateway.java:37`) — all named in consumer-contract §4.3 and covered by uapi-fe-02/uapi-fe-03. The transitional `default` method (OQ-3) keeps every implementor source-compatible — verified no other implementors exist in MDC/QRE (they consume the SDK adapter directly, not this interface).
4. **Loader seam**: `candidateDocumentIds` is `protected abstract` (`AbstractSeriesDataLoader.java:76`); `loadSeries` resolves `dataBaseName` (per-series via `storage.getSeriesDataBaseName(seriesDataBaseKey)`, :243) and `collectionName` (:256) BEFORE calling it (:248) — the planned signature change is implementable exactly as specified. Disabled-series WARNING clean-skip happens before the call, satisfying the fe-02 "skip before any scan" acceptance.
5. **SeriesComputationInput**: verified it is a downstream container of parsed items (`interfaces/series/SeriesComputationInput.java:35-63`) — no change needed; correctly absent from the plan.
6. **book_depth/liquidations**: `book_depth` is grid-keyed via `BookDepthDataLoader` (extends `AbstractSeriesDataLoader`, `snapshotTime`-derived ids) — no `timestampUs` needed; `liquidations` is conditional/P3 (contract §4.8) — recorded as consumer-contract OQ-5. No missing link.
7. **Microstructure strategy**: `MicrostructureSeriesExec.java:195` stale "no bounded scan path" message confirmed verbatim and included in uapi-fe-01 touches.

## Step sizing

- 13 provider-side steps (ip-01..09, sdk-01..03, verify) + 9 consumer steps (uapi-mdc-01..04, uapi-fe-01..05) = 22 total. Each has the full schema (id/stage/title/goal/depends_on/touches/inputs/outputs/acceptance/size) and is sized to one concern with explicit file:line inputs. The two largest — ip-03 (repo scan core) and uapi-fe-01 (pipeline seam) — are fully specified down to filter/sort/projection semantics in api-and-security §4-6 and consumer-contract §4.2, so no design invention is required; both are acceptable for one focused session.
- Dependency order verified: ip-01+ip-02 → ip-03 → ip-04 → ip-05; ip-06 (fakes) → ip-07; ip-08 ← {ip-01,ip-04,ip-05}; ip-09 ← {ip-05,ip-07,ip-08}; sdk-01 → sdk-02 → sdk-03; verify ← {ip-09, sdk-03}. Cross-plan edge `sdk-01` → `uapi-fe-04` is explicit in consumer-steps.md:186 (with the required `mvn install` of the SDK SNAPSHOT noted). `uapi-mdc-01` → `uapi-mdc-02` doc-first ordering correct per MDC change-control §10.

## Verification realism — all commands checked against real repos

- infra-plane: no root pom; `mvn -B -ntp -f infra-plane/pom.xml clean verify` correct (research §7, `infra-plane/pom.xml` exists). `tools/docs/check-docs.sh` exists at repo root.
- SDK: `mvn -B -ntp -f infra-plane-integration-sdk/pom.xml clean verify` correct (no root pom); `tools/docs/check-docs.sh` exists; `RequestsBuilderContractTest.java` exists at the cited package-mirrored path; `docs/api/components/InfraPlaneAdapter.md` exists.
- MDC: `mvn -B -ntp clean verify` + the dev-tests classpath runner match AGENTS.md verbatim; `tools/docs/check-docs.sh` lints ALL committable markdown including `notes/` (verified `list-md-files.sh` scope) — uapi-mdc-01's acceptance is accurate.
- FE: `mvn -B -ntp clean verify`, `./scripts/run-dev-tests.sh` (exists at repo root), `tools/docs/check-docs.sh` (exists) — all match AGENTS.md.
- Live e2e is correctly gated: uapi-fe-04 acceptance marks the live check "manual, evidence in STATUS.md" with an explicit deferral path if infra is unavailable.
- The all-behavior-tested invariant is addressed: ip-06/07/08 (repo/service/controller/knob), sdk-02 (builder contract), uapi-mdc-03 (parser shape + full suite + dev tests), uapi-fe-02/03 (fake scan semantics + dev-test expectations).

## PLAN.md format compliance

Header block (slug/dates/STATUS) + 13 numbered `##` sections = the 14 required elements, in contract order (goal → open questions). Step schema fully populated. §13 open questions are consistent with section docs: both-vs-ids (api-and-security §1), lazy-index (api-and-security §6), generic `timeField` (§2), `timestampUs` naming (§7 + consumer-contract OQ-1 RESOLVED), clamp-vs-error (§2/§9), controller-test feasibility (mirrored in ip-08). Consumer OQ-2..5 remain open and explicitly non-blocking.

## Advisory findings (non-blocking)

1. **api-and-security.md §3 cursor text is self-contradictory in drafting** (lines 78-85): it muses about a `"|"` separator, then settles on `":"` inside Base64-url with first-`:` split. The operative decision is unambiguous, but a fresh implementer could hesitate. Recommend the planner tighten §3 to state only the decided encoding (`Base64-url("<lastTimeUs>:<lastId>")`, split on first `:`) — cosmetic fix, no design change.
2. **uapi-fe-01 `touches` over-lists two files**: `KlinesDataLoader.java` and `AggTradesDataLoader.java` do NOT extend `AbstractSeriesDataLoader` (verified — standalone fetch/parse helpers, `KlinesDataLoader.java:24`, `AggTradesDataLoader.java:24`) and have no `candidateDocumentIds` override, so the signature change cannot touch them. Only the six subclasses need mechanical updates (KlineVariant, DerivativesMetrics, FundingRate, BookDepth + the two event-keyed). Recommend trimming `touches` to avoid an implementer making gratuitous edits; harmless either way.
3. **STATUS.md miscounts provider steps** as "14 steps" — actual is 13 (9 ip + 3 sdk + verify); total tree is 22, not "~23". Cosmetic; fix on next STATUS.md update.

## Open questions / unverified assumptions

- Whether `mvn clean verify` in infra-plane requires a live MongoDB was not fully exercised (unit tests use proxy fakes per research §5; no evidence of integration-test infra). Risk is low; the verify step will surface it.
- Jackson-3 `ObjectNode.put(String, long)` overload availability was not compiled-verified; `put(String, Long)` certainly exists and the primitive autoboxes — compile step will confirm.
