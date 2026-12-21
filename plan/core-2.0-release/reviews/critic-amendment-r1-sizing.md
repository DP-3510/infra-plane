# Critic verdict — amendment 2026-12-18 — STEP SIZING & VERIFICATION REALISM

- Lens: step sizing + verification realism (fresh-context one-session implementability; objectively verifiable acceptance; realistic commands; missing verification; wave parallelism; 10-hour window risk).
- Reviewed: `PLAN.md` amendment block (lines 151–191), `sections/03-core-resync-features-license.md`, `sections/04-docs-parity.md`, `sections/05-expl-docker-ci.md`, `research/{core-delta-feature-matrix,repo-parity-map,license-migration-map}.md`, `STATUS.md` (as of 2026-12-16).
- Verdict: **CHANGES**

## Findings (severity-ordered)

### F1 — BLOCKING: `feat-02` (execution engine) is far too large for one session

- Location: `sections/03-core-resync-features-license.md` §feat-02.
- Evidence: scope = `LxWorkloadInt`/`LxTaskInt` + processor contracts for FIVE `Saved*` reload-all paths (`rl-*`), FIVE purge paths (`pg-*`), AND `Universal_RepositoryImpl` chunked batch ops — against ~20 execution interfaces in `core/interfaces/execution/` (verified: `LxWorkloadInt`, `LxTaskInt`, `LxTaskProcessorInt`, `LxCycleProcessorInt`, `LxDataSourceInt`, `LxBatchGeneratorInt`, `LxExecutionProfileInt`, `LxCancellationTokenInt`, `LxExecutionMetricsInt`, etc. under `/home/main/Projects/Repositories/own/sdks/core/core/src/main/java/io/github/dp3510/core/interfaces/execution/`). This is a design-invention step (choosing processor topology, failure policy, progress wiring, cancellation semantics) plus ~11 call-site migrations plus new concurrency tests. No fresh-context implementer finishes this reliably in one focused session.
- Required correction: split into at least three steps, e.g.
  - `feat-02a` — execution-engine spike: ONE workload end-to-end (e.g. `SavedServices.reloadAll`) with a chosen processor contract, failure-policy decision recorded, progress session wired, unit test. Acceptance: that one path runs through `getExecutionManager()` with metrics + cancellation honored.
  - `feat-02b` — remaining `Saved*` reload + purge workloads (mechanical once 02a fixes the pattern).
  - `feat-02c` — `Universal_RepositoryImpl` chunked batch ops (separate blast radius, separate review).
  Wave table N2 must be updated accordingly.

### F2 — BLOCKING: `docs-08` and `docs-09`/`docs-10` are content-heavy multi-page steps

- Location: `sections/04-docs-parity.md` §docs-08, §docs-09, §docs-10.
- Evidence (verified against tree): docs-08 = FIVE pages including `data-models.md` field tables for NINE model files (`find models -name '*.java'` → 9) plus security-model, secrets-management, saved-entities, module-security — each requiring per-claim source verification. docs-09 = REST reference for 43 `@*Mapping` endpoints across 6 controllers (`grep -c "@.*Mapping"` → 43) PLUS repository/service interface pages. docs-10 = guides + operations (all `$` commands incl. ~15 new core built-ins) + development + testing/guarantees-registry + docs/2.0.0 remainder reconciliation. Each is a multi-hour authoring effort; bundling guarantees context exhaustion and shallow verification.
- Required correction: split —
  - docs-08 → `docs-08a` (data-models.md), `docs-08b` (security-model.md + secrets-management.md), `docs-08c` (saved-entities.md + module-security.md).
  - docs-09 → `docs-09a` (REST endpoint reference) + `docs-09b` (api/components + api/interfaces pages).
  - docs-10 → `docs-10a` (guides + operations) + `docs-10b` (development + testing + 2.0.0 remainder).
  Update PLAN.md wave N4 braces accordingly.

### F3 — BLOCKING: `verify-02` step schema is stale — missing the new gates the amendment adds

- Location: `sections/02-docs-parity` is not amended; `sections/05-expl-docker-ci.md` §"Remaining old-step dispositions" adds "docs gate" informally, but the canonical `verify-02` schema in `sections/02-docs-expl-verify-publish.md` (lines ~491–501) still:
  - `depends_on: [doc-01, doc-02, doc-03, doc-04a, doc-04b, doc-05, expl-01, docker-01, verify-01, rb-11]` — lists SUPERSEDED step ids; must become `[rb-16, feat-01..05, lic-01, docs-06..11, tools-01, expl-02, docker-02, ci-01]`.
  - Executable spec lacks `bash tools/docs/check-docs.sh` and `docker compose -f docker/java-21/docker-compose.yml config` — both required by amendment acceptance text (tools-01, docker-02, ci-01). Without schema update the gate is prose-only and can be dropped by a fresh implementer.
- Required correction: rewrite verify-02 schema in place (or add `verify-03`) with exact commands: `git diff --check`, `mvn -B -ntp -f ./infra-plane/pom.xml clean verify`, `mvn -B -ntp -f ./infra-plane/pom.xml -Prelease -Dgpg.skip=true clean verify`, `bash tools/docs/check-docs.sh`, `docker compose -f docker/java-21/docker-compose.yml config` (docker v29.8.1 + compose v5.5.1 confirmed present on this host), boot smoke per existing spec, docs link/var cross-check.

### F4 — BLOCKING: `lic-01` acceptance "fat JAR contains new LICENSE" is not objectively verifiable and is probably false

- Location: `sections/03-core-resync-features-license.md` §lic-01 acceptance.
- Evidence: repo-root `LICENSE`/`NOTICE` are not Maven resources; nothing in `infra-plane/pom.xml` or core's pom bundles them into the artifact. Verified: `unzip -l` of the installed `core-2.0.0-beta-01-SNAPSHOT.jar` shows NO LICENSE/NOTICE entries — core itself does not satisfy this literally. For a Spring Boot repackaged fat jar it is even less likely.
- Required correction: replace with verifiable criteria — pom `<licenses>` block text (`mvn help:effective-pom` grep or pom inspection), `LICENSE`/`NOTICE` file contents identical to `core/LICENSE`/`core/NOTICE` shape, repo-wide GPL grep = 0 hits outside CHANGELOG/plan. If jar-bundling is genuinely wanted, that is a separate pom change — flag to user, don't smuggle into lic-01.

### F5 — Ordering defect: `docs-10` acceptance requires `check-links` before `tools-01` exists

- Location: `sections/04-docs-parity.md` §docs-10 acceptance ("all README links resolve; check-links clean") vs PLAN.md N4 ordering (`{docs-09, docs-10, docs-11} → tools-01`).
- Evidence: `tools/docs/check-links.py` does not exist in infra-plane until tools-01 lands (verified: no `tools/` dir). docs-10 cannot meet its own acceptance in-wave.
- Required correction: move `tools-01` earlier — immediately after `docs-06` (skeleton + standards exist; footers/link rules can be enforced while content pages are authored). This also lets docs-07..11 acceptance criteria reference the real gate. Keep the `npm ci --prefix tools/docs` cost in mind (mermaid-cli + puppeteer ≈ hundreds of MB download) — budget it once in tools-01, not per docs step.

### F6 — `rb-16` is borderline-sized; recommend explicit sub-split or tightened scope

- Location: `sections/03-core-resync-features-license.md` §rb-16.
- Evidence: ~34 flat-import sites / ~20 files is mechanical, BUT the step also bundles: `L2DataLoadController` contract re-verification (4 overrides), terminal-posture decision, `SecretManagerModule` semantic audit (empty-key rejection + defensive-copy get) across `MongoDBSetter` + vault loaders, and a green `mvn clean verify` gate. Doable in one session if imports dominate, but the semantic audit can surprise (e.g. `LxSecretStoreInt.get()` returning `ProcessingResult<char[]>` was already a real delta in rb-06). Also UNVERIFIED ASSUMPTION: the plan never states which core commit produced the `~/.m2` `2.0.0-beta-01-SNAPSHOT` jar now targeted at @646502d (jar timestamp Dec 18 00:46 — plausibly built during amendment research, but not recorded). If it predates 646502d, rb-16 fails for invisible reasons.
- Required correction: (a) record in rb-16 (or a precondition note) that `~/.m2` core snapshot must be rebuilt from `dev`@`646502d` (`git rev-parse dev` = `646502d812da…`, verified) via detached worktree + `mvn install`, with the built commit hash logged in STATUS; (b) optionally split rb-16 into `rb-16a` import sweep (grep-verifiable) and `rb-16b` semantic alignment (contract/terminal/secrets audit). Acceptable as-is only if the planner accepts the risk — I recommend the split since a red build blocks ALL downstream waves.

### F7 — `feat-05` jcstress acceptance needs concrete smoke properties

- Location: `sections/03-core-resync-features-license.md` §feat-05.
- Evidence: core's profile defaults are `jcstress.iters=5`, `jcstress.time=200`, forks=1 (`core/pom.xml:76-79`) — per-scenario minutes, plus annotation processing + test-compile of the whole suite. "At least the Saved-entities race scenario runs" is achievable but the acceptance should pin the cheap invocation core documents: `mvn -Pjcstress -Djcstress.iters=1 -Djcstress.time=50` (or `-Dtest=…StressTest`), otherwise a fresh implementer may burn the session on a full jcstress matrix.
- Required correction: specify exact command + expected artifact/log evidence in acceptance.

### F8 — Minor: several acceptance criteria are vague or self-referential

- `docs-06` "skeleton builds" — undefined; replace with "all created files pass `markdownlint-cli2` via tools-01 config" or defer to tools-01 gate.
- `docs-08`/`docs-09`/`docs-10`/`docs-11` "claims verified against source" — correct intent (docs-sync invariant) but unverifiable by command; acceptable ONLY because every docs step gets an independent review — make that explicit in each acceptance ("independent reviewer spot-checks N cited classes").
- `expl-02` "every example file parses as env/json" — good; add the concrete check (`for f in expl/environment/*.env.example` manual parse is fine — low risk).
- `docker-02` "every env var in examples exists in code/core docs" — needs a named method (grep builders + `docs/reference/configuration/` cross-check); currently hand-wavy.
- `ci-01` "ci.yml valid YAML" — fine; add `actionlint` if available or python yaml parse as the concrete check.

### F9 — Wave parallelism: safe opportunities + one hazard

- N2 is fully sequential but `feat-01` (touches `loaders/remote/**`, maybe `setters/MongoDBSetter`), `feat-03` (`modules/**`, `builders/env/modules/**`), `feat-04` (`main/**`, maybe `controllers/**`) have disjoint touches-domains and could parallelize AFTER rb-16 — EXCEPT all share the single working tree and the `mvn clean verify` green gate; parallel implementers editing concurrently will produce interleaved red builds. Recommend keeping sequential (correct call) OR parallelizing only if each agent works in a git worktree with a final merge step — plan does not provide for that; leave sequential, no change required.
- N4: after the tools-01 reorder (F5), `docs-09a`, `docs-10a`, `docs-10b`, `docs-11` touch disjoint `docs/` subtrees but ALL may need to update `docs/README.md` index (created in docs-06) → shared-file conflict. Either assign index updates to a final docs-index micro-step or accept sequential. Flag for planner.
- `lic-01` correctly noted as independent — it touches root files + pom + CHANGELOG; pom overlap with feat-05 (jcstress profile) means lic-01 should land AFTER feat-05 or accept a trivial pom merge. Wave table says "any time after rb-16" — tighten to "after rb-16 and feat-05" to avoid pom conflicts, or note the merge is trivial.

### F10 — 10-hour window risk summary

Remaining work after this amendment: rb-16 + 5 feat steps + lic-01 + ~10 docs/tools steps + expl-02 + docker-02 + ci-01 + verify-02 + pub-01 ≈ 20 steps. The dominant session-risk items are F1 (feat-02), F2 (docs-08/09/10), tools-01 `npm ci` (puppeteer Chromium download — first run only, node v24/npm 11 present, no blocker), boot smoke (mongod + docker both present on host — `MONGO_DB_USE=false` behavior still genuinely unknown per doc-01's finding that repositories need a live MongoClient; verify-02 must budget for a real `mongod` or accept documented failure). pub-01 commits ~20+ logical groups — plan the commit split now (section 05 gives a preview; keep it).

## What is sound (why not worse)

- rb-16's grep acceptance (`core\.interfaces\.[A-Z]` → 0 flat imports) is exactly the right mechanical check for the interfaces split.
- feat-01's "0 direct `HttpClient.send`/`HttpRequest.newBuilder`" is grep-verifiable; verified only ONE file matches today (`loaders/remote/AdditionalSecrets_Loader.java`) — scope is real.
- lic-01's repo-wide GPL grep and file-level change list (verified line-by-line against `license-migration-map.md`) are precise.
- docker-02/`docker compose config`, `mvn clean verify`, `-Prelease` verify are real commands matching `.github/workflows/ci.yml`.
- Docs-sync invariant is correctly stated; enforcement relies on per-step review + freshness gate — acceptable if F3/F5 fixed.

## Open questions / unverified assumptions

- Provenance of the current `~/.m2` core 2.0.0-beta-01-SNAPSHOT jar vs @646502d (F6a).
- Whether `docs/2.0.0/` half-written files from crashed doc-04a/04b/05 implementers exist on disk and their disposition (section 05 delegates to implementer — acceptable, but STATUS.md step table still lists them IMPLEMENTING; orchestrator must reconcile).
- `MONGO_DB_USE=false` boot behavior remains empirically unknown — verify-02 owns it; no plan change needed.

## Required before approval

1. Split feat-02 (F1) and docs-08/09/10 (F2); update wave tables.
2. Rewrite verify-02 schema with amendment gates + corrected depends_on (F3).
3. Fix lic-01 jar-content acceptance (F4).
4. Reorder tools-01 before docs content steps (F5).
5. Record core-jar provenance + optional rb-16 split (F6); pin jcstress smoke command (F7); tighten vague acceptances (F8).

Another critique round required after planner revision (round 2).
