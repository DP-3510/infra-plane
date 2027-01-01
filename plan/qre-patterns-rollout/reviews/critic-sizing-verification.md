# Critique — qre-patterns-rollout (infra-plane)

- Lens: step sizing + contract implementability + verification realism + dependency correctness (incl. external core-alignment gates)
- Date: 2026-12-13
- Plan reviewed: `plan/qre-patterns-rollout/PLAN.md` STATUS IN_REVIEW + `sections/01–06`, `research/*`
- Verdict: **CHANGES**

## Findings

### BLOCKER

**F1 — q01 as specified breaks compilation: the dead starter is the sole provider of `com.mongodb.*`.**

- Location: `sections/06-residual-build-docs.md` §1; `PLAN.md` §2 ("dead-dep removal"), §5, step `q01`.
- Evidence: `infra-plane/pom.xml:55-58` declares `spring-boot-starter-data-mongodb`. `mvn dependency:list` shows `org.mongodb:mongodb-driver-sync:5.13.0` and `mongodb-driver-core:5.13.0` arrive **only** through that starter (plus unused `spring-data-mongodb:5.2.0`). `io.github.dp-3510:core:1.5.1-beta-01-SNAPSHOT` pom (`sdks/core/core/pom.xml:72-86`) declares only `spring-boot-starter-webmvc`, `jackson-databind`, `junit-jupiter` — zero Mongo artifacts. All repository code imports `com.mongodb.client.*`/`com.mongodb.*` (`MongoDBSetter.java`, all 5 `*_RepositoryImpl`). Section 06 §1's claim that "`mongodb-driver-sync` already arrives transitively via core" is **false**.
- Correction: rewrite q01/section 06 §1 as a **dependency swap, not a deletion**: replace the `spring-boot-starter-data-mongodb` block with an explicit `org.mongodb:mongodb-driver-sync` dependency (version managed by the `spring-boot-dependencies` BOM via the 4.2.0 parent — no `<version>` needed). Update acceptance: add `mvn -B -ntp -f infra-plane/pom.xml dependency:tree -Dincludes=org.springframework.data` → 0 hits AND `clean verify` green (compile proves the driver is present). core-alignment's "mongodb-driver-sync chosen" decision (its PLAN.md:14) actually *requires* this explicit dep — the residual gap is bigger than the plan records.

### HIGH

**F2 — `resolve()` on hot paths will flood logs; plan does not specify caching.**

- Location: `sections/03` §3/§5, `sections/04` §2.1, steps `q04`/`q05`.
- Evidence: `ModuleManager.getAdditionalModules(key)` logs `ProcessingResult.success(INFO, "The ADDITIONAL_MODULES [get] function was invoked.")` **on every call** (`sdks/core/.../ModuleManager.java:266-278`, two INFO lines per call). QRE's `SimulationPerformanceConfigurations.resolve()` (`quant-research-engine/.../SimulationPerformanceConfigurations.java:102-124`) is designed for lazy per-use resolution, but QRE call sites are per-run setup — not per-request. In infra-plane, `SavedServices.tryToClear()` runs inside `contains`/`get`/`add`/`update` (`SavedServices.java:37,48,68,79`) — i.e., per REST request — and `Universal_RepositoryImpl` would call `resolve()` per many-op REST call. As specified, every cache access emits ≥2 INFO log lines: a real log-volume regression on the hottest path in the service.
- Correction: specify in sections 03/04 (and q05 acceptance) that consumers resolve **once and cache**: e.g., a `private static volatile InfraPlanePerformanceConfigurations` lazy holder per `Saved*` class (or one shared holder), resolved on first use with the same WARNING+defaults fallback. `Universal_RepositoryImpl` may resolve per call only if the per-call cost is accepted — better: resolve once per method invocation is still spammy; prefer the same cached-holder idiom or resolve at construction. QRE parity is about the *config module shape*, not about replicating uncached `resolve()` on per-request paths.

### MEDIUM

**F3 — q04 write-op contract contradicts itself and changes `placeMany` semantics.**

- Location: `sections/02` §2/§3.2; step `q04`.
- Evidence: current `placeMany` builds `List<WriteModel>` of `InsertOneModel` and calls `bulkWrite(operations, new BulkWriteOptions().ordered(false))` (`Universal_RepositoryImpl.java:199-205`); `replaceManyById` identical pattern with `ReplaceOneModel` (`:253-262`). Section 02 §3.2 step 4 prescribes "sequential `insertMany(ordered=true)` per chunk — preserves global insert order and existing error semantics" — this is **not** the existing logic (unordered bulkWrite continues past per-document errors; ordered insertMany aborts the chunk on first error and has different duplicate-key surface) and contradicts §3.2's own instruction to "run the existing per-op logic per chunk". Also "aggregate the existing summary string payload … counts summed" applies only to `removeManyById` (`:308` embeds `getDeletedCount()`); `placeMany`/`replaceManyById` return static success messages with no count.
- Correction: rewrite §3.2 merge rules per op: reads → `addAll` per chunk; `checkExistanceManyById` → prefilled-false map + set-true per chunk; `placeMany`/`replaceManyById` → per-chunk `bulkWrite` preserving `BulkWriteOptions().ordered(false)` and the existing `WriteModel` construction; `removeManyById` → per-chunk `deleteMany`, sum `getDeletedCount()` into the same message shape. State explicitly that unordered-per-chunk bulkWrite preserves current semantics (whole-op still fails on chunk exception via `ProcessingResult.error` propagation).

### LOW

**F4 — `.gitignore` does not yet ignore `plan/`; publication claim is implicitly gated.**

- Location: `PLAN.md` §12 ("`plan/` is gitignored — never committed"); `STATUS.md` publication record.
- Evidence: `.gitignore` has no `plan/`/`*.env` entries today (`git status` shows `?? plan/`). The ignore lands only via core-alignment `s01-root-files` (its PLAN.md §12 commit 1). Since OQ-6 defaults to publishing after core-alignment, this is probably safe — but the plan states it as an unconditional fact.
- Correction: amend §12 to "`plan/` is gitignored **once core-alignment s01-root-files lands**; verify `git check-ignore plan/` before the first commit of this initiative."

**F5 — q07 `touches` pom ambiguity is acceptable but should be tightened.**

- `q07` lists `infra-plane/pom.xml (test deps — only if s06-02 infra absent; prefer reusing it)`. Since q07 is hard-gated on `core-alignment:s06-02` (which owns JUnit5 + Boot4 test starters + `TestSupport`/`InMemoryRepositories`), the pom touch should be removed entirely — if s06-02 lands, no pom edit is needed or permitted (avoids a second initiative editing the same file core-alignment owns). If the gate is waived (OQ-7), q07 must then own the full test-infra setup, which is a bigger step — say so explicitly.

## What checks out (why the rest of the lens passes)

- **Step sizing**: q01 trivial; q02 one file; q03 is one module boundary with a fully specified trio (verified against QRE `SimulationPerformanceConfigurations` + builder — `tryToBuild`/`processingWithResult`/`parseInt(key, default)` shapes all exist in core `Environment.java:74-104`); q04 is correctly scoped to `Universal_RepositoryImpl` only — the feared "Universal + 4 domain repos" does not exist because domain repos expose only single-id ops + unbounded `fetchAll` (explicit non-goal, §02 §5); q05 is four identical-shape sibling classes (one concern); q06 is ~41 verified uniform call sites (counted: 11+9+8+7+6 across the 5 controllers; `Base_Controller` confirmed `@RestController`, not a base class — helper approach is the only non-invasive option, §05 §2.1 correct); q07/q08 are gated and small. **No split required**, though q06's plan already permits per-controller split if review demands.
- **depends_on correctness**: `q04→core-alignment:s03-03` verified — s03-03's acceptance audits `replaceById` across `repositories/implementations/*` incl. `Universal_RepositoryImpl` (`sections/03-startup-and-layers.md:621-633`); same-file textual conflict is real. `q07→s06-02` correct and notably does **not** over-depend on `s06-02a` (pure-helper tests don't need the service-interface seam — good precision). `q08→s05-02b` correct (same `docs/1.5.1/arguments/` directory/format owner). Internal chain `q03→{q04,q05}→q07`, `q03→q08` is minimal and correct. Wave parallelism: q01/q02/q03/q06 `touches` are disjoint (pom, STYLE_GUIDE, configs+wiring, controllers+helper); no overlaps.
- **Contract spot-checks**: `FACTORY` is a constructor-injected `MongoDBSetter.MongoCollectionFactory` instance (`Universal_RepositoryImpl.java:30-37`) — "resolve collection once via FACTORY.getCollection" is accurate. `Universal_RepositoryInt` signatures confirmed (`:14-27`) — wire-compat mechanism sound. `ModuleManager.addAdditionalModule(key, obj)` returns boolean, non-deprecated (`ModuleManager.java:284`); `addAdditionalModules` is `@Deprecated` — plan uses the right one. `Environment.parseLong/parseInt(key, default)` two-arg forms exist; invalid values → error result → builder fail → defaults+WARNING path is coherent. `Parse.toSha256(String)` returns `ProcessingResult<String>` and NPEs on null input (catch covers only `NoSuchAlgorithmException`, `Parse.java:187-206`) — the helper's null check is a genuine fix on a currently-crashing path, correctly flagged as behavioral tightening. Mongo driver fully supports the planned ops (`bulkWrite`, `deleteMany`, `find(in(...))` all already in use; `BatchingSupport` is pure Java — no driver-API gap).
- **Verification realism**: `mvn -B -ntp -f infra-plane/pom.xml clean verify` matches CI exactly (`.github/workflows/ci.yml:50`). Core snapshot prerequisite is real (local-only artifact) and verified present in `~/.m2`. JUnit-over-dev_tests is coherent: `STYLE_GUIDE.md:9,206-212` prescribes JUnit5 and q07 is gated on core-alignment s06-02 which owns that infra; the non-adoption is recorded in §01 §4. Zero existing `src/test` confirmed.
- **Publication plan**: 8 logical commits mapped 1:1 to steps, concern-ordered, `impr` branch collision with core-alignment explicitly recorded as OQ-6 with a sane default (publish after core-alignment). Push-only-on-request honored.

## Open questions / unverified assumptions

- Whether unordered `bulkWrite` per chunk preserves acceptable semantics under partial write failures is assumed, not proven — acceptable since whole-op failure behavior is unchanged at the `ProcessingResult` level, but a reviewer may want an explicit note (folded into F3 correction).
- OQ-7 desync means the three external gates may be waivable; if waived, q07 inherits test-infra creation (see F5) and q04/q08 lose their format/ordering anchors — the plan handles this via the waiver clause but implementers should re-check section assumptions at execution time.
