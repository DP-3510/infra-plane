# Section 05 — expl/, docker/, remaining steps (amendment 2026-12-18)

Basis: `research/repo-parity-map.md` §2.4/2.5/2.6. User mandate: repo organized as
core's — same expl/docker layout.

## expl-02 — expl/ parity (supersedes old expl-01)

- Rewrite `expl/README.md` as operator index mirroring core's expl/README.md
  structure (artifact categories, per-dir purpose, "intentionally not present"
  section adapted: no remote-config/report, no DB beyond Mongo, no module-registry
  for a service).
- `expl/environment/` scenario templates (adapted to infra-plane vars):
  - `minimal-mongo.env.example` — MONGO_DB_USE=true, no auth, defaults.
  - `mongo-auth.env.example` — MONGO_DB_AUTH + MONGO_DB_AUTH_* secrets.
  - `vault-secrets.env.example` — ADDITIONAL_VAULT_SECRET_* + vault URL vars.
  - `file-logging.env.example` — FILE_LOGGING_* incl. core-events.
  - keep existing `infra-plane-performance.env.example`; add
    `execution-module.env.example` once feat-02 lands (EXECUTION_MODULE_*) —
    unconditional after feat-02b, matching docker-02's env set.
- `expl/vault/` — `network-secret.example.json` (KV-v2 shape adapted to
  ADDITIONAL_VAULT payload) + `vault-expectations.md`.
- `expl/docker/java-21-template-expectations.md` — companion to docker-02.
- `expl/downstream/` — REST client examples adapted: `rest-api.example.http` or
  curl sequence + `integration-expectations.md` (SDK repo owns Maven consumer;
  infra-plane is the server — document that boundary, don't duplicate SDK examples).
- `expl/consumer-maven/` — SKIP with documented reason (service, not library;
  consumer proof lives in SDK repo) — record in expl/README.md.
- Acceptance: every example file parses as env/json; README index complete;
  no fabricated vars (each var verified against builders/core docs).

## docker-02 — docker/java-21 for infra-plane (supersedes old docker-01)

- Create `docker/java-21/` adapted from core template BUT for the deployable app:
  - `docker-compose.yml` — eclipse-temurin:21-jdk (or JRE), env_file list, uid/gid,
    tty, volume/ports/network placeholders; command runs infra-plane fat jar.
  - `.env.example` + env group files mirroring var families:
    `infra-plane-env/{main,mongodb,collections,secrets,vault,infra-plane,
    file-logging,execution,perf}.env.example`.
- `docker/README.md` — replace stub: explain template vs real images in
  `docker-images` repo (keep that boundary note).
- Acceptance: compose file valid (`docker compose config` if docker available,
  else YAML lint); every env var in examples exists in code/core docs.

## Remaining old-step dispositions

- `doc-02`, `doc-03` — IMPLEMENTED on disk, pending re-review → run reviews now.
  Re-review scope EXTENDED: `docs/2.0.0/arguments/core/README.md` must be refreshed
  against core @646502d (add `ROOT_PROTECTION_*`, `HTTP_REQUESTS_RETRY_*`,
  fallback/body-reader env families) and its stale `GPLv2` claim fixed (absorbs
  lic-01 item 6).
- `doc-04a` (usage/rest-api.md), `doc-04b` (usage/integration/conventions/
  architecture), `doc-05` (components) — SUPERSEDED by docs-07/08/09/10: their
  content moves to evergreen `docs/api`, `docs/architecture`, `docs/service`;
  docs/2.0.0 keeps only version-scoped pages (arguments/, getting-started,
  migration, known-issues, platform-support). Any half-written files from the
  crashed implementers are reviewed and either completed in place or folded into
  the evergreen pages — implementer decides per file, recorded in STATUS.
- `expl-01`, `docker-01` (old) — SUPERSEDED by expl-02/docker-02.
- `verify-01` — DONE. `verify-02` — full `mvn clean verify` + docs gate +
  boot smoke (`spring-boot:run` with minimal env; OQ-2 MONGO_DB_USE=false check)
  + link/var-name cross-check across docs.
- `pub-01` — grouped local commits on `dev` (implementation / refactor / tests /
  docs / expl+docker+ci / license), each commit compiling; NO push.

## Commit grouping preview (pub-01)

1. rb-16 core re-sync (+ feat-01..05 if landed before docs) — "Migrated to core
   2.0.0-beta-01 latest (interfaces split, execution engine, network client)."
2. feat-* feature adoption commits (grouped: network, execution, security/logging,
   jcstress).
3. lic-01 — "Relicensed to Apache License 2.0."
4. docs-06..11 + tools-01 — docs parity (may split: standards/structure,
   content pages, tools gate).
5. ci-01 — CI parity.
6. expl-02 + docker-02 — examples/deployment.
7. verify-02 evidence noted in final report.

---

## Revision r1 (post-critic r1)

### verify-02 schema override (F3)

The section-02 verify-02 schema is stale (depends_on superseded doc-04a/04b/05,
expl-01, docker-01). Amendment controls — verify-02 depends_on:
core-01, rb-16a, rb-16b, feat-01, feat-02a, feat-02b, feat-02c, feat-03, feat-04,
feat-05, lic-01, doc-02, doc-03 (approved), docs-06, tools-01, docs-07,
docs-08a, docs-08b, docs-08c, docs-09a, docs-09b, docs-10a, docs-10b, docs-11,
ci-01, expl-02, docker-02. Gates:
1. `mvn -B -ntp -f infra-plane/pom.xml clean verify` → BUILD SUCCESS, all tests.
2. `bash tools/docs/check-docs.sh` → green (markdownlint + links + mermaid + freshness).
3. `docker compose -f docker/java-21/docker-compose.yml config` → valid (docker
   v29.8.1 + compose v5.5.1 confirmed present).
4. Boot smoke: `mvn -B -ntp -f infra-plane/pom.xml spring-boot:run` with minimal env
   (OQ-2: `MONGO_DB_USE=false` path) — reaches "started" or documented failure.
5. Docs link/var-name cross-check across all docs trees.

### expl-02/docker-02 alignment

- env example files exist in BOTH expl/environment/ and docker/java-21/*-env/ where
  the var family is real (no conditional-vs-unconditional mismatch): every var in
  every example verified against a `Parse.toX`/core-docs source.

### pub-01 grouping (final)

1. core-01 is build-only (no commit). First commit: rb-16a+rb-16b core re-sync.
2. feat-01..05 grouped: network-client, execution-engine, module-security+logging,
   jcstress (each compiling).
3. lic-01 — Apache-2.0.
4. docs-06+tools-01, docs-07, docs-08a/b/c, docs-09a/b, docs-10a/b, docs-11
   (docs grouped: structure+gate, architecture, models/security, api, guides/ops,
   dev/test/reference).
5. ci-01.
6. expl-02 + docker-02.
7. verify-02 evidence in final report; doc-02/03 review verdicts referenced.
Each commit left compiling; `plan/` never committed.
