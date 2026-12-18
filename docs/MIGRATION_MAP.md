# Documentation Migration Map

Two migration records live here:

1. the `docs/1.5.1` → `docs/2.0.0` content migration (release-line move), and
2. the adoption of the evergreen + version-scoped documentation layout
   (core-2.0-release plan, section 04 — docs-06 and follow-up steps).

This file is the authoritative status record for both.

## 1. `docs/1.5.1` → `docs/2.0.0` migration (2026-12)

The 1.5.x documentation tree was folded into `docs/2.0.0/` when the service
line moved to `2.0.0-beta-01-SNAPSHOT`. Operator-facing breaking changes are
documented in [2.0.0/migration.md](2.0.0/migration.md); this section records
only where the pages went.

| Source (`docs/1.5.1/`) | Target (`docs/2.0.0/`) | Notes |
|---|---|---|
| `arguments/README.md` | `arguments/README.md` | moved (`git mv`, history preserved) and rewritten as the boot-contract index for the new variable families |
| `arguments/infra-plane/INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS.md` | `arguments/infra-plane/INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS.md` | moved (`git mv`) |
| `arguments/infra-plane/INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE.md` | `arguments/infra-plane/INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE.md` | moved (`git mv`) |
| `arguments/infra-plane/INFRA_PLANE_UNIVERSAL_BATCH_SIZE.md` | `arguments/infra-plane/INFRA_PLANE_UNIVERSAL_BATCH_SIZE.md` | moved (`git mv`) |
| — (new) | `README.md` | version-scoped tree index: what the service is/is not, quick start, documentation map |
| — (new) | `getting-started.md` | build → configure → run → smoke-test walkthrough |
| — (new) | `migration.md` | operator-facing `1.5.x` → `2.0.0` breaking changes (core env renames, REST `.../fetch-all` removal, file-logging layout, commands) |
| — (new) | `known-issues.md` | remaining limitations and compatibility constraints |
| — (new) | `platform-support.md` | verified platforms, terminal and file-logging caveats |
| — (new) | `arguments/{mongodb,collections,secrets,core}/` | per-variable pages for the `MONGO_DB_*`, collection-name, `ADDITIONAL_VAULT_*`/Mongo-auth-secret, and core-owned pointer families |
| `docs/1.5.1/` (remainder) | removed | directory deleted once emptied |
| `docs/README.md` | `docs/README.md` | rewritten as the index pointing into `2.0.0/` |

## 2. Evergreen + version-scoped layout adoption (docs-06, 2026-12-18)

Adopts the core documentation model: evergreen purpose-based directories for
the current development line plus the `docs/2.0.0/` version-scoped tree. See
[DOCUMENTATION_STANDARDS.md](DOCUMENTATION_STANDARDS.md) for the binding rules
and [README.md](README.md) for the directory index.

### Landed in docs-06

| File / directory | Status |
|---|---|
| `DOCUMENTATION_STANDARDS.md` | landed — copy-adapted from core for infra-plane (source packages, `ProcessingResult` semantics, mermaid rule, `Last verified` footer) |
| `templates/subsystem-page.md` | landed — copy-adapted page skeleton |
| `README.md` (index) | rewritten — evergreen + versioned index with per-directory status table and reading order |
| `architecture/` | landed — index + module-orientation, boot-sequence, request-flow, saved-entities (docs-07) |
| `api/{interfaces,components}/` | landed — endpoint reference (docs-09a) + repository/service contracts and component pages (docs-09b) |
| `service/` | landed — data-models (docs-08a), security-model/secrets-management/module-security (docs-08b), saved-entities (docs-08c) |
| `guides/` | landed — getting-started, configuration, integration/{sdk-consumer,docker} (docs-10a); `examples/` still skeleton (unowned) |
| `operations/` | landed — terminal, known-issues, platform-support (docs-10a); `examples/` still skeleton (unowned) |
| `reference/{configuration,conventions}/` | landed — consolidated env-var reference + conventions pages (docs-11) |
| `testing/` | landed — README + `guarantees-registry.md` (docs-10b) |
| `development/` | landed — onboarding, versioning, maintenance (docs-10b) |
| `.markdownlint-cli2.jsonc` | landed at repository root — markdownlint config with `docs/2.0.0/**` treated as version-scoped/frozen-style and `docs/templates/**` exempt |
| `MIGRATION_MAP.md` | this file |

### Page migrations into evergreen homes — status

All owned rows have landed. The `2.0.0/` pages were **retained as
version-scoped records** (not moved): evergreen equivalents now exist and the
`2.0.0/` pages carry pointers where a canonical evergreen page supersedes them
(docs-10b reconciliation added `2.0.0/usage/` + `2.0.0/components/` indexes that
point at the evergreen contract pages). `guides/examples/` and
`operations/examples/` remain skeleton indexes — no step owns example pages
yet.

| Source | Evergreen target | Owning step | Status |
|---|---|---|---|
| `2.0.0/known-issues.md`, `2.0.0/platform-support.md` | `operations/` | docs-10a | landed — version-scoped pages retained + reconciled (docs-10b) |
| `2.0.0/getting-started.md`, `2.0.0/migration.md` | `guides/` (retained as version-scoped records with evergreen pointers) | docs-10a | landed — retained + reconciled (docs-10b) |
| `2.0.0/arguments/` per-variable pages | `reference/configuration/` consolidated reference | docs-11 | landed — consolidated reference + `2.0.0/usage/` + `2.0.0/components/` indexes (docs-10b) |
| — (new content) | `architecture/` module-orientation + request-flow + saved-entities diagrams | docs-07 | landed |
| — (new content) | `api/` REST endpoint reference + repository/service contracts | docs-09a/b | landed |
| — (new content) | service data models, security model, secrets flow, saved-entities caches | docs-08a/b/c | landed |
| — (new content) | `testing/` suite docs + guarantees registry | docs-10b | landed |
| — (new content) | `development/` onboarding/versioning/maintenance | docs-10b | landed |

## Versioning rule (recorded)

- `docs/2.0.0/` remains the version-scoped tree for the 2.0.0 line while
  evergreen pages are authored. Evergreen pages carry the
  `**Last verified:** 2.0.0-beta-01 — <date>` footer; `docs/2.0.0/` pages are
  exempt.
- When an evergreen page supersedes a `docs/2.0.0/` page, the version-scoped
  page is either kept as that line's record or reduced to a pointer — inbound
  links are repointed and no "deprecated" stubs are left inside `docs/`.
- This map is updated as each owning step lands; it is retained as the
  migration status record.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-18
