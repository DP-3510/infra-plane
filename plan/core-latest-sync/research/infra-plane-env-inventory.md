# Infra-plane env-var / preset inventory for core-latest-sync

(Researcher deliverable, persisted by orchestrator.)

## 1. Authoritative core var list

152 core vars (core `docs/reference/configuration/README.md:156-184`):
Phase-1 (105) = `MAIN_MODULE_*` 6, `CORE_DEFAULT_PRESET_FALLBACK` 1,
`DEBUGGING_MODULE_*` 10, `FILE_LOGGING_*` 18, `PERFORMANCE_MODULE_*` 3,
`PERF_*` 36, `EXECUTION_MODULE_*` 16, `ROOT_PROTECTION_*` 3,
`SECURITY_*` 3, `TERMINAL_PROGRESS_*` 9. Phase-2 (43) = Network/SSL 11,
`VAULT_*` 5, HTTP clients 27. Core secrets 4 (`KEY_STORE_PWD`,
`TRUST_STORE_PWD`, `NTW_VAULT_SECRET_*`).

Infra-plane parses only its own 17 vars (MongoDB connection 4, collections
5, secrets 5, `INFRA_PLANE_*` 3) — verified at `MongoDBModule_EnvLoader`,
`MongoDBSecrets_EnvLoader`, `AdditionalVaultSecrets_EnvLoader`,
`InfraPlanePerformanceModuleBuilder`. **No infra-plane code reads core
env vars directly.**

## 2. Category A — `docker/env-presets/` (9 presets × 9 files = 81 + README)

Identical 9-file layout matching `docker/java-21/docker-compose.yml`
env_file entries: `main.env`, `mongodb.env`, `collections.env`,
`secrets.env`, `vault.env`, `infra-plane.env`, `file-logging.env`,
`execution.env`, `perf.env`. No `.md` siblings.

- `main.env` — `MAIN_MODULE_{IS_CUSTOM,CORE_AUTO_START,APP_NAME,
  IS_APP_ACTIVE,APP_PORT,FAILSAFE_MODE,NEVER_TERMINATE_MODE}`,
  `CORE_DEFAULT_PRESET_FALLBACK`, `SERVER_PORT`, `SECURITY_MODULE_IS_CUSTOM`,
  `SECURITY_TOKEN_*`. **All 9 presets already carry the 3 survivable vars**
  (FAILSAFE=true, NEVER_TERMINATE=false, PRESET_FALLBACK=false); `secured/`
  adds `ROOT_PROTECTION_*` + commented SSL/TLS block.
- `file-logging.env` — `FILE_LOGGING_*` (≤18); `debugging/` only also
  `DEBUGGING_MODULE_*` (10) + `TERMINAL_PROGRESS_*` (9).
- `perf.env` — `PERF_MODULE_IS_CUSTOM`, `PERFORMANCE_MODULE_IS_CUSTOM`,
  ~30 `PERF_*` knobs, `PERFORMANCE_MODULE_STATS_*` in most.
- `execution.env` — `EXECUTION_MODULE_*` (≤16).
- `vault.env` — `VAULT_*` (5); Clients block (`CLIENTS_MODULE_IS_CUSTOM`,
  `BUILD_*_HTTP_CLIENT`, `*_HTTP_CLIENT_*`, `HTTP_REQUESTS_TIME_OUT_MS`)
  in `vault/`, `dev-trust-all/`, `secured/` only.
- `dev-trust-all/vault.env:20-22` — SEC-001 double opt-in +
  `FALLBACK_ENABLED` already covered; `vault/`/`secured/` disable it
  explicitly.
- `secrets.env` — app secrets only; `secured/secrets.env:10` commented
  `# KEY_STORE_PWD=`.

## 3. Category B — `docker/{development,production-balanced,
production-memory-bound}/` (3 deployment presets)

Each: `docker-compose.yml` + `.env`/`.env.md`, `core-env/` (11 files +
`.md` siblings: main, debugging, network, clients, vault, secrets,
execution, performance, progress, root-protection, security), `app-env/`
(4 files + `.md`: mongodb, collections, secrets, infra-plane). Compose
references all 15 env files.

- `core-env/main.env` — 3 survivable vars present.
- `core-env/clients.env` — full 27-var HTTP-client family incl.
  trust-all triple-off.
- `core-env/network.env` — `MAIN_MODULE_APP_PORT`, `SSL_ENABLED`,
  `mTLS_ENABLED`, `TLS_VERSION`, `SSL_CONTEXT_NAME`, `KEY_STORE_*`,
  `TRUST_STORE_*`, `KEY_STORE_ALIAS`.
- `core-env/secrets.env` — `KEY_STORE_PWD`, `TRUST_STORE_PWD`, commented
  `NTW_VAULT_SECRET_*` + `INFR_VAULT_SECRET_*` (latter described as
  "ecosystem preset convention" parity — SDK/QRE-owned, not infra-plane's).

## 4. Category C — `docker/java-21/infra-plane-env/` (9 templates + 9 filled)

- `main.env.example:36-43` — commented survivable vars; filled sets all
  three `true` (`:29-41`).
- `file-logging.env.example` — 18 `FILE_LOGGING_*` + 9
  `TERMINAL_PROGRESS_*`; **no `DEBUGGING_MODULE_*`** in this family.
- `perf.env.example` — ~30 `PERF_*` + stats vars (pointer table says 36 —
  possible pre-existing drift, recount needed).
- `vault.env.example` — `VAULT_*` + commented HTTP blocks; **missing**
  `BUILD_*_HTTP_CLIENT`, per-client `*_HTTP_CLIENT_*` knobs,
  `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE` (filled adds some TLS_VERSION).
- Missing from the 9-file surface entirely: `DEBUGGING_MODULE_*`,
  `ROOT_PROTECTION_*`, `SSL_ENABLED`/`mTLS`/`KEY_STORE_*`/`TRUST_STORE_*`,
  `NETWORK_MODULE_IS_CUSTOM`, `BUILD_*_HTTP_CLIENT` detail, core secrets.
  `docker/README.md:70-74` explicitly defers those families to core's
  `docker/java-21/core-env/` examples — the 9-file layout is
  intentionally partial; per-module `core-env/` (Category B) is the
  ecosystem growth direction (QRE uses it everywhere).

## 5. Category D — `expl/environment/*.example` (6 files)

- `minimal-mongo.env.example` — `MAIN_MODULE_*` incl. survivable vars,
  `NETWORK_MODULE_IS_CUSTOM`, `SSL_ENABLED=false`, `DEBUGGING_MODULE_*`,
  `FILE_LOGGING_*`, mongo/collections.
- `mongo-auth.env.example`, `vault-secrets.env.example` — same + secrets;
  vault example has `BUILD_TRUST_EVERY_ONE_HTTP_CLIENT=false`/`OVERRIDE=
  false` + commented HTTP blocks.
- `file-logging.env.example` — `FILE_LOGGING_*` + `SECURITY_TOKEN_*` +
  `TERMINAL_PROGRESS_*` + 3 survivable vars.
- `execution-module.env.example` — all 16 `EXECUTION_MODULE_*`.
- `infra-plane-performance.env.example` — 3 own vars.
- Missing: `ROOT_PROTECTION_*`, `PERF_*` (no perf example), `BUILD_*`
  detail.

## 6. Category E — code touchpoints

- `Main.java` — 5 `ShutdownControllerModule.shutdown(1)` sites;
  suppression is core-internal (flags re-read by core) — **no code
  change needed** unless core API signatures changed (none observed).
- Zero infra-plane references to `TRUST_EVERY_ONE`, `MAIN_MODULE_*`,
  `CORE_DEFAULT_PRESET_FALLBACK`, `FILE_LOGGING_*` — all parsed inside
  core builders.
- `infra-plane/pom.xml` — single dep `io.github.dp-3510:core:
  2.0.0-beta-01-SNAPSHOT`; **no okhttp references**; spring-boot
  repackage bundles transitive deps automatically. New core ships
  okhttp compile-scope → lands for free; version string unchanged
  (still `-SNAPSHOT`), CI installs core `main` → picks up automatically.

## 7. Category F — docs inventory

- `docs/reference/configuration/README.md` — canonical pointer table,
  "152 variables" (`:160-184`); recount + footer bump each sync.
- `docs/2.0.0/arguments/core/README.md` — frozen pointer table.
- `docs/guides/configuration.md` — narrative counts (`:52-84`).
- `docs/2.0.0/getting-started.md:85-86,234` — FAILSAFE/NEVER_TERMINATE.
- `docs/architecture/boot-sequence.md:196-199` — shutdown suppression.
- `docs/2.0.0/migration.md:44`, `docs/service/secrets-management.md:52`,
  `docs/testing/guarantees-registry.md:39` (trust-all SEC-001),
  `docs/2.0.0/arguments/README.md:62` (NTW_VAULT scope),
  `CHANGELOG.md:61-65`.
- `docker/README.md`, `docker/env-presets/README.md`, per-preset READMEs,
  all `core-env/*.md` + `app-env/*.md` (~44 siblings), `expl/README.md`,
  `expl/docker/java-21-template-expectations.md`,
  `expl/vault/vault-expectations.md`.

## 8. Prior art / conventions

- `plan/core-resync-5` + `plan/docker-presets` exist in infra-plane
  (STATUS.md only — PLAN.md was likely not persisted or is on another
  state); resync-5 STATUS documents the exact delta format used before.
- QRE `plan/qre-core-2-port/` shows the v2 layout: PLAN.md, STATUS.md,
  research/, reviews/, sections/.
- **Preset divergence**: env-presets + java-21 = merged 9-file layout;
  docker/{dev,prod-*} = per-module 15-file layout. QRE uses per-module
  everywhere incl. `core-secrets.env`/`app-secrets.env` split +
  `INFR_VAULT_SECRET_*`. Per-module is the ecosystem direction.

## 9. Update map

| Surface | Action |
|---|---|
| 81 env-preset files | Add any NEW core vars to matching file; correct stale comments; verify dev-trust-all SEC-001 wording vs new OkHttp impl |
| `env-presets/README.md` | Preset table/semantics; "verified at core @hash" stamps |
| 3 deployment presets (~45 .env + ~45 .md + compose docs) | Per-module additions; `.md` rationale; INFR_VAULT parity notes |
| 18 java-21 `*.env.example`/`*.filled` | Add missing vars; update "verified at core@db1d491"-style stamps (`file-logging.env.example:2`, `docker/README.md:43`) |
| 6 `expl/environment/*.example` | Same |
| Docs Category F | Recount totals (152→verify unchanged), pointer paths, footers, CHANGELOG |
| `infra-plane/pom.xml` | Version already `2.0.0-beta-01-SNAPSHOT` — no bump; verify okhttp transitively present in built jar |
| `Main.java` | No change expected |

## 10. Open questions / risks

- `INFR_VAULT_SECRET_*` — still SDK/QRE-owned parity placeholder?
- Should new core vars expand the partial java-21 9-file surface or stay
  documented-only (docker/README defers to core-env)?
- `perf.env.example` ~30 vs documented 36 `PERF_*` — pre-existing drift?
- Trust-all docs must be updated: client now bypasses hostname
  verification too (was chain-only) — SEC-001 wording may need nuance.
