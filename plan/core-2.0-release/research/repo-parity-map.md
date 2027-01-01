# Repo-parity map — core vs infra-plane

## 1. Mandate and scope

Map `DP-3510/core` (read-only root: `/home/main/Projects/Repositories/own/sdks/core`)
repository organization onto `DP-3510/infra-plane` (target:
`/home/main/Projects/Repositories/own/apps/infra-plane`, branch `dev`, working tree
including uncommitted changes) and produce a gap table so infra-plane can be
organized the same way. Research only; no files changed.

## 2. Core repo inventory (confirmed)

### 2.1 Top level

| Entry | Purpose |
|---|---|
| `AGENTS.md` | dev-first public-repo workflow rule |
| `README.md` | library pitch: feature bullets each ending `→ docs` deep-links, Requirements, Build/install/use (mvn + dep + `CoreBootstrapModule` snippet), Security notes, Documentation index links, License |
| `CHANGELOG.md` | Keep-a-Changelog format; `## [2.0.0-beta-01] - Unreleased` with `### Breaking` / `### Added` sections |
| `CODE_OF_CONDUCT.md`, `CONTRIBUTING.md`, `LICENSE`, `NOTICE`, `SECURITY.md`, `RELEASING.md`, `STYLE_GUIDE.md` | standard project files; SECURITY.md = supported-versions + GitHub private-vulnerability-reporting policy + user security notes; RELEASING.md = manual Maven-Central-readiness doc (no automation) |
| `.gitignore` | target/, `*.env`, `plan/`, `jcstress-results-*.bin.gz`, `node_modules/`, `__pycache__/` |
| `.markdownlint-cli2.jsonc` | house lint config: global relaxations (MD013/14/38/41/60, MD024 siblings_only, MD033 br/details/summary) + per-area overrides (`docs/2.0.0/**` frozen, `docs/templates/**`, per-file exceptions) |
| `core/` | the Maven module (`pom.xml`, `japicmp-baseline.sh`, `src/{main,test,jmh,jcstress?}`) |
| `docs/` | full evergreen + frozen tree (below) |
| `expl/` | copy-and-adapt operator examples (below) |
| `docker/java-21/` | consumer docker-compose template |
| `tools/docs/` | doc-quality CI gates |
| `.github/` | `workflows/ci.yml`, `ISSUE_TEMPLATE/{bug_report,feature_request,config}.yml`, `PULL_REQUEST_TEMPLATE.md`, `dependabot.yml` |
| `orch/` | builder-mailbox dir — local-only orchestration state, NEVER committed, excluded from doc gates. Do NOT copy. |

### 2.2 `docs/` tree — evergreen vs frozen split

`docs/README.md` defines the model: **evergreen** purpose-dirs describe the current
line and carry a `**Last verified:** <version> — <YYYY-MM-DD>` footer as the last
non-empty line; **frozen** `docs/<version>/` trees (first segment starts with a digit)
are point-in-time archives exempt from freshness rules.

- `docs/README.md` — index with per-directory audience/content/status table + reading order
- `docs/DOCUMENTATION_STANDARDS.md` — binding rules: verify every claim against source, real defaults only, `ProcessingResult` semantics documented, source-package links, markdown-canonical, **Mermaid for all diagrams**, footer convention, relative-link rules
- `docs/MIGRATION_MAP.md` — page-by-page record of the `docs/2.0.0/` → evergreen migration
- `docs/architecture/` — `README.md`, `module-orientation.md` (embedded mermaid suite)
- `docs/core/` — feature deep-dives: `bootstrap/`, `execution/` (+`examples/`), `logging/` (+`examples/`), `network/` (+`examples/`), `performance/` (+`examples/`), `terminal/`, `modules/`, `module-registry/` (+`examples/`), plus pages: `module-security.md` (token infrastructure + `LxModuleSecInt` contract + `ROOT_PROTECTION_*`), `module-registry.md`, `module-dependency-graphs.md` (mermaid), `universal-registry.md`, `secrets-management.md`, `http-clients.md`, etc.
- `docs/api/` — `interfaces/*.md` (12 grouped `Lx*Int` contract pages incl. `security.md`, `registry.md`, `commands.md`), `components/*.md`, `spi/execution-spi.md`
- `docs/guides/` — getting-started, migration, configuration, quickstarts, `integration/` (docker-java-21, interfaces, lx-layers, modules), `examples/consumer-bootstrap.md`
- `docs/operations/` — terminal, known-issues, platform-support, `examples/terminal-session.md`
- `docs/testing/` — README + `guarantees-registry.md` (4-col Status tables, enum enforced by check-freshness)
- `docs/reference/` — `configuration/README.md` consolidated var reference + `configuration/variables/<group>/` one page per env var + `conventions/` (coding-style-pointer, command-naming, result-statuses)
- `docs/development/` — onboarding, versioning, maintenance (footer/staleness process owner)
- `docs/templates/subsystem-page.md` — canonical page skeleton
- `docs/2.0.0/` — FROZEN snapshot of the previous doc layout: `arguments/<group>/<VAR>.md`, `components/`, `conventions/`, `execution/`, `integration/`, `logging/`, `network/`, `performance/`, `terminal/`, `usage/`, `architecture/`
- Mermaid usage: 23 ```mermaid blocks across `docs/` — no standalone `.mmd`/image files; diagrams embedded in pages, CI-validated.

### 2.3 `tools/docs/` — doc-quality gates (CI job `docs`)

- `check-docs.sh` — 4 stages over every committable md file: markdownlint-cli2 → `check-links.py` (internal relative links + anchors) → `check-mermaid.mjs` (mermaid-cli `mmdc` syntax render) → `check-freshness.py`
- `list-md-files.sh` — `git ls-files` + untracked-non-ignored `*.md`, excludes `orch/`
- `check-freshness.py` — requires `**Last verified:** <ver> — <YYYY-MM-DD>` as last non-empty line on every evergreen `docs/` page; warn>180d, fail>365d; frozen `docs/\d*/` and `docs/templates/` exempt; enforces Status-enum cells in `docs/testing/guarantees-registry.md`
- `check-links.py`, `check-mermaid.mjs`, `package.json`/`package-lock.json` (markdownlint-cli2 0.24.2, mermaid-cli 12.2.0, puppeteer), `puppeteer-config.json`, `tools/docs/README.md`
- CI job (`ci.yml`): `npm ci --prefix tools/docs` then `bash tools/docs/check-docs.sh`; blocking required job. Runs on push/PR to main/dev only.

### 2.4 `expl/` — canonical layout (expl/README.md is a ~330-line operator index)

- `consumer-maven/` — compilable consumer proof (pom + Main.java + TerminalProgressExample.java + smoke test)
- `environment/*.env.example` — 4 scenario templates (basic-bootstrap, file-logging, plain-http, vault-mtls)
- `docker/java-21-template-expectations.md` — companion to `docker/java-21/`
- `downstream/` — integration-expectations.md, maven-dependency.example.xml, spring-import.example.java
- `vault/` — network-secret.example.json (KV-v2 `/data/data` shape), vault-expectations.md
- Explicit "artifact categories intentionally not present" section

### 2.5 `docker/java-21/` — consumer template

`docker-compose.yml` (eclipse-temurin:21-jdk, env_file list, uid/gid, tty, volume/ports/network placeholders) + `.env.example` + `core-env/*.env.example` (8 files mirroring var groups) + `add-env/{add,infr}.env.example`.

### 2.6 CI (`.github/workflows/ci.yml`)

3 jobs: `verify` (whitespace check + `mvn -f core/pom.xml clean verify` + jacoco artifact), `docs` (above), `vulnerability-scan` (Trivy fs scan weekly cron + dispatch, `ignore-unfixed`, report-only on PRs; optional OWASP dependency-check lane gated on `NVD_API_KEY` secret and `security-scan` Maven profile). Core pins actions by SHA; infra-plane currently uses `@v4` tags.

## 3. infra-plane current state (working tree)

### 3.1 Present

- Top level: `AGENTS.md`, `README.md` (already core-styled), `CHANGELOG.md`, `CODE_OF_CONDUCT.md`, `CONTRIBUTING.md`, `LICENSE` (GPLv2), `NOTICE`, `RELEASING.md`, `SECURITY.md`, `STYLE_GUIDE.md`, `.gitignore` (has `plan/`, `*.env`, `!*.env.example`; NO `node_modules/`/`__pycache__/`)
- `docs/README.md` — thin index pointing only to `2.0.0/`; **no evergreen dirs, no DOCUMENTATION_STANDARDS.md, no Last verified footers, no mermaid**
- `docs/2.0.0/` — live tree (NOT frozen): `README.md`, `getting-started.md`, `migration.md`, `known-issues.md`, `platform-support.md`, `arguments/` with per-var pages in groups `collections/`, `core/` (pointer README only), `infra-plane/`, `mongodb/`, `secrets/`
- `expl/README.md` (5-line stub) + `expl/environment/infra-plane-performance.env.example` only
- `docker/README.md` — stub: real image assets live in separate `docker-images` repo
- `.github/` — `workflows/ci.yml` (single `verify` job, `@v4` unpinned actions, no docs job, no vuln scan), issue templates, PR template, dependabot
- `infra-plane/` Maven module: Spring Boot service; packages `builders/env/modules`, `commands/{entities/{list,purge,reload},main}`, `controllers`, `loaders/{env,remote}`, `main`, `modules`, `models`, `repositories/{implementations,interfaces}`, `security`, `services`, `setters`, `tools{/saved_entities}`; several test classes
- No `tools/`, no evergreen docs, no `docs/2.0.0/{usage,components,architecture,conventions}` yet — README.md already links to `docs/2.0.0/usage/rest-api.md` and `docs/2.0.0/components/README.md` → **dead links until W4 doc steps land**

### 3.2 infra-plane's own security/model surface needing analogous docs

- `security/SecurityController.java` — static authz facade: `isServiceAuthorized`, `hasPermittionForActionInCollection(id, authHashKey, dataBase, collection, Permissions_Model.{READ,WRITE,DELETE})`, `hasAccessForConfig/ServiceReport`, `isAuthorizedTokenUsage` (token→allowed-services→allowed-endpoints), `approve*OwnerShip`; `security/ValidateAction.java` — permission validators
- `models/` — `service/{Service,Collection,DataBase,Permissions,Report}_Model`, `config/Config_Model`, `token/{Token,AllowedEndPoints}_Model`, `service_report/ServiceReport_Model` — Mongo document schemas, undocumented
- `tools/AuthHashSupport`, `QuickEntitiesAccess` — auth-hash handling + cached entity access (`Saved*` stores bounded by `INFRA_PLANE_SAVED_ENTITIES_*`)
- `Universal_Controller` carries a "TEMPORARILY NO SECURE LAYERS" marker — must be documented in a security page
- No `notes/` dir — model docs should live under evergreen docs

## 4. GAP TABLE

| Core element | infra-plane equivalent? | What exists | What's missing | Recommended action |
|---|---|---|---|---|
| README.md style | yes | Already matches core's structure | Dead links to not-yet-written docs pages | keep; resolve as parity pages land |
| SECURITY.md, CONTRIBUTING.md, CODE_OF_CONDUCT.md, NOTICE, RELEASING.md, CHANGELOG.md, STYLE_GUIDE.md, AGENTS.md | yes | — | — | keep/adapt |
| `docs/README.md` evergreen+frozen index model | partial | thin index, 2.0.0-only | evergreen split decision | create-new: decide layout (see §6.2) |
| `docs/DOCUMENTATION_STANDARDS.md` | no | — | standards doc + footer convention | copy-adapt |
| `docs/templates/subsystem-page.md` | no | — | page skeleton | copy-adapt |
| `docs/MIGRATION_MAP.md` | no | — | — | needed only if restructuring docs/2.0.0 → evergreen |
| `docs/architecture/` (+mermaid) | no | — | module-orientation analogue for L2-over-core boot, Spring wiring, Mongo access | create-new w/ mermaid |
| `docs/api/` | no | — | infra-plane's "API" = REST endpoints + repository/service interfaces | create-new |
| `docs/guides/` | partial | getting-started/migration at 2.0.0 root | integration guides, configuration guide | copy-adapt structure |
| `docs/operations/` | partial | known-issues/platform-support | terminal/$-command page | copy-adapt structure |
| `docs/testing/` + guarantees-registry | no | few test classes | whole dir | create-new |
| `docs/reference/` per-var pages | exists-as-`arguments/` | per-var pages for infra-plane vars | evergreen placement if adopting evergreen split | keep convention |
| `docs/development/` | no | — | onboarding/versioning/maintenance | copy-adapt |
| `docs/core/` deep-dives → infra-plane analogues | no | — | service architecture, data models, granular access/security model, secrets handling, saved-entities caches | create-new — highest-value gap (mirrors core's module-security/module-registry/dependency-graphs) |
| Mermaid "graphs" | no | 0 mermaid blocks | boot sequence, request→authz→repo flow, entity relations | create embedded mermaid |
| `tools/docs/` gate suite | no | — | all files + `.markdownlint-cli2.jsonc` + gitignore entries + `docs` CI job | copy-adapt; requires `Last verified` footers on live docs pages first |
| CI `docs` job | no | — | job + `npm ci --prefix tools/docs` | copy-adapt after tools/docs lands |
| CI `vulnerability-scan` job | no | — | Trivy job + schedule + pinned-SHA actions | copy-adapt; check pom for `security-scan` profile first |
| `docker/java-21/` template | no | docker/README.md stub | compose template + env example sets | copy-adapt: infra-plane IS the deployable app — fits better here; env groups for MONGO_DB_*/collections/INFRA_PLANE_* |
| `expl/environment/*.env.example` | partial | 1 file | scenario coverage: minimal-mongo, mongo-auth, vault-secrets, file-logging | create-new per core convention |
| `expl/docker/` expectations doc | no | — | — | create-new once docker/java-21 exists |
| `expl/vault/` | no | — | ADDITIONAL_VAULT secret JSON shape + expectations | create-new |
| `expl/downstream/` | n/a-ish | — | REST/SDK client examples | create-new adapted or skip (SDK repo may own it) |
| `expl/consumer-maven/` | no | — | compilable consumer proof | optional; infra-plane is a service — docker smoke may replace it |
| `.markdownlint-cli2.jsonc` | no | — | config | copy-adapt |
| `.github` templates + dependabot | yes | — | — | skip |
| Action SHA pinning | no | `@v4` tags | pinned SHAs | optional-hardening |
| `japicmp-baseline.sh`, jcstress | n/a | — | — | skip — app, not library |
| `orch/` mailbox | absent | — | — | skip — local state, never committed |

## 5. Core-specific — do NOT copy

- `core/` module internals, `japicmp-baseline.sh`, JMH/jcstress suites, `docs/api/spi/`, universal-registry/token-infra page content (adapt concept, not text — infra-plane's authz is service-level, not module-registry tokens)
- `orch/` — local mailbox
- Frozen/evergreen semantics of core's `docs/2.0.0/` must not be conflated with infra-plane's live `docs/2.0.0/`
- Maven-Central/coordinate text specific to core

## 6. Contradictions, risks, open questions

1. **Dead README links now**: README.md references `docs/2.0.0/usage/rest-api.md` and `docs/2.0.0/components/README.md` that do not exist — WIP pages (doc-04a/doc-05 in flight) or stale links.
2. **Evergreen-vs-frozen ambiguity**: core's model treats `docs/<digit>*/` as frozen/exempt. infra-plane's live `docs/2.0.0/` would auto-become footer-exempt if the gate is copied verbatim. DECISION NEEDED at planning: adopt full evergreen layout now (move live content out of 2.0.0, keep 2.0.0 as frozen-at-release archive) vs keep 2.0.0 live.
3. **`orch/` committed status in core**: present in working tree, not in `.gitignore`, doc gates exclude it — verify `git ls-files orch` before assuming; treat as local-only regardless.
4. **License**: user approved Apache-2.0 switch — copied core doc text must be re-worded where it states license facts.
5. **OWASP lane**: needs `security-scan` Maven profile + `NVD_API_KEY` secret; check infra-plane pom before copying that lane.
6. **tools/docs adaptation cost**: `npm ci` (mermaid-cli+puppeteer), `Last verified` footers on all live docs pages, markdownlint cleanup of existing corpus.

## 7. Sources inspected

- core: `README.md`, `SECURITY.md`, `RELEASING.md`, `CHANGELOG.md`, `.gitignore`, `.markdownlint-cli2.jsonc`, `.github/workflows/ci.yml`, `docs/README.md`, `docs/DOCUMENTATION_STANDARDS.md`, `docs/MIGRATION_MAP.md`, `docs/core/module-security.md`, `expl/README.md`, `docker/java-21/docker-compose.yml`, `tools/docs/*`, full `docs/`, `expl/`, `docker/`, `tools/docs/` listings
- infra-plane: `README.md`, `docs/README.md`, `docs/2.0.0/README.md`, `docs/2.0.0/arguments/README.md`, `docker/README.md`, `expl/README.md`, `.github/workflows/ci.yml`, `.gitignore`, `security/SecurityController.java`, full `infra-plane/src/` listing, `hasPermittionForActionInCollection` call sites, `Last verified`/mermaid greps (0 hits)
