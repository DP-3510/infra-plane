# Section 04 — Docs parity with core (amendment 2026-12-18)

Basis: `research/repo-parity-map.md`. User mandate: "organize infra-plane's repo as
core's, the same docs, graphs, about security, its models, granular access".

## Layout decision (recorded)

- `docs/2.0.0/` stays as infra-plane's **version-scoped tree** (arguments/components/
  getting-started/migration/known-issues/platform-support) — physically parallel to
  core's `docs/2.0.0/` snapshot role. The freshness gate exempts `docs/\d*/` so these
  pages need no `Last verified` footers.
- NEW **evergreen** dirs mirror core: `docs/{architecture,api,guides,operations,
  reference,testing,development,templates}/` + root `DOCUMENTATION_STANDARDS.md`,
  `MIGRATION_MAP.md` (records this docs restructuring), `README.md` index rewrite.
- Evergreen pages carry `**Last verified:** 2.0.0-beta-01 — <date>` footers.
- All diagrams = embedded ```mermaid blocks (core convention; no .mmd files).
- Content must describe ACTUAL landed code (docs-sync invariant); every page verified
  against source at acceptance.

## docs-06 — Standards, templates, index skeleton

- Copy-adapt `docs/DOCUMENTATION_STANDARDS.md` (Apache→n/a, core→infra-plane refs,
  ProcessingResult semantics, source-package links, mermaid rule, footer rule).
- Copy-adapt `docs/templates/subsystem-page.md`.
- Rewrite `docs/README.md` as evergreen+versioned index (per-dir audience/content/
  status table + reading order, mirroring core's).
- `docs/MIGRATION_MAP.md` — map old docs/1.5.1→2.0.0 and this evergreen adoption.
- Create dir skeletons with README indexes: architecture, api/{interfaces,components},
  guides/{integration,examples}, operations/examples, reference/{configuration,
  conventions}, testing, development.
- `.markdownlint-cli2.jsonc` — copy-adapt core's (overrides for docs/2.0.0 frozen-style
  tree + templates).
- Acceptance: skeleton builds; markdownlint config parses; every created page has
  footer where evergreen.

## docs-07 — Architecture pages (the "graphs")

- `docs/architecture/README.md` + `module-orientation.md` analogue:
  - L2-over-core boot sequence (CoreBootstrapModule → L2AppStarterImpl → Spring
    context → loaders → setters) — mermaid sequence/flow.
  - Package/module map of infra-plane's own modules (mirroring core's
    module-orientation style).
  - Request flow: HTTP → Controller → Service → SecurityController authz →
    Repository → MongoDB — mermaid.
  - Saved-entities cache flow (Saved* bounded stores, TTL/size eviction) — mermaid.
- `docs/architecture/module-dependency-graphs.md` analogue if warranted.
- Acceptance: mermaid blocks render (check-mermaid.mjs later); claims verified
  against `main/`, `controllers/`, `services/`, `repositories/`, `tools/saved_entities/`.

## docs-08 — Models + granular access + security (highest-value content)

- `docs/core/` analogue → `docs/service/` (or `docs/infra-plane/`):
  - `data-models.md` — all Mongo document schemas: Service, Collection, DataBase,
    Permissions, Report, Config, Token, AllowedEndPoints, ServiceReport models;
    field tables verified against `models/**`.
  - `security-model.md` — granular access: `SecurityController` facade,
    `hasPermittionForActionInCollection` READ/WRITE/DELETE per collection,
    `ValidateAction` validators, token→allowed-services→allowed-endpoints chain,
    ownership approval flows, `Universal_Controller` "TEMPORARILY NO SECURE LAYERS"
    caveat (prominent warning), auth-hash handling (`AuthHashSupport`, char[]
    secrets, constant-time compare), vault/`ADDITIONAL_VAULT_*` secrets path.
  - `secrets-management.md` — infra-plane secret flow end-to-end.
  - `saved-entities.md` — bounded caches, `INFRA_PLANE_SAVED_ENTITIES_*` knobs,
    reload/purge commands.
  - `module-security.md` — LxModuleSecInt boundary vs HTTP authz (feat-03 output).
- Acceptance: every claim cites real class/field; permission matrix matches
  `Permissions_Model` + `ValidateAction`; caveat documented.

## docs-09 — API reference (absorbs old doc-04a)

- `docs/api/` — REST endpoint reference: every controller endpoint (method, path,
  headers incl. auth headers, request/response shapes, permission required,
  error statuses) verified against `controllers/**`; repository/service interface
  pages under `api/components/` or `api/interfaces/` adapted to infra-plane's
  `repositories/interfaces` + `services`.
- `docs/2.0.0/usage/rest-api.md` (old doc-04a scope) either lands as pointer to
  evergreen api/ or is written here — pick one canonical location, no duplication.
- Acceptance: endpoint table complete vs `@*Mapping` grep; auth headers documented.

## docs-10 — Guides, operations, development, testing (absorbs old doc-04b/doc-05 scope)

- `docs/guides/` — getting-started (run locally), configuration (env var families),
  integration/ (SDK consumer, docker), migration (1.5.1→2.0.0 already exists at
  docs/2.0.0/migration.md — link, don't duplicate).
- `docs/operations/` — terminal/`$`-commands page (all registered commands incl.
  new core built-ins available: `$ env*`, `$ rb-*`, `$ exe-*`, `$ log-*`, `$ sec-stats`,
  `$ prf-stats`), known-issues, platform-support (promote from docs/2.0.0 or link).
- `docs/development/` — onboarding, versioning, maintenance (footer process owner).
- `docs/testing/` — README + `guarantees-registry.md` (Status-enum table of what
  tests guarantee: authz denials, bounding, batching, char[] secret hygiene,
  concurrency scenarios).
- `docs/2.0.0/{usage,integration,conventions,components,architecture}` remainder —
  either written under evergreen homes or left as version-scoped pages; NO dead
  README links at end state.
- Acceptance: all README links resolve; check-links clean; claims verified.

## docs-11 — Reference + conventions

- `docs/reference/configuration/` — consolidated env-var reference for
  infra-plane-owned vars (MONGO_DB_*, collections, INFRA_PLANE_*,
  ADDITIONAL_VAULT_*) + pointer tables to core var groups now in effect
  (PERF_*, EXECUTION_MODULE_*, FILE_LOGGING_*, ROOT_PROTECTION_*, HTTP_*,
  DEBUGGING_MODULE_CORE_*) — generated/verified against core docs + builders.
- `docs/reference/conventions/` — command-naming, result-statuses,
  coding-style-pointer adapted from core.
- Acceptance: every var has default + source citation; counts match builders.

## tools-01 — Doc-quality gate suite

- Copy-adapt `tools/docs/` (check-docs.sh, check-links.py, check-freshness.py,
  check-mermaid.mjs, list-md-files.sh, package.json/lock, puppeteer-config,
  README) — paths are repo-relative; adapt REGISTRY_FILE path to
  `docs/testing/guarantees-registry.md`; frozen-exemption regex already covers
  `docs/2.0.0/`.
- `.gitignore` += `node_modules/`, `__pycache__/`.
- `.github/workflows/ci.yml` += `docs` job (`npm ci --prefix tools/docs` +
  `bash tools/docs/check-docs.sh`) — folded into ci-01 below; tools-01 only lands
  the tooling + local green run.
- Acceptance: `bash tools/docs/check-docs.sh` green locally (npm ci done);
  freshness footers enforced on evergreen pages.
- touches: `tools/**`, `.gitignore`, `docs/**` footer fixes as needed.

## ci-01 — CI parity

- Add `docs` job (from tools-01), `vulnerability-scan` job (Trivy fs, weekly cron +
  dispatch, `ignore-unfixed`, report-only on PR) adapted from core ci.yml.
- Check `infra-plane/pom.xml` for `security-scan` profile; add OWASP lane ONLY if
  profile exists or is cheap to add — else ship Trivy-only and document.
- Pin GitHub Actions to commit SHAs (core convention) — apply to all actions in ci.yml.
- Keep `verify` job as-is (already runs `mvn -f infra-plane/pom.xml clean verify`).
- Acceptance: ci.yml valid YAML; jobs mirror core structure; docs gate blocking.
- touches: `.github/workflows/ci.yml`, possibly `infra-plane/pom.xml`.

---

## Revision r1 (post-critic r1 — sizing + verification findings resolved)

### Ordering fix

- tools-01 moves to IMMEDIATELY after docs-06 (was after docs-11) so check-links/
  markdownlint/freshness gates are available for all later doc steps. Wave N4 order:
  doc-02/03 re-review → docs-06 → tools-01 → docs-07 → docs-08a/b/c →
  docs-09a/b → docs-10a/b → docs-11.

### docs-08 SPLIT

- **docs-08a — data-models.md**: all Mongo schemas (Service, Collection, DataBase,
  Permissions, Report, Config, Token, AllowedEndPoints, ServiceReport) — field
  tables verified against `models/**`.
- **docs-08b — security-model.md + secrets**: granular access (SecurityController,
  hasPermittionForActionInCollection READ/WRITE/DELETE, ValidateAction, token→
  allowed-services→allowed-endpoints, ownership approval, Universal_Controller
  "TEMPORARILY NO SECURE LAYERS" warning), auth-hash/char[] handling, vault
  ADDITIONAL_VAULT_* path, module-security boundary (feat-03 output).
- **docs-08c — saved-entities.md**: bounded caches, INFRA_PLANE_SAVED_ENTITIES_*,
  reload/purge commands (post feat-02 execution-engine reality).

### docs-09 SPLIT

- **docs-09a — REST endpoint reference**: all ~43 `@*Mapping` endpoints across 6
  controllers (method, path, headers, request/response, required permission, error
  statuses) — enumerated by grep, table verified against controllers.
- **docs-09b — api interfaces/components**: repository interfaces + service
  contracts pages adapted to infra-plane's `repositories/interfaces`, `services`.

### docs-10 SPLIT

- **docs-10a — guides + operations**: getting-started, configuration, integration
  (SDK consumer + docker), terminal/`$`-commands page (incl. new core built-ins:
  `$ env*`, `$ rb-*`, `$ exe-*`, `$ log-*`, `$ sec-stats`, `$ prf-stats`), known-issues,
  platform-support.
- **docs-10b — development + testing + reconciliation**: onboarding, versioning,
  maintenance; testing/README + guarantees-registry.md; resolve docs/2.0.0 dead-link
  reconciliation (no dangling README links at end state).

### Tightened acceptances (all doc steps)

- Every page: `**Last verified:** 2.0.0-beta-01 — <date>` footer (evergreen only).
- Reviewer spot-check: ≥5 random factual claims per page re-verified against source
  (record which claims in review file).
- `bash tools/docs/check-docs.sh` green after each docs wave (links + mermaid +
  freshness + markdownlint).
- docs-11 env reference: every var cross-checked against builder `Parse.toX` call
  sites AND core docs var pages; counts stated.

### ci-01 tightened

- YAML validity: `python3 -c "import yaml,sys; yaml.safe_load(open('.github/workflows/ci.yml'))"`.
- Trivy-only vuln-scan confirmed (no `security-scan` profile in infra-plane pom —
  OWASP lane explicitly out of scope, documented in ci.yml comment).
- Action SHA pinning: all `uses:` pinned to commit SHAs like core ci.yml.
