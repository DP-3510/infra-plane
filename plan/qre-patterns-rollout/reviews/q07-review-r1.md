# Review — q07-test-infra (round 1)

- Step: q07-test-infra (stage: tests)
- Date: 2026-12-13
- Verdict: **APPROVED**

## Evidence inspected

- `plan/qre-patterns-rollout/PLAN.md` step q07 (lines 322–336) — acceptance criteria.
- `plan/qre-patterns-rollout/STATUS.md` — implementer report (lines 100–108).
- `infra-plane/pom.xml` — full file read; `git diff infra-plane/pom.xml`.
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/TestInfrastructureSmokeTest.java` — full file read.
- `find infra-plane/src/test -type f` → exactly 1 file (no TestSupport/InMemoryRepositories creep).
- `grep -rn "TestSupport|InMemoryRepositories|spring-boot-starter-test|SpringBootTest" infra-plane/src/test infra-plane/pom.xml` → 0 hits.
- `STYLE_GUIDE.md` §9 (lines 205–223) — test conventions.
- Reviewer-run verification: `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS**, `Tests run: 2, Failures: 0, Errors: 0, Skipped: 0` (JUnitPlatformProvider auto-detected), jar + repackage OK. Evidence produced by reviewer, not reused.

## Acceptance criteria check

1. **pom gains `org.junit.jupiter:junit-jupiter` (test scope, BOM-managed, no `<version>`)** — PASS.
   `pom.xml` lines 60–64: `junit-jupiter` with `<scope>test</scope>`, no version tag; managed by `spring-boot-starter-parent` 4.2.0 BOM. No `spring-boot-starter-test` anywhere.
2. **`mvn test` executes ≥1 test, green** — PASS. Reviewer re-ran `clean verify`: 2 tests run, 0 failures, BUILD SUCCESS.
3. **Smoke test deterministic, no Spring context, no Mongo, no private infra** — PASS.
   `TestInfrastructureSmokeTest` uses only `org.junit.jupiter.api.Test` + `Assertions`. `Main.class` is a class literal + `getName()` — does not trigger static initialization or `main()`. No Spring, Mongo, network, filesystem, or env access.
4. **`git diff infra-plane/pom.xml` shows ONLY test-dep addition on top of q01's swap** — PASS.
   Diff vs HEAD contains exactly two hunks: q01's `spring-boot-starter-data-mongodb` → `mongodb-driver-sync` replacement (already-reviewed q01 scope; nothing is committed yet, so both approved changes appear in the working diff) and the new junit-jupiter test-scope block. No other pom changes.
5. **Scope: pom.xml test section + src/test/** + STATUS.md** — PASS.
   Working tree has unrelated changes from parallel steps q03/q05/q06 (untracked configs, AuthHashSupport, controller edits, `expl/environment/`), which belong to those steps, not q07. q07's own footprint is exactly pom test dep + `src/test/**` (1 file).

## Findings

None blocking.

## Non-blocking observations

- Class name `TestInfrastructureSmokeTest` technically satisfies STYLE_GUIDE §9.2 (`<X>Test`) but reads awkwardly with the leading `Test`; a name like `TestInfrastructureSmoke` or `BuildSmokeTest` would be clearer. Cosmetic only — q08 will add the real suites and may rename.
- The smoke test asserts `Main.class.getName()` — a trivial classpath sanity check. Adequate for bootstrap; acceptable per plan's "one smoke test" output.

## Review pass required after fixes?

No — no fixes requested.
