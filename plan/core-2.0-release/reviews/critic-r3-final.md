# Critic verdict — core-2.0-release (round 3, focused re-verification)

- Lens: confirm every r2 blocking/moderate finding is resolved in the artifacts; scan for remaining contradictions a fresh-context implementer would hit; depends_on graph sanity; spot-check core API claims.
- Reviewed: `PLAN.md`, `sections/01-repo-build-code.md`, `sections/02-docs-expl-verify-publish.md` (post-r2 revision), prior verdicts `reviews/critic-r2-*.md`.
- Spot-verified against: `infra-plane/.../controllers/Base_Controller.java`, `additional_modules/configs/EndPointConfigurations.java`, `sdks/core/.../core/CoreVersion.java`, `sdks/core/.../core/ModuleManager.java`.

## Verdict: CHANGES

All r2 blocking items are resolved **except one half-propagated fix**: the `MongoDBModule` rename-only decision reached PLAN.md §10 and the rb-09a/rb-09b step schemas but NOT the §D design table it cites as input — that table still prescribes the opposite (POJO + builder, "verify which during implementation"). Two smaller defects: the new executable boot-smoke spec curls the wrong path (missing `/infra-plane` prefix → guaranteed 404), and the §F footer still declares "Step count: 15". Fixes are small and localized; no re-review of resolved areas needed.

---

## Blocking findings

### B1. §D rb-09 design table still prescribes POJO+builder for `MongoDBModule` — contradicts the decided rename-only

- **Location:** `sections/01-repo-build-code.md` §D rb-09 table, line 270 (`configs/MongoDBConfgurations.java` → `modules/MongoDBModule.java` row) and line 273 (`"Add MongoDBModuleBuilder if MongoDBModule becomes env-built"`).
- **Evidence:** Line 270 still reads: "`public final` UPPER_SNAKE POJO with no-arg defaults + `ARE_SET` flag **IF it is env-built**; if it stays static-constants, keep constants-only shape … (**verify which during implementation** — it is populated by `MongoDBConfigurations_EnvLoader`, so **POJO + builder**)." This is verbatim the pre-decision text r2-ecosystem finding 2 flagged. It directly contradicts:
  - PLAN.md §10 line 103: "Default = RENAME-ONLY to `MongoDBModule`, preserving the static-holder shape — converting to an immutable builder POJO is deferred."
  - rb-09a acceptance, section-01 line 492: "`MongoDBModule` keeps its existing static mutable holder shape (rename-only — ~51 static reads, **NO builder conversion**; deferred per PLAN decision)."
  - rb-09a inputs line 488 cite "§D rb-09" as the spec — an implementer reading the cited input gets the opposite answer from the acceptance criterion.
- **Impact:** The exact ~10x scope-ambiguity defect r1/r2 blocked on survives in the design table. Two readings of the same step produce different code.
- **Correction:** Edit the §D table row to state the decided shape: "`MongoDBModule` = rename-only of the existing static mutable holder (decision recorded in PLAN.md §10; POJO/builder conversion deferred — deviation)." Strike the "Add `MongoDBModuleBuilder` if …" clause in the builder row (line 273) or mark it "not applicable — MongoDBModule is not env-built".

## Moderate findings

### M1. verify-02 boot-smoke curls the wrong URL — guaranteed false failure

- **Location:** `sections/02-docs-expl-verify-publish.md` verify-02 spec, line 499: `curl -s -o /dev/null -w '%{http_code}' http://localhost:18080/status`.
- **Evidence:** Verified `Base_Controller.java:14,20` — `@RequestMapping(EndPointConfigurations.ROOT_END_POINT)` where `EndPointConfigurations.java:9` sets `ROOT_END_POINT = "/infra-plane"`, and `@GetMapping("/status")`. The real endpoint is `/infra-plane/status`. Section-02's own §D.3 (line 311) and §A.5 (line 155) state `/infra-plane/status` correctly — the new spec contradicts them. Pass criteria ("documented 2xx/401") would record a 404 smoke failure and could trigger a bogus OQ-2 "does not boot" conclusion.
- **Correction:** Change the curl to `http://localhost:18080/infra-plane/status` (or note the prefix explicitly).

### M2. §F footer still declares the pre-split step count and wave shape

- **Location:** `sections/01-repo-build-code.md` lines 597-599: "**Step count: 15** (rb-01…rb-15). Waves: … W3 = rb-08→09→10 sequential; W4 = rb-11/12/13 …".
- **Evidence:** PLAN.md §10 line 97 correctly states 23 canonical steps and W3 = `rb-08 → rb-09a → rb-09b → rb-10`. The banner at lines 338-341 marks rb-12…rb-15 superseded but does not cover this footer, which still presents rb-09 as unsplit and counts the superseded ids. A fresh-context agent skimming §F gets contradictory bookkeeping.
- **Correction:** Update the footer to "canonical steps rb-01…rb-11 with rb-09 split into rb-09a/rb-09b (12 rb steps); rb-12…rb-15 superseded — see PLAN.md §10" or delete the stale summary.

## Minor findings (fix in same pass)

1. **verify-01 `outputs` still claims existing-test edits** — section-02 line 485: `"[~4 new test classes + updated imports in 5 existing]"` contradicts its own goal (line 481: "Existing-test import fixes belong to rb-07"). Drop the "+ updated imports in 5 existing" clause.
2. **`doc-01 depends_on: [rb-07]` vs PLAN W4 note "all docs depend on rb-10"** — PLAN.md line 94 says all docs depend on rb-10 for final class names; doc-01's schema uses rb-07. doc-01's pages arguably don't need post-rename names, but either bump doc-01 to `[rb-10]` or scope the wave-table note to doc-02…doc-05. Pick one and make artifacts agree.
3. **`core-2.0-migration` placeholder prose is stale** — section-02 lines 357-358 and the comment at line 409, plus PLAN.md line 87, still describe a placeholder no `depends_on` uses (all steps now reference concrete ids). Harmless but confusing; delete or annotate "resolved — no longer used".
4. **Q3 still open in section-01, decided in PLAN** — section-01 lines 263 and 617-620 leave `AdditionalDataLoadController_Impl` → `loaders/L2DataLoadController` as "confirm naming preference at review", while PLAN.md OQ line 147 records it as decided and rb-09b touches already use the new name. Mark Q3 resolved.
5. **Superseded-id references in live prose** — section-01 lines 84-85, 331-332 and section-02 line 438-adjacent Q6 still cite rb-12/rb-13/rb-14 as if live (banner-covered, low risk). Optional cleanup.
6. **doc-02/doc-03 `inputs` cite pre-rename loader filenames** (`MongoDBConfigurations_EnvLoader.java`) — goals already say "post-rename names from rb-09a", so an implementer can resolve it, but noting the rename in inputs would remove ambiguity (rb-09a's `*Configurations*` find-empty acceptance implies the loaders are renamed too — worth one clarifying word, e.g. expected `MongoDBModule_EnvLoader`).

## Resolved r2 findings — verified OK

- **§E publication rewrite (r2-sizing B1, r2-ecosystem #4):** section-02 §E lines 337-343 now explicitly marks the old prefixed 5-commit draft SUPERSEDED and defers to PLAN.md §12 verbatim; pub-01 inputs (line 517) say "superseded — PLAN.md §12 is authoritative". Resolved.
- **rb-09a/rb-09b schemas (r2-sizing B2a, r2-ecosystem #3):** full step schemas exist at section-01 lines 481-510 with correct depends_on chain (rb-09a→rb-08, rb-09b→rb-09a) and `clean verify` acceptance. Resolved (modulo B1 above).
- **rb-10 depends_on (r2-sizing B2b):** line 517 now `[rb-08, rb-09b]` — no dangling `rb-09` edge. Resolved.
- **`$ rb-modules` claims (r2-sizing B2c, r2-ecosystem #1):** PLAN.md §9 line 82 now states builders registered but NOT covered; section-01 §E rows (lines 278-280, 324-325, 330-332) and rb-09b acceptance (line 508) all carry the fixed-key-list limitation. Resolved.
- **`MongoDBModule` decision propagation to step layer:** rb-09a acceptance line 492 + PLAN §10 line 103 agree on rename-only. Resolved at step level — see B1 for the surviving §D-table contradiction.
- **Step count (r2-sizing M1):** PLAN.md line 97 now correctly says 23 with correct arithmetic. Resolved at PLAN level — see M2 for the stale §F footer.
- **Boot-smoke spec (r2-sizing M2):** verify-02 lines 496-500 now give env file, command alternatives, timeout, pass criteria, and STATUS.md recording. Resolved modulo M1's wrong path.
- **InfraPlaneVersion fallback (r2-ecosystem #5):** section-01 lines 163-166 now specify silent `"unknown"` mirroring `CoreVersion`. Verified `sdks/core/core/CoreVersion.java:8-30` returns `"unknown"` with no logging — spec is accurate. Resolved.
- **verify-01 scope (minor 1):** goal line 481 restricts to new test classes. Resolved modulo minor-1 outputs line.
- **doc-05 unconditional acceptance (minor 2):** line 444 now says "(rename landed in rb-09a — unconditional)". Resolved.
- **rb-06 path prefixes (minor 4):** line 439 touches now list `additional_modules/loaders/...` / `additional_modules/setters/...` with "(paths pre-move; see rb-08)". Resolved.
- **`TerminalProgressRunnerModule`/`LogOutputModule` phrasing (r2-ecosystem #7):** line 199 notes instance-method 3-arg overload; line 202 notes `LogOutputModule.getInstance()`. Resolved.
- **§E perf row distinction (r2-ecosystem #7):** line 320 separates `getPerfModule()`/`LxPerfModuleInt` from `PerformanceTuningModule`/`PERF_*`. Verified `ModuleManager.java:521` `getPerfModule()` exists. Resolved.
- **75-file count (minor 5):** PLAN §3 "75 Java files" vs section-01 "70 main + 5 test" are consistent totals. Resolved.
- **depends_on graph sanity:** all referenced ids exist (rb-01…rb-11, rb-09a, rb-09b, doc-01/02/03/04a/04b/05, expl-01, docker-01, verify-01/02, pub-01); no cycles; verify-02 transitively reaches rb-08/09/10 via doc-02…05 and rb-11 directly; pub-01 → verify-02. Clean.

## Open questions / unverified assumptions

- Whether `MongoDBConfigurations_EnvLoader`/`MongoDBSecrets_EnvLoader`/`AdditionalVautlSecrets_EnvLoader` themselves get renamed by rb-09a (their names contain `Configurations`) — the `find -name "*Configurations*.java"` empty acceptance implies yes, but no target name is specified. One-line clarification in rb-09a would close it (folded into minor 6).
- Boot smoke remains empirically pending (OQ-2) — correctly deferred; the spec is now executable once M1's path is fixed.
- I did not execute the build; all verification is static.

## Required before approval

1. Fix §D rb-09 table row + builder-row clause for the rename-only `MongoDBModule` decision (B1).
2. Correct verify-02 curl to `/infra-plane/status` (M1).
3. Update or delete the stale "Step count: 15" §F footer (M2).
4. Fold in minors 1-4 in the same pass (cheap).
