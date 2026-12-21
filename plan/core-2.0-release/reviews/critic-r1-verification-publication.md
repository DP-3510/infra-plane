# Critic verdict — core-2.0-release (round 1)

- Lens: verification realism + publication realism + risk coverage (assigned lenses a/b/c).
- Reviewed: `plan/core-2.0-release/PLAN.md`, `sections/01-repo-build-code.md`, `sections/02-docs-expl-verify-publish.md` (2026-12-15).
- Verdict: **CHANGES**

## Verified-as-sound claims (evidence checked, no action needed)

- Canonical build command `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` matches `.github/workflows/ci.yml:50` exactly; `-f infra-plane/pom.xml` is correct — repo has a single standalone pom (`infra-plane/pom.xml`), no aggregator, no `mvnw` (verified `find`).
- CI currently triggers only on `[main]` (`ci.yml:4-8`); plan's fix to `[main, dev]` matches core's actual `.github/workflows/ci.yml:4-8` (`branches: [main, dev]`).
- PR template stale ref verified: `.github/PULL_REQUEST_TEMPLATE.md` ~line 20 contains `` `mvn -B -ntp -f core/pom.xml clean verify` ``.
- Pom-machinery line references in section-01 §B are accurate against `sdks/core/core/pom.xml`: metadata ~13-43, resources filtering 91-96, enforcer 99-121, resources-plugin 123-130, compiler `-Xlint:all -Werror` 132-143, surefire `useModulePath=false` 145-152, jacoco 0.8.16 report-only 167-185, central-publishing 187-195, `release` profile (source/javadoc/gpg) 199-254. `-Dgpg.skip=true` is the correct skip property; jacoco `report`@`test` produces `target/site/jacoco/index.html` as claimed; no coverage `check` goal exists in core — plan correctly says report-only.
- Keeping `spring-boot-starter-parent:4.2.0` (infra-plane/pom.xml:8-13) while porting plugin blocks explicitly is sound; explicit `<version>` in `<build><plugins>` overrides parent pluginManagement.
- Tests: all 5 test files exist as listed; grep confirms no `@SpringBootTest`/`MongoClient` — they are unit-only, so `clean verify` needs no MongoDB. Plan's "no integration tests" scoping is realistic.
- Jackson: infra-plane already uses `tools.jackson.databind` (Jackson 3, e.g. `AdditionalSecrets_Loader.java:5`) and `jackson-bom 3.3.0` is already imported in the pom (lines 26-36) — no `com.fasterxml` migration debt.
- `Universal_Controller.java:23` "TEMPORALLY NO SECURE LAYERS" comment verified; `Main.java:24` hardcoded `APP_VERSION = "1.5.1-beta-01-SNAPSHOT"` verified.
- Publication constraints honored: work on `dev` (current branch, clean tree), no push/PR/merge-to-main anywhere in the plan; `plan/` and `*.env` already gitignored (.gitignore verified).
- Maven 3.9.12 / Java 21.0.12 local toolchain satisfies enforcer `[21,22)`/`[3.8,)` and central-publishing's Maven floor.

## Findings (blocking first)

1. **BLOCKING — Unresolved step duplication/omission between section-01 and section-02; wave table and step count are wrong.** PLAN.md §10 lists only rb-01…rb-11 plus section-02 steps and claims "Total: 21 steps" (arithmetic only works if rb-12, rb-13, rb-14, rb-15 are silently dropped). But section-01 still defines rb-12 (`docs/2.0.0/` skeleton + arguments ≈ doc-01..doc-03), rb-13 (usage/migration/feature docs ≈ doc-04/doc-05), rb-14 (`expl/` + docker decision ≈ expl-01 + docker-01), rb-15 (final verification gate ≈ verify-02). Section-01 Q6 flags this "for orchestrator merge" but PLAN.md never resolves it. Consequences: two competing final-verification gates (rb-15 vs verify-02), two owners for `expl/`/`docker/` (rb-14 vs expl-01/docker-01 — both list `expl/**`, `docker/**` in `touches`), and depends_on graphs that disagree (e.g. rb-14 `depends_on: []` "can run any wave" while expl-01 depends on doc-02/doc-03). Correction: PLAN.md must explicitly deduplicate — state which rb-steps are superseded by which section-02 steps (or vice versa), remove or mark the losers, fix the step count, and make `pub-01`'s `depends_on` enumerate the surviving set. Without this, "which gate is canonical" is ambiguous — a verification-realism defect.

2. **BLOCKING — Publication commit order violates the plan's own dependency (and the global commit-ordering rule).** PLAN.md §12 and section-02 §E order commits as (1) core 2.0 API migration+refactor, (2) build/release machinery. But rb-05's `Main.java` migration replaces `APP_VERSION` with `InfraPlaneVersion.get()`, and `InfraPlaneVersion.java` + `infra-plane-version.properties` + the pom version bump are all created in rb-04 (the "build/release machinery" step, section-01 lines 157-168, 389-405). As ordered, commit 1 references a class that does not exist yet and bumps the core dep against a pom still at `1.5.1-beta-01-SNAPSHOT` artifact version — commit 1 cannot compile. This also inverts the global rule "order commits so earlier commits provide the APIs or behavior that later commits use." Correction: reorder so the version resource/`InfraPlaneVersion`/pom machinery lands in or before the migration commit (e.g. commit 1 = rb-04 machinery, commit 2 = rb-05…rb-10 migration+refactor), or explicitly state that intermediate commits need not build and accept that. Pick one and write it into §E/§12.

3. **MODERATE — Commit message prefixes contradict DP-3510 style.** Section-02 §E proposes messages literally prefixed `impr:`, `test:`, `docs:`, `chore:`. Core's actual history (`git log main`: "Fixed CI-order-sensitive test isolation issues.", "Migrated expl examples to the 2.0.0 module APIs.") and the style rule use plain capitalized sentences ending with a period — no conventional-commit prefixes. PLAN.md §12 says "DP-3510 commit message style" while §E writes prefixed messages; they disagree. Correction: drop the prefixes (or get explicit user sign-off for a new convention) and make §E examples match core history.

4. **MODERATE — Docs steps' `depends_on` do not encode the rename they document.** doc-04 and doc-05 document "post-rename"/"final" class names (`components/` pages, rest-api command lists) but depend only on `core-2.0-migration` = rb-07 (PLAN.md line 87). The renames they must reflect land in rb-08/rb-09/rb-10. Section-02's own preamble (lines 354-360) acknowledges this but the step graph doesn't. If W4 runs parallel to late-W3 per the wave table's loose grouping, docs can be written against `*Configurations`/`additional_modules` names that then change. Correction: add rb-10 (or rb-09) to doc-04/doc-05 `depends_on`, or state explicitly that W4 starts only after W3 completes.

5. **MODERATE — `-Xlint:all -Werror` risk is acknowledged but under-bounded.** Section-01 §B item 6 says "may surface pre-existing warnings; expected small." Two gaps: (a) plugin-level `<configuration>` applies `-Werror` to **test-compile** too, so the 5 test files + new loader tests must also be warning-free — say so; (b) no fallback if warnings are not small (e.g. `this-escape`, `serial`, `deprecation` across 75 files + Spring Boot 4.2.0/Jackson 3 APIs). `-Xlint:all` on JDK 21 includes categories like `this-escape` that a Spring-style codebase can trip. Correction: add to rb-04 acceptance an explicit test-compile check and a stated policy (fix warnings vs. narrow lint with justification recorded in deviation log).

6. **MINOR — Manual boot smoke is not executable as written.** PLAN.md §11 / section-02 §D.3 / OQ-2 say "determine minimal env set incl. `MONGO_DB_USE=false` behavior" with no command, jar path, env list, expected log markers, or curl target/timeout. verify-02's acceptance ("manual smoke result recorded") can't be checked objectively. Correction: specify e.g. `java -jar infra-plane/target/infra-plane-2.0.0-beta-01-SNAPSHOT.jar` with a named minimal env set, expected `<=== L2 ... ===>` markers, `curl http://localhost:<port>/infra-plane/status`, and a timeout; record pass/fail + env list in STATUS.md.

7. **MINOR — Enforcer Maven floor inconsistent with central-publishing requirement.** rb-04 copies `requireMavenVersion [3.8,)` verbatim from core, but `central-publishing-maven-plugin` 0.12.0 as an `<extensions>true</extensions>` plugin effectively requires a newer Maven (3.9.x line) and loads before enforcer runs, so the rule can't guard it anyway. Local/CI Maven is fine today; correction is one line — either raise the floor or note the plugin's own requirement in RELEASING.md prerequisites (which the plan already partially does via "maintainer prerequisites").

## Risk-coverage assessment (lens c)

Covered adequately: file-logging session-tree break (CHANGELOG + migration.md + deployment note), 13 core env-var renames (migration table + docs pointer group), MongoDB SSL/`KEY_STORE_*`/`TRUST_STORE_*` consumption (`MongoDBSetter` cited, docs pointer group), unit-test feasibility (verified no Mongo/Spring-context tests), `Universal_Controller` security posture (OQ-6 → known-issues + final-report flag), jackson 3 (already migrated), no-SDK-dependency wire contract.

Under-specified beyond findings above: nothing else rises to blocking. The `MONGO_DB_USE=false` boot path is the single largest unknown and is correctly parked as OQ-2 pending empirical check in verify-02 — acceptable provided finding 6 makes that check concrete.

## Open questions / unverified assumptions

- Whether intermediate pub-01 commits must compile (bisectability) is unstated; finding 2 asks the planner to decide explicitly.
- I did not execute `mvn clean verify`; `-Werror` exposure is assessed statically only.
- core `main`@`035aeac` detached-worktree build (rb-01) is plausible and consistent with STATUS.md; not re-verified by building.

## Recommendation

Return to planner for revision addressing findings 1-4 (blocking/moderate); findings 5-7 can be folded into the same revision cheaply. A second critic round on the revised PLAN.md is required before user approval.
