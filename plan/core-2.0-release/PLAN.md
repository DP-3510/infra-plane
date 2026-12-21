# PLAN — core-2.0-release

- Slug: `core-2.0-release`
- Created: 2026-12-15
- Last updated: 2026-12-15
- STATUS: IN_REVIEW

## 1. Goal

Migrate infra-plane to `io.github.dp-3510:core:2.0.0-beta-01-SNAPSHOT` (core `main` @ `035aeac`), reorganize the repo to mirror the core repo, adopt core 2.0 conventions/features throughout, and prepare it for a public GPLv2 release — all on the `dev` branch, local commits only, no push.

## 2. Confirmed scope and non-goals

Scope:
- Core dependency bump 1.5.1-beta-01 → 2.0.0-beta-01-SNAPSHOT; infra-plane artifact version aligned to `2.0.0-beta-01-SNAPSHOT`.
- Full code migration to core 2.0 API (removed-not-deprecated renames: `configs`→`modules`, `*Module` suffixes, `Lx...Int` contracts, `core.core` composition root, `LxSecretStoreInt`, `LxDataLoadControllerInt` returning `ProcessingResult<Boolean>`, `TerminalModule`, `TerminalProgressRunnerModule`, etc.).
- Convention refactor of infra-plane's own classes: dissolve `additional_modules/` into SDK-style top-level packages, `*Configurations`→`*Module`, `LxBuildableInt` builders, `BuilderRegistry`/`ModuleFactoryRegistry` registration, grouped command setter with checked `placeCommand` results.
- Repo parity with core: AGENTS.md (dev-first rule for future public repo), NOTICE, README/CONTRIBUTING/SECURITY/RELEASING/CHANGELOG rewrite, .gitignore (`plan/`, `*.env`), `.github` fixes (CI watches `main`+`dev`, PR template path fix, version placeholders).
- Build parity: port core pom machinery (enforcer, `-Xlint:all -Werror`, pinned surefire, jacoco 0.8.16, central-publishing, `release` profile, metadata block), filtered `infra-plane-version.properties` + version class.
- Docs: `docs/2.0.0/` tree mirroring core's structure with infra-plane domain content; full env-var arguments reference.
- expl/ and docker/java-21/ real assets adapted from core templates.
- Tests: fix existing 5 test files for core 2.0 imports; add unit tests for env loaders + AuthHashSupport.
- Core 2.0 feature adoption per section-01 §E: perf module/PERF_* + file-logging session tree + `$ log-*`/`$ env*`/`$ exe-*` commands adopted free via bootstrap; BuilderRegistry registration for infra-plane builders; execution engine and NetworkRequestSenderModule DEFERRED (no workloads, no core-managed HTTP) — documented.

Non-goals:
- No push, no PR, no merge to `main` — explicit user request required.
- No changes to the core repo itself (read-only evidence source; worktree build only).
- No changes to sibling repos (SDK already on 2.0.0; other apps stay on 1.5.1).
- No Spring Data MongoDB introduction; `mongodb-driver-sync` stays.
- No execution-engine workloads designed for infra-plane (deferred feature).
- No secrets committed; `*.env` gitignored.

## 3. Current-state constraints (evidence)

- infra-plane `infra-plane/pom.xml:42` depends on `core:1.5.1-beta-01-SNAPSHOT`; artifact version `1.5.1-beta-01-SNAPSHOT` (line 17); `APP_VERSION` hardcoded in `Main.java:24`; no `src/main/resources`.
- 75 Java files, 65 import `io.github.dp3510.core.*`; no SDK dependency; wire contract = HTTP endpoints only.
- Core 2.0 removed old classes (not deprecated) — full rewrite surface enumerated in `research/ecosystem-core-2.0.md` and `research/core-2.0-delta.md`.
- `~/.m2` core 2.0.0-beta-01-SNAPSHOT jar (built 21:28) predates core `main` tip commits → rebuild required (step rb-01).
- Core working tree on `dev` has uncommitted `ExecutionManagerModule.java` change → build from detached worktree at `main`@`035aeac`.
- CI triggers only on `main` today; jacoco step dead (no jacoco in pom); PR template references `-f core/pom.xml`.
- `Universal_Controller` carries "TEMPORARILY NO SECURE LAYERS" comment — security finding to document, flagged in final report (OQ-6).

## 4. Conventions implementation must follow

- Dmitrij DP-3510 Java style: `/home/main/.codex/skills/dp3510-java-style/SKILL.md` + `/home/main/.codex/skills/dp3510-coding-concepts/SKILL.md` (pointer rules in `.devin/rules/`).
- Core 2.0 module orientation: role contracts `Lx...Int`, concrete `*Module` suffix, kebab-case module keys, `ProcessingResult<T>` everywhere, `ModuleManager` thin facade via `getXModule` accessors.
- Docs in English, operator-facing, core docs/2.0.0 format conventions.
- Commit messages: short capitalized English sentence ending with period.
- `plan/` never committed.

## 5. Proposed structure

See sections/01-repo-build-code.md §A–E and sections/02-docs-expl-verify-publish.md §A–E for exact file lists. Headline changes:

- Root: +AGENTS.md, +NOTICE; rewrite README/CONTRIBUTING/SECURITY/RELEASING/CHANGELOG; fix .gitignore, .github/*.
- Build: infra-plane/pom.xml machinery port; infra-plane/src/main/resources/infra-plane-version.properties; tools/InfraPlaneVersion.java.
- Code: package restructure `additional_modules/**` → `main/ modules/ builders/env/modules/ loaders/ setters/ commands/`; all core API renames; own `*Module` POJOs + `LxBuildableInt` builders + registry registration.
- Docs: docs/2.0.0/** tree; docs/1.5.1 retired.
- expl/: environment/, vault/, downstream/, docker/ subtrees + README rewrite.
- docker/java-21/: compose + env templates.

## 6. Ecosystem integration

- core: dependency only; rebuilt snapshot installed to ~/.m2 from clean worktree.
- infra-plane-integration-sdk: already on core 2.0.0; infra-plane does NOT depend on it — HTTP wire contract unchanged (verified endpoint literals match SDK `EndPointModule`).
- Other apps remain on core 1.5.1 — unaffected.

## 7. Data contracts

- REST wire contract unchanged (paths + JSON) — SDK 1.5.1 clients keep working; documented in docs/2.0.0/integration/wire-compatibility.md.
- Env-var renames: core-owned vars get new names/prefixes (see research/core-2.0-delta.md; migration.md lists 13 renames); infra-plane's own vars keep `MONGO_DB_*`, `ADDITIONAL_VAULT_*`, `INFRA_PLANE_*` prefixes.
- Remote-config/report: infra-plane loads remote secrets via `VaultServerAdapterModule.fetchSecrets` — contract unchanged apart from class rename.
- File-logging session tree `<base>/<app-session>/current-run → yyyy.MM.dd-NN` replaces flat layout — operator-facing change, documented in migration docs.

## 8. Deployment plan

- docker/java-21/ compose + env templates adapted from core's consumer template for the Spring Boot fat jar; external MongoDB documented (no compose-managed mongo — OQ-1 resolved: omit).
- `-Prelease` Maven profile produces sources/javadoc jars; unsigned dry-run validation per RELEASING.md.

## 9. Control and operational surface

- Terminal commands: existing `$ ls-services`, `$ rl-*`, `$ pg-*`, `$ help` preserved; core 2.0 commands (`$ exe-stats`, `$ exe-status`, `$ log-sessions`, `$ log-audit`, `$ env`, `$ env-var`, `$ env-edit`, `$ prf-stats`, `$ gc`, `$ rb-modules`) become available through bootstrap; infra-plane module builders are registered in `BuilderRegistry` per convention, but NOTE: core's rebuild command iterates fixed module-key lists, so infra-plane builders are NOT covered by `$ rb-modules` — limitation documented in docs.
- REST: unchanged endpoints; `Universal_Controller` security posture documented.

## 10. Step decomposition

Canonical step ids: `rb-*` from sections/01 for foundation/migration/refactor; `doc-*`, `expl-01`, `docker-01`, `verify-*`, `pub-01` from sections/02 for docs/expl/verification/publication. **Section-01 steps rb-12, rb-13, rb-14, rb-15 are SUPERSEDED** by the section-02 steps (duplicate scope) — do not implement them. `core-2.0-migration` placeholder = `rb-07`. Full schemas in the section files.

| Wave | Steps | Notes |
|------|-------|-------|
| W1 foundation (parallel) | rb-01, rb-02, rb-03, rb-04 | rb-01 external core build; rb-04 keeps build green on core 1.5.1 |
| W2 migration (sequential, red→green) | rb-05 → rb-06 → rb-07 | build intentionally red until rb-07 |
| W3 refactor (sequential) | rb-08 → rb-09a → rb-09b → rb-10 | package dissolve → `*Module` renames → builders/registry+typed lookups → command setter |
| W4 docs/expl/tests | rb-11, doc-01 → {doc-02, doc-03} → {doc-04a, doc-04b, doc-05}, expl-01, docker-01, verify-01 | doc-02…doc-05 + verify-01 depend on rb-10 (final class names; doc-01 needs only rb-07); expl-01 after doc-02+03; docker-01 after expl-01 |
| W5 gate + publish | verify-02 → pub-01 | verify-02 depends on all; pub-01 commits grouped on dev, no push |

Total: 23 steps (rb-01…rb-11 with rb-09 split into rb-09a/rb-09b = 12, doc-01…05 with doc-04 split a/b = 6, expl-01, docker-01, verify-01, verify-02, pub-01 = 23).

### r1-critic resolutions (2026-12-15)

- Dedup: rb-12/13/14/15 marked SUPERSEDED; doc-*/expl-*/docker-*/verify-* own docs/expl/verify/publish scope. Wave table corrected.
- rb-09 split into rb-09a (`*Configurations`→`*Module` renames incl. typo fix `MongoDBConfgurations`→`MongoDBModule`) and rb-09b (`LxBuildableInt` builders + registry registration + typed `requireModule` lookups).
- **`MongoDBModule` design decision:** `MongoDBConfgurations` is a static mutable holder populated imperatively by its env loader (~51 static reads across ~14 files, no builder exists). Default = RENAME-ONLY to `MongoDBModule`, preserving the static-holder shape — converting to an immutable builder POJO is deferred (blast radius too large for this initiative; recorded as deviation). Other config classes that already have env builders become proper `*Module` POJOs + `LxBuildableInt` builders.
- **`$ rb-modules` correction:** core's `BuildModulesCommand` iterates fixed `BASIC_MODULE_KEYS`/`ADDITIONAL_MODULE_KEYS` lists, NOT `BuilderRegistry.getBuilderKeys()` — registering infra-plane builders alone does NOT make them rebuildable. rb-09b still registers builders (correct convention, future-proof) but acceptance no longer claims `$ rb-modules` coverage; docs state the limitation. No custom L2 rebuild command in this initiative.
- doc-04 split: doc-04a = `usage/rest-api.md` (full endpoint reference); doc-04b = usage/integration/conventions/architecture remainder.
- depends_on corrected: doc-02…doc-05, verify-01 depend on `rb-10` (post-rename names), not just rb-07.
- Publication order fixed (earlier commits provide later APIs): (1) rb-02+rb-03+rb-04 root files/community docs/pom machinery+version resource — compiles on core 1.5.1; (2) rb-05+rb-06+rb-07 core 2.0 migration; (3) rb-08+rb-09a+rb-09b+rb-10 refactor; (4) verify-01 tests; (5) rb-11+doc-* docs; (6) expl-01+docker-01. Each commit left compiling.
- Commit messages: plain capitalized sentences ending with period — NO `impr:`/`docs:`/`test:`/`chore:` prefixes (matches core history + DP-3510 style).
- API detail corrections: `CoreVersion`-equivalent returns `"unknown"` (not "not-set"+error) — mirror actual core behavior in `InfraPlaneVersion`; perf adoption distinguishes `getPerfModule()` (`LxPerfModuleInt` facade) from `PerformanceTuningModule`/`PERF_*` config; `TerminalProgressRunnerModule.processing(...)` is an instance method (SDK 3-arg overload); `LogOutputModule` reached via `getInstance()`.
- Build details: copy core's enforcer/pom machinery VERBATIM (resolves Maven-floor vs central-publishing inconsistency); `-Werror` applies to test-compile too — fix all warnings; boot smoke command = `mvn -B -ntp -f ./infra-plane/pom.xml spring-boot:run` with minimal env file (OQ-2 resolved empirically in verify-02).

## 11. Verification plan

Canonical commands (from .github/workflows/ci.yml + section-02 §D):

- `git diff --check` — whitespace gate.
- `mvn -B -ntp -f ./infra-plane/pom.xml clean verify` — build+tests+jacoco.
- `mvn -B -ntp -f ./infra-plane/pom.xml -Prelease -Dgpg.skip=true clean verify` — release shape (sources/javadoc jars).
- Artifacts: `infra-plane/target/site/jacoco/index.html`, `infra-plane/target/infra-plane-2.0.0-beta-01-SNAPSHOT.jar`.
- Manual boot smoke (OQ-2): determine minimal env set incl. `MONGO_DB_USE=false` behavior; record in STATUS.
- Docs link/var-name cross-check in verify-02.

## 12. Publication plan

- Work type: `impr`; branch: `dev` (current; repo private→public later, dev-first rule applies once public).
- Local commits only on `dev`, in dependency-safe order (each commit compiles):
  1. rb-02 + rb-03 + rb-04 — root/community files + pom machinery + version resource (green on core 1.5.1).
  2. rb-05 + rb-06 + rb-07 — core 2.0.0-beta-01 migration.
  3. rb-08 + rb-09a + rb-09b + rb-10 — convention refactor.
  4. verify-01 — tests.
  5. rb-11 + doc-01…doc-05 — docs.
  6. expl-01 + docker-01 — examples/deployment.
- Commit messages: short capitalized English sentences ending with a period; no type prefixes.
- NO push/PR unless user explicitly requests.
- Final report: commit hashes, verify evidence, docs tree, deviations, open questions, security finding (OQ-6).

## 13. Open questions (resolved defaults — user away, auto-exec)

- OQ-1 compose mongo: OMIT, document external MongoDB. (decided)
- OQ-2 `MONGO_DB_USE=false` boot: verify empirically in verify-02. (pending)
- OQ-3 core-doc pointer links: plain repo-path notation `core/docs/2.0.0/arguments/...`. (decided)
- OQ-4 own `*Configurations` rename: YES → `*Module` (rb-09); docs use final names. (decided)
- OQ-5 version: `2.0.0-beta-01-SNAPSHOT` + `docs/2.0.0/`. (decided)
- OQ-6 `Universal_Controller` "TEMPORARILY NO SECURE LAYERS": document actual behavior; flag as security finding in final report. (pending)
- Core build ref: detached worktree at `main`@`035aeac` (NOT dirty `dev` tree). (decided)
- `$ rb-modules` coverage: register infra-plane module builders; bootstrap-only secret/Mongo loaders documented as not rebuildable via `$ rb-modules`. (decided)
- `AdditionalDataLoadController_Impl` → rename `loaders/L2DataLoadController` during rb-08 move. (decided)

---

## Amendment 2026-12-18 — core re-sync + full features + repo parity + Apache-2.0

User extended scope mid-execution (auto-exec mandate): core re-targeted to latest
@646502d (59 new commits — interfaces split, token infra, registries, execution
engine, docs evergreen tree, Apache relicensing), ALL core features adopted
(previous deferrals revoked), full repo/docs parity with core, GPLv2→Apache-2.0.

New sections: `sections/03-core-resync-features-license.md` (rb-16, feat-01..05,
lic-01), `sections/04-docs-parity.md` (docs-06..11, tools-01, ci-01),
`sections/05-expl-docker-ci.md` (expl-02, docker-02, dispositions).
Research: `research/core-delta-feature-matrix.md`, `research/repo-parity-map.md`,
`research/license-migration-map.md`.

### New waves (revised r1 — mirrors STATUS.md amendment table)

| Wave | Steps | Notes |
|------|-------|-------|
| N0 blocking | core-01 | orchestrator: rebuild+install core@646502d (main tree==dev verified); jar sha recorded |
| N1 re-sync | rb-16a → rb-16b | mechanical interfaces-split sweep → semantic audit + green gate |
| N2 features (sequential) | feat-01 → feat-02a → feat-02b → feat-02c → feat-03 → feat-04 → feat-05 | network client, execution engine (spike→workloads→batch), module security, CORE logging, jcstress |
| N3 license | lic-01 | after feat-05; pom <licenses> + files + greps (no fat-JAR claim) |
| N4 docs | doc-02/03 re-review → docs-06 → tools-01 → docs-07 → docs-08a/b/c → docs-09a/b → docs-10a/b → docs-11 | tools-01 before content steps; doc-02/03 re-review refreshes arguments/core vs @646502d |
| N5 expl/docker/ci | expl-02, docker-02, ci-01 | after docs-11 for env accuracy |
| N6 gate+publish | verify-02 → pub-01 | verify+check-docs.sh+compose config+boot smoke+link check; grouped commits on dev |

Superseded: doc-04a/doc-04b/doc-05 (→ docs-07/08/09/10), expl-01/docker-01 (→ expl-02/docker-02), rb-16 (→ rb-16a/b), feat-02 (→ feat-02a/b/c), docs-08/09/10 (→ a/b/c splits), tools-01 position fixed after docs-06.

### Key decisions recorded

- docs/2.0.0/ remains the version-scoped tree (parallel to core's docs/2.0.0 role);
  evergreen dirs added for live cross-cutting docs. Freshness gate exempts \d* dirs.
- Execution engine adopted for reload/purge/universal-batch workloads (lazy init,
  no bootstrap wiring); failure policy = per-item continue (matches existing loops).
- LxModuleSecInt applied to infra-plane registry modules; SecurityController/Token_Model
  HTTP authz remains authoritative — boundary documented.
- Terminal stays daemon-default (`initTerminal()` post-startTerminal(false)); prod
  exposure documented, no initTerminal(false) needed for JVM exit.
- expl/consumer-maven skipped (service not library; SDK repo owns consumer proof).
- OWASP lane only if pom security-scan profile exists; Trivy job always.
- Actions pinned to SHAs per core convention.
- Publication: local commits on dev grouped by concern; NO push (unchanged).
