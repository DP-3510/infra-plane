# Critic verdict — core-2.0-release (round 2, final verification)

- Lens: verification that every r1 sizing/contract/verification/publication finding is resolved; check for new defects introduced by the r1 fixes.
- Reviewed: `PLAN.md` (incl. §10 "r1-critic resolutions"), `sections/01-repo-build-code.md`, `sections/02-docs-expl-verify-publish.md` (all dated 2026-12-15, post-fix).
- Prior verdicts: `reviews/critic-r1-sizing-contracts.md`, `reviews/critic-r1-verification-publication.md`.
- Spot-verified against: `infra-plane/.github/workflows/ci.yml`, `infra-plane/pom.xml`, infra-plane source tree (`dev` branch).

## Verdict: CHANGES

The r1 fixes landed in PLAN.md §10 and mostly in section-02, but three r1 items are only half-fixed and the edits introduced one new factual error (step count) plus left contradictory publication content in section-02 §E. Two findings are blocking.

---

## Blocking findings

### B1. Section-02 §E publication plan was NOT updated — still contains the r1-flagged broken commit order and conventional-commit prefixes

- **Location:** `sections/02-docs-expl-verify-publish.md` §E lines 337-345; consumed by step `pub-01` (`depends_on: [verify-02]`, inputs: "§E publication plan", line 514) and echoed in its goal line 511 ("ordered split from §E").
- **Evidence:** §E still specifies the OLD 5-commit order — commit 1 = "core 2.0.0 API migration" (which per r1-verification-publication finding 2 cannot compile because `InfraPlaneVersion`/`infra-plane-version.properties`/pom machinery land in rb-04), commit 2 = "repo-parity refactor ... pom metadata" — i.e. the exact inversion r1 rejected. It also still prefixes every message with `impr:`/`test:`/`docs:`/`chore:` (lines 338-344), which r1 finding 3 and the DP-3510 style rule reject, and which PLAN.md §10 line 108 + §12 line 133 explicitly correct ("NO `impr:`/`docs:`/... prefixes").
- **Impact:** The plan now contains two contradictory canonical publication plans. `pub-01`'s declared input is the stale one; a fresh-context implementer following section-02 §E reproduces both r1 publication defects.
- **Correction:** Rewrite section-02 §E commit split and message examples to match PLAN.md §12 verbatim (6-commit order: rb-02+03+04 → rb-05+06+07 → rb-08+09a+09b+10 → verify-01 → rb-11+doc-* → expl-01+docker-01; plain capitalized sentences, no prefixes), or replace §E with a pointer to PLAN.md §12.

### B2. rb-09a/rb-09b have no step schemas; dangling `rb-09` dependency edge; stale `$ rb-modules` claims survive in three places

- **Location:** `PLAN.md` §10 lines 93, 102 (one-line descriptions only); `sections/01-repo-build-code.md` step rb-09 lines 478-492 (still a single unsplit step, `depends_on: [rb-08]`, goal still "its builders are rebuildable via `$ rb-modules`" line 482); rb-10 `depends_on: [rb-08, rb-09]` line 499 — `rb-09` no longer exists as a step id.
- **Evidence:** (a) No file defines `rb-09a`/`rb-09b` schemas (touches/inputs/outputs/acceptance). grep shows the ids appear only in PLAN.md prose and two downstream references (section-02 lines 382, 483). A fresh-context agent assigned "rb-09a" gets a parenthetical — no acceptance commands, no depends_on for rb-09b→rb-09a ordering (only implied by the W3 wave-table string). (b) r1 finding 2 required updating the false `$ rb-modules` coverage claim "in PLAN.md §2/§9 wording" — §10 line 104 records the correction, but PLAN.md §9 line 82 still says "infra-plane builders registered so `$ rb-modules` covers them", and section-01 retains it at lines 277 ("so `$ rb-modules` rebuilds them"), 322 ("so `$ rb-modules` covers them"), and the rb-09 goal line 482. The superseded banner (lines 335-338) covers rb-12…rb-15 and mentions the rb-09 split but does NOT mark these claims corrected.
- **Impact:** The machine-readable step graph has a dangling edge (rb-10 → rb-09), two canonical steps lack acceptance criteria, and the plan still advertises in three places a feature r1 proved impossible — the exact false-positive-verification defect r1 blocked on.
- **Correction:** (1) Add rb-09a/rb-09b step schemas (or an explicit pointer block in section-01 §F) with depends_on (rb-09a→rb-08, rb-09b→rb-09a, rb-10→rb-09b), touches, and `clean verify` acceptance; (2) fix rb-10's depends_on to `rb-09b`; (3) strike/correct the `$ rb-modules` coverage wording at PLAN.md §9 line 82 and section-01 lines 277, 322, 482 to state registration-only + documented limitation.

---

## Moderate findings

### M1. Step count is wrong: claimed 22, actual 23

- **Location:** `PLAN.md` §10 line 97: "Total: 22 steps (rb-01…rb-11 minus superseded = 11, doc-01…05 with doc-04 split a/b = 6, expl-01, docker-01, verify-01, verify-02, pub-01 = 22)."
- **Evidence:** rb-01…rb-11 is 11 ids; splitting rb-09 into rb-09a+rb-09b adds one → 12 rb steps. rb-12…rb-15 are outside the rb-01…rb-11 range, so "minus superseded" subtracts nothing (they were never counted). 12 + 6 (doc-01,02,03,04a,04b,05) + 5 (expl-01, docker-01, verify-01, verify-02, pub-01) = **23**. Recounted from the artifacts: 23 canonical steps.
- **Correction:** Fix the arithmetic and state "23 steps" (or explain the intended counting if rb-09a/b are meant to share one slot — they cannot, they are sequential steps).

### M2. Boot-smoke spec still not executable as written (r1-verification finding 6 only partially resolved)

- **Location:** `PLAN.md` §11 line 120 and OQ-2 line 140; `sections/02` §D.3 lines 309-314; verify-02 acceptance line 504.
- **Evidence:** §D.3 improved slightly (names `MONGO_DB_USE=false`, minimal `MAIN_MODULE_*`/`FILE_LOGGING_*`, expects `<=== L2 ... ===>` markers, `curl .../infra-plane/status`), but there is still no run command (`java -jar infra-plane/target/infra-plane-2.0.0-beta-01-SNAPSHOT.jar` or `spring-boot:run`), no env-var list, no port, no timeout, no pass/fail criteria. PLAN.md §10 line 110 claims "boot smoke command = `mvn ... spring-boot:run` with minimal env file (OQ-2 resolved empirically in verify-02)" — this names a Maven goal but no env file contents or expected output, and it conflicts mildly with §D.3's jar-run framing. verify-02 acceptance "manual smoke result recorded (boot success/failure + minimal env set documented)" remains non-falsifiable.
- **Correction:** Pick one command, write the exact minimal env set (or a pointer to a committed `.env.example`), expected log markers, curl URL+port, and timeout; record outcome + env list in STATUS.md.

---

## Minor findings (fix cheaply in same revision)

1. **verify-01 still duplicates rb-07's test-import scope** — section-02 line 483 still says "update the 5 existing test files' core imports", which rb-07 (section-01 line 451, 456) already owns and gates on. r1 sizing finding 8 unresolved. Tighten verify-01 to the ~4 new test classes.
2. **doc-05 acceptance still conditional** — line 446 "no stale `*Configurations` names remain **if the rename landed**"; r1 asked for unconditional. Now harmless in practice (depends_on rb-10 guarantees the rename) but should be made unconditional for consistency.
3. **Enforcer-floor "resolution" is a dodge** — PLAN.md §10 line 110 says copying core's pom machinery verbatim "resolves Maven-floor vs central-publishing inconsistency". Verbatim copy keeps `requireMavenVersion [3.8,)` while `central-publishing-maven-plugin` 0.12.0 effectively needs newer Maven; the inconsistency persists, merely undocumented. One line in RELEASING.md prerequisites (rb-03 scope) stating the effective Maven floor would actually resolve it.
4. **rb-06 touches paths lack the `additional_modules/` prefix** — line 436 lists `loaders/env/...` while acceptance (correctly) greps `additional_modules/loaders`; actual tree confirmed (`infra-plane/src/main/java/.../additional_modules/loaders/`). Cosmetic but was r1 sizing finding 7.
5. **PLAN.md §3 "75 Java files" vs section-01 "70 main + 5 test"** — actual count is 70 main + 5 test = 75 total; PLAN's phrasing is ambiguous, not wrong. Align wording.

---

## Resolved r1 findings — verified OK

- **Dedup (r1-sizing #1, r1-verif #1):** section-01 lines 335-338 banner marks rb-12…rb-15 SUPERSEDED; PLAN.md §10 line 87 repeats it; wave table no longer schedules them; verify-02/pub-01 depend only on surviving steps. Resolved.
- **depends_on → rb-10 (r1-sizing #3, r1-verif #4):** doc-02/03/04a `[doc-01, rb-10]`, doc-04b `[doc-01, doc-04a, rb-10]`, doc-05 `[doc-01, rb-10]`, verify-01 `[rb-10]`; transitive chains reach rb-10 for verify-02, docker-01, expl-01. Resolved (modulo B2's dangling rb-09 edge upstream).
- **doc-04 split (r1-sizing #4):** doc-04a = rest-api.md alone; doc-04b = ~10 remaining pages with an explicit doc-04c escape hatch. Adequate sizing for a fresh-context agent (mechanical format-mirroring work). Resolved.
- **Commit order compiles (r1-verif #2):** PLAN.md §12 new 6-commit order is dependency-safe — commit 1 (rb-02+03+04) keeps core dep at 1.5.1 so `InfraPlaneVersion` (unused until rb-05) and pom machinery compile green; migration/refactor/tests/docs/expl follow in order. Resolved **in PLAN.md** — but see B1: section-02 §E still contradicts it.
- **Commit-message prefixes (r1-verif #3):** fixed in PLAN.md §10/§12 — but see B1 for the stale §E text.
- **`-Werror` test-compile + fallback (r1-verif #5):** PLAN.md §10 line 110 states "-Werror applies to test-compile too — fix all warnings". Resolved at PLAN level; section-01 §B item 6 unchanged but subordinate.
- **`MongoDBModule` rename-only decision + `MongoDBConfgurations` typo fix:** recorded at PLAN.md §10 line 103 — sensible scoping (static mutable holder, ~51 reads). Resolved.
- **API-detail corrections** (CoreVersion `"unknown"`, `getPerfModule()` vs `PerformanceTuningModule`, `TerminalProgressRunnerModule.processing` instance method, `LogOutputModule.getInstance()`): PLAN.md §10 line 109. Consistent with r1-verified core signatures.
- **Acceptance commands real:** `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` confirmed verbatim at `.github/workflows/ci.yml:50`; `-Prelease -Dgpg.skip=true` shape consistent with core pom machinery (r1-verified line refs); jacoco path `target/site/jacoco/index.html` correct for report-only jacoco; single standalone pom, no aggregator — all confirmed.
- **No-push constraint intact:** PLAN.md §2 non-goals, §12, section-02 §E preamble all preserve local-commits-only on `dev`; current branch is `dev`. Resolved.
- **rb-12 oversized:** moot — superseded.

## Open questions / unverified assumptions

- Whether the orchestrator intends section-02 §E to be rewritten or delegated to PLAN.md §12 — either satisfies B1, but the contradiction must be removed before approval.
- rb-09a/b content split boundary (renames vs builders) is described only in PLAN.md prose; the schemas added per B2 should pin it down.
- I did not execute the build; `-Werror` exposure and `MONGO_DB_USE=false` boot remain empirical (correctly deferred to rb-04/verify-02).

## Required before approval

1. Rewrite or pointer-ize section-02 §E publication plan (B1).
2. Add rb-09a/rb-09b step schemas, fix rb-10 depends_on, purge stale `$ rb-modules` coverage claims (B2).
3. Correct step count 22 → 23 (M1).
4. Make the boot-smoke spec concrete (M2); fold in minors 1-5.
