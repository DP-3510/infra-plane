# Section 01 — Overlap resolution vs `plan/core-alignment/` + recorded non-adoptions

## 1. Situation

`plan/core-alignment/` is IN_REVIEW with an approved plan (r3 critique done) but its
STATUS.md lists every step PENDING while the working tree on `dev` is already post-migration
(`io.github.dp-3510:infra-plane:1.5.1-beta-01-SNAPSHOT`, Boot 4.2.0, `io.github.dp3510.*`,
`CoreBootstrap`, typed `ModuleManager.addModule`, `TerminalProgressRunner`,
`Output.printSection` — see `research/infra-plane-current-state.md` §2 and migration
commits `dd9109f`, `bd91f23`, `35df687`, `437a6d9` on `dev`). The desync means each core-alignment scope item must be classified by
evidence on disk, not by STATUS.

This initiative (`qre-patterns-rollout`) owns only the **residual delta**: QRE patterns that
core-alignment does not claim, plus small residual gaps where core-alignment's executed work
left defects behind. It does NOT re-plan core-alignment scope.

## 2. Overlap-resolution matrix

| core-alignment scope item | core-alignment step | Verdict | Evidence / rationale |
|---|---|---|---|
| `*-stats` commands, `OutputStatus`/`buildRows` shape | s04-02 | **DEFER entirely** | No `OutputStatus` tokens in tree (`research/…current-state.md` §2.1). core-alignment PLAN.md:103 owns 6 stats commands. qre-patterns adds zero command-layer work. |
| Terminal progress wiring (`TerminalProgressRunner`/`CommandAdapter`) | s04-03 | **DEFER + record conscious choice** | `L2AppStarterImpl.java:37-45` already uses core `TerminalProgressRunner` — the other sanctioned semantic vs QRE's `TerminalProgressSupport`. We keep Runner and record the choice (§4). |
| Test infra: JUnit5, `TestSupport`, `InMemoryRepositories`, `*_RepositoryInt` seam | s06-02, s06-02a | **DEFER full scope; minimal slice ABSORBED** | Zero `src/test` (verified). **OQ-7 ruling (2026-12-13): gate WAIVED** — s06-02 treated as done for sequencing purposes, but the tree lacks the infra, so this initiative explicitly owns a MINIMAL slice: q07 adds JUnit5 deps + `src/test` skeleton + smoke test (deliberately NOT TestSupport/InMemoryRepositories/Boot slice — those remain unclaimed core-alignment scope). Services still inject impls (`Services_Service.java:19`) → s06-02a seam stays deferred. |
| `INFRA_PLANE_TERMINAL_DAEMON` env + daemon terminal | s03-01 | **DEFER** | `Main.java:43` calls `ModuleManager.initTerminal()` with no env parse; `INFRA_PLANE_TERMINAL_DAEMON` absent from tree. Owned by core-alignment PLAN.md:22,103. |
| docs/, expl/, docker/ content | s05-01..s05-05 | **DEFER except absorbed residuals** | `expl/environment/` exists but is empty; `docs/` holds only `docs/README.md` — the arguments/ tree does NOT exist yet. **OQ-7 ruling: s05-02b gate WAIVED** — q10 creates only the minimal `docs/1.5.1/arguments/infra-plane/` subtree + README index it needs, explicitly NOT replicating s05-01..s05-03's broader docs tree (still unclaimed core-alignment scope). Other touchpoint: `expl/environment/infra-plane-performance.env.example` (new file, non-overlapping). |
| `replaceById` `LogStatus.INFO`-on-success sweep | s03-03 | **DEFER; gate WAIVED (OQ-7), same-file ordering kept** | Bug still present: `Tokens_RepositoryImpl.java:222`. s03-03 remains the owner if it ever executes; q09's fetchAll removal also edits `Universal_RepositoryImpl.java`, so q09 serializes after q04 (internal `depends_on`) — textual conflict risk recorded, trivially resolvable. |
| Services ctor params → `*_RepositoryInt` interfaces | s06-02a | **DEFER** | Verified still impl-injected (`Services_Service.java:19` `private final Services_RepositoryImpl`; ctor :25-29). Our bounded-ops work does not depend on the seam (chunking lives inside repository impls behind unchanged interfaces). |
| `spring-boot-starter-data-mongodb` → `mongodb-driver-sync` | s02-pom (decision RESOLVED, not executed) | **ABSORB — residual gap** | core-alignment resolved `mongodb-driver-sync`-only (PLAN.md:14, sections/02:120,330) but `infra-plane/pom.xml:55-58` still declares the starter — and it is the SOLE provider of the driver (core has zero Mongo deps), so q01 SWAPS rather than deletes (sections/06 §1, critic F1). |
| `STYLE_GUIDE.md` repo-local correction | s01-root-files (executed, left stale) | **ABSORB — residual gap** | `STYLE_GUIDE.md` still says "core is the project being built" (:135-139 area) and verify command `mvn -B -ntp -f core/pom.xml clean verify` (:218). Step `q02` fixes. |
| Bounded remote ops (5 caller-sized many-ops) | — (not claimed) | **OWNED HERE** | `Universal_RepositoryImpl.java` method decls `:63,124,188,243,295` — caller-sized `List` bodies, single unbounded `$in`/`bulkWrite`/`deleteMany`. Step `q04`. |
| `fetchAll` endpoints ×5 (Universal + domain) | — (not claimed) | **OWNED HERE — REMOVED (user ruling, former OQ-1)** | "fetch all is unsecure" → all five `/fetch-all` routes + vertical surface deleted (q09, `sections/07`). Verified zero internal consumers (`QuickEntitiesAccess`/`Saved*`/`SecurityController` all per-id) and zero SDK client methods (only dead constants). |
| `INFRA_PLANE_*` performance-config module | — (not claimed) | **OWNED HERE** | No perf knobs exist; `SavedServices.java:24` hardcodes `60_000 * 10`. Step `q03`. |
| `Saved*` bounded cache | — (not claimed) | **OWNED HERE** | `Saved*` are unbounded `HashMap`s, idle-eviction only. Step `q05`. |
| Unchecked `Parse.toSha256(...).getData()` | — (not claimed; grep of core-alignment sections = 0 hits) | **OWNED HERE** | 41 call sites across all 5 controllers (e.g., `Universal_Controller.java:41,51,63,…`, `Services_Controller.java:49`). Step `q06`. |
| `pom.xml` file overlap: q01 dep swap + q07 test deps vs core-alignment `s02-pom`/`s06-02` | s02-pom, s06-02 | **RECORDED — resolvable under OQ-7 ruling** | Both sides touch `infra-plane/pom.xml`. s02-pom/s06-02 are satisfied on disk (pom migrated; `spring-boot-starter-data-mongodb` still present = the residual q01 completes). If either ever re-executes, textual conflict is possible but trivially resolvable; no `depends_on` gate added because the pom's current state is the post-s02-pom reality. |
| `Saved*.java` file overlap: q05 cache bounds vs core-alignment `s04-02` command layer | s04-02 | **RECORDED — low risk, no gate** | `sections/04-output-tools-and-commands.md:316` lists the four `Saved*` files in s04-02 touches ("imports only; optionally expose count/activity helpers"). Helpers (`keySet()`, `lastActivityList()`) already exist on disk (`SavedServices.java:52,56`), so real conflict risk is low; q05's edits are confined to `tryToClear`/accessor internals + one holder field. If s04-02 re-executes concurrently, merge is trivial. |

## 3. Sequencing rules

- **All external `core-alignment:` gates are WAIVED (user ruling OQ-7, 2026-12-13):**
  `s03-03`, `s06-02`, `s05-02b` are treated as effectively done for sequencing. No step
  carries an external `depends_on`.
- Where a waived core-alignment step's *file* overlaps ours, ordering is preserved via
  **internal** `depends_on` instead (q09 after q04+q06 for `Universal_RepositoryImpl.java`
  and the five controllers; q07 after q01 for `pom.xml`).
- The slices core-alignment would have owned but this initiative needs are **explicitly
  absorbed, not silently**: minimal JUnit infra (q07 — deliberately NOT the full s06-02
  TestSupport/InMemoryRepositories scope) and minimal `arguments/` docs subtree (q10 —
  deliberately NOT the full s05 docs tree).

## 4. Recorded non-adoptions (conscious choices, per mandate)

| QRE pattern | Verdict | Reason |
|---|---|---|
| `AsyncSimulationArtifactWriter` (bounded queue + daemon writer) | NOT-APPLICABLE | Zero async persistence; Tomcat synchronous request model (`research/…current-state.md` §2.6). |
| RAM/streaming write-through-then-evict + `SimulationHistoryInt` | NOT-APPLICABLE (idea partially adopted) | Only the bounded-cache + eviction *idea* maps, and only onto `Saved*` static caches (step `q05`); the engine machinery does not. |
| `CommandOutputFormatter`/`StrictTableRenderer`/`*InspectionFormatter` | NOT-APPLICABLE | Domain output fits core `OutputStatus` vocabulary; REST `ProcessingResult` envelope is primary surface; no signed-money/table needs. |
| `TerminalProgressSupport` (QRE wrapper) | NOT-ADOPTED — keep `TerminalProgressRunner` | infra-plane already uses core `TerminalProgressRunner` (`L2AppStarterImpl.java:43`), the other sanctioned semantic. Adopting the wrapper would create two progress idioms. Recorded consciously per catalog §4 guidance. |
| `ChunkedFetchInt`/`ChunkedFetchSupport` client class | NOT-ADOPTED as a class | infra-plane is the server, not an SDK client. Only the *pattern* (bounded chunked remote ops) is adapted server-side inside repository impls (step `q04`). |
| `Output.print`/`format` generic tree dump | NOT-ADOPTED | QRE itself does not use it; `printSection`/`formatSection` already adopted. |
| `LxInterruptibleCommandInt` / `LxNonInteractiveCommandInt` sweep | DEFERRED to core-alignment | Command-layer concern owned by s04-02. |
| dev-tests-over-JUnit | NOT-ADOPTED | STYLE_GUIDE §9 prescribes JUnit; infra-plane is a Spring service, not a terminal dev-test app. Tests are minimal JUnit5 under `src/test` via this initiative's own q07 infra bootstrap (s06-02 gate waived). |
| Negative caching in `QuickEntitiesAccess`/`Saved*` | NOT-ADOPTED — **decided** (former OQ-5 resolved by plan) | Caching "entity absent" for security/ownership checks can lock out newly created entities until TTL expiry — a security-semantics risk. Out of scope for this initiative; a future short-TTL variant would need its own sign-off. |
| REST-visible fetch caps / pagination on `fetchAll` | **SUPERSEDED — endpoints REMOVED (user ruling, former OQ-1)** | "fetch all is unsecure" → all five `/fetch-all` routes deleted entirely (q09, `sections/07`). No bounding design needed. |
| Chunked-op result ordering | **DECIDED — document, don't ask** (former OQ-2 resolved by plan) | `$in` returns driver order, not id-order, both before and after chunking; there is no ordering contract to preserve. Chunked merge preserves per-chunk driver order — the same semantics class SDK `ChunkedFetchSupport` already produces client-side. No code change; documented in `02` §3.2. |
| Chunk-boundary partial-failure surface | **APPROVED by user (OQ-8)** | With N chunks, a failure in chunk k skips chunks k+1..N; a single unordered `bulkWrite`/`deleteMany` today attempts the whole set server-side. `ProcessingResult` outcome identical (error); partial-write surface differs only on mid-list failure. Approved as RAM-reduction hardening; return-correctness acceptance added to q04/`sections/02`. |
