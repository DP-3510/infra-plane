# docker-presets — QRE-convention deployment presets for infra-plane

Branch: `dev` → push → green CI → merge `main` (user explicitly requested full cycle).

## Pre-work (done)

- `.gitignore` `*.env`/`*.env.*` was silently swallowing all preset `.env`/`.env.md`
  files — commits `196616d`/`4593ba8` contained ONLY READMEs; the 72 env files
  existed locally but were never pushed. Fixed: negations for `docker/env-presets/**`,
  `docker/production-*/**`, `docker/development/**`; committed as `4350270`.

## Convention source

`quant-research-engine` @ origin/main `docker/`: `docker/README.md` index +
`docker/production-{balanced,memory-bound,throughput}/` each with `.env`+`.env.md`,
`docker-compose.yml`+`docker-compose.md`, `README.md`, `core-env/*.env`+`*.md`
(one file per core module family, COMPLETE var surface), `add-env/*.env`+`*.md`.

## infra-plane env surface (must appear exactly once per preset)

Core-owned (149 vars, grouped like QRE):
- `core-env/main.env` — MAIN_MODULE_IS_CUSTOM/CORE_AUTO_START/IS_APP_ACTIVE/APP_NAME
- `core-env/debugging.env` — DEBUGGING_MODULE_* (10) + FILE_LOGGING_* (18)
- `core-env/network.env` — MAIN_MODULE_APP_PORT + NETWORK_MODULE_IS_CUSTOM + SSL_*/TLS/mTLS/KEY_STORE_*/TRUST_STORE_* (11 total)
- `core-env/clients.env` — CLIENTS_MODULE_IS_CUSTOM + HTTP client family (27)
- `core-env/vault.env` — VAULT_MODULE_IS_CUSTOM + VAULT_* (5)
- `core-env/secrets.env` — KEY_STORE_PWD/TRUST_STORE_PWD/NTW_VAULT_SECRET_* (4, REPLACE_ME)
- `core-env/execution.env` — EXECUTION_MODULE_* (16)
- `core-env/performance.env` — PERF_* (36) + PERFORMANCE_MODULE_* (3)
- `core-env/progress.env` — TERMINAL_PROGRESS_* (9)
- `core-env/root-protection.env` — ROOT_PROTECTION_* (3)
- `core-env/security.env` — SECURITY_* (3)

infra-plane-owned (17):
- `app-env/mongodb.env` — MONGO_DB_USE/HOST/PORT/AUTH (4)
- `app-env/collections.env` — 5 collection/db names
- `app-env/secrets.env` — MONGO_DB_AUTH_DATA_BASE/USER/PWD + ADDITIONAL_VAULT_SECRET_* (5, REPLACE_ME)
- `app-env/infra-plane.env` — INFRA_PLANE_* (3)

## Presets

| Dir | Profile | Status |
|-----|---------|--------|
| docker/production-balanced/ | -Xmx4g, full Phase-2, file logging per-type, moderate caches | pending |
| docker/production-memory-bound/ | -Xmx2g, tighter heap bands/caches | pending |
| docker/development/ | -Xmx2g, ALL_IN_ONE debug logging, verbose outputs | pending |

## Steps

| Step | Scope | Status | Review |
|------|-------|--------|--------|
| dp-01/02/03 | one preset each (parallel implementers) | pending | pending |
| dp-04 | docker/README.md index update | pending | — |
| verify | check-docs.sh + compose config sanity | pending | — |
