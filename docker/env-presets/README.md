# infra-plane docker env presets

Ready-to-use `.env` presets for the `docker/java-27/` compose template. Each
preset directory contains the eleven `env_file` entries the compose file
references, already filled with concrete values for one deployment scenario —
copy the directory over `docker/java-27/infra-plane-env/` and `docker compose
up`. The scenario-level `expl/environment/*.env.example` files remain the
documented references; these presets are their docker-deployable equivalents.

`network.env` and `clients.env` carry the Phase-2 core module knobs
(`NETWORK_MODULE_*`/`SSL_*`/`mTLS_*`/`KEY_STORE_*`/`TRUST_STORE_*` and
`CLIENTS_MODULE_*`/`BUILD_*_HTTP_CLIENT`/`HTTP_*`). For `vault/`,
`dev-trust-all/`, and `secured/` the outbound HTTP client policy is also
mirrored inside `vault.env` (historical location) — `clients.env` is applied
after `vault.env` by compose, so the shared variables intentionally carry
identical values; keep the two files in sync when editing either one.

Every preset is based on the reviewed `docker/java-27/infra-plane-env/*.filled.env.example`
files. Per-variable documentation lives in `docs/2.0.0/arguments/` (infra-plane-owned
families) and the core `docs/2.0.0/arguments/` tree (core-owned families).

## Presets

| Preset | What it configures | When to use |
|--------|--------------------|-------------|
| `minimal/` | `MONGO_DB_USE=true`, `MONGO_DB_AUTH=false`, `MAIN_MODULE_CORE_AUTO_START=true` (REST API binds `MAIN_MODULE_APP_PORT` 8080), `VAULT_USE=false`, file logging and execution engine at defaults | Development, smoke tests, first boot against an unauthenticated MongoDB |
| `mongo-auth/` | Same as `minimal/` plus `MONGO_DB_AUTH=true` with env-supplied `MONGO_DB_AUTH_*` credentials (`REPLACE_ME_*` placeholders) | Authenticated MongoDB without Vault |
| `vault/` | `VAULT_USE=true` + `MONGO_DB_AUTH=true`; MongoDB credentials fetched from Vault KV v2 via `ADDITIONAL_VAULT_SECRET_*`; `MAIN_MODULE_CORE_AUTO_START=true` (mandatory — VaultModule/clients are Phase-2); secure outbound HTTP client defaults | Production-shaped deployment with Vault-managed secrets |
| `full/` | `mongo-auth/` base plus `FILE_LOGGING_ENABLED=true` into the mounted `/app/logs` volume, tuned `EXECUTION_MODULE_*` values, and `PERFORMANCE_MODULE_STATS_LOG_ENABLED=true` | Full-featured deployment: persistent logs, execution engine tuning, perf stats |
| `secured/` | `mongo-auth/` base plus maximum env-expressible security posture: `ROOT_PROTECTION_MODE=STRICT_PROTECTION` with `ROOT_PROTECTION_MAX_ACTIVE_TOKENS=4`, hardened `SECURITY_TOKEN_*` (64-char secrets, 32 id attempts), file logging with the SECURITY channel captured, and a locked-down Phase-2 HTTP client policy (default client only, TLSv1.3, trust-all client doubly disabled, 10MB/50MB response caps). TLS/mTLS stays off — it needs real keystore files (see comments in `network.env`/`main.env`/`secrets.env`) | Production deployments that cannot use Vault but want the strictest core security configuration |
| `debugging/` | `mongo-auth/` base plus maximum diagnostics: all `DEBUGGING_MODULE_*_OUT_PUT` console toggles on, `FILE_LOGGING_MODE=MIXED` with every `FILE_LOGGING_*_OUT_PUT` on (INFO included), per-task logs, terminal capture, tuned `TERMINAL_PROGRESS_*`, execution metrics at 15s, perf stats at 15s | Interactive troubleshooting and bug reproduction — NOT for production (INFO-level noise, terminal capture) |
| `performance/` | `mongo-auth/` base plus throughput tuning: unconstrained `PERF_*` CPU/worker ceilings (0 = no cap), wider heap bands (75/90), adaptive policy engine on, faster monitor sampling, larger `INFRA_PLANE_*` caches/batch/scan pages, raised `EXECUTION_MODULE_*` ceilings with bounded permit wait, file logging for the metrics sinks | High-throughput batch workloads on adequately sized hosts |
| `execution/` | `mongo-auth/` base plus all 16 `EXECUTION_MODULE_*` knobs tuned for throughput/reliability (`RETRY_ONCE` failure policy (bounded single retry), 16-way concurrency, 4096 queue, bounded permit wait, metrics on) and file logging with per-task logs enabled — the observable surface for task runs | Deployments dominated by execution-engine workloads (schedules, saved-entities reload/purge) |
| `dev-trust-all/` | `vault/` base plus the insecure trust-all HTTP client BUILT and its fallback ON (`BUILD_TRUST_EVERY_ONE_HTTP_CLIENT=true` + `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE=true` SEC-001 double opt-in + `TRUST_EVERY_ONE_HTTP_CLIENT_FALLBACK_ENABLED=true`) so TLS-verification failures on the Vault fetch retry through the trust-all client | Development stages only — self-signed/dev Vault endpoints; NEVER production (the trust-all client bypasses both certificate-chain and HTTPS hostname/SAN verification) |

No separate `observability/` preset is provided: its intended contents
(file logging + perf stats + execution metrics + terminal progress) are
already fully covered by combining `debugging/` (diagnostics surface) with
`performance/` (metrics sinks and tuning) — a dedicated preset would only
duplicate those files.

## Quick deploy

```bash
cd docker/java-27
cp .env.example .env                                   # optional: compose-level vars
cp ../env-presets/<preset>/*.env infra-plane-env/      # overwrites the *.env copies
docker compose up
```

The copy overwrites only the `*.env` files inside `infra-plane-env/`; the
`*.env.example` templates and `*.filled.env.example` references are untouched.
Compose-level variables (`APP_ROOT_PATH`, `APP_NET_PORT`, `UID`/`GID`, `JAR_NAME`,
…) keep their defaults from `docker-compose.yml` unless you provide a local
`.env` — see `docker/java-27/.env.example`.

## What to edit per preset

- **All presets:** `mongodb.env` — set `MONGO_DB_HOST` to a reachable MongoDB
  (`localhost` in `minimal/`; `mongo.internal.local` elsewhere). Adjust
  `MAIN_MODULE_APP_PORT`/`SERVER_PORT` in `main.env` if 8080 is taken.
- **`mongo-auth/` and `full/`:** `secrets.env` — replace the three
  `REPLACE_ME_MONGO_AUTH_*` values with the real MongoDB auth database, user,
  and password.
- **`dev-trust-all/`:** same edits as `vault/` plus be aware the trust-all
  client bypasses both certificate-chain and HTTPS hostname/SAN
  verification on outbound calls — dev only.
- **`vault/`:** `vault.env` — set `VAULT_HOST`/`VAULT_PORT` (and
  `VAULT_PROTOCOL` if not https); `secrets.env` — set
  `ADDITIONAL_VAULT_SECRET_PATH` (must contain the KV-v2 `/data/` segment) and
  `ADDITIONAL_VAULT_SECRET_TOKEN`. Read `expl/vault/vault-expectations.md`
  first.
- **`full/`:** optionally tune `file-logging.env` (`FILE_LOGGING_MODE`, file
  names, per-status toggles) and `execution.env`; set
  `FILE_LOGGING_TERMINAL_CAPTURE=false` for unattended deployments.
- **`secured/`:** replace the `MONGO_DB_AUTH_*` placeholders in `secrets.env`.
  TLS/mTLS is intentionally not preset — it requires real keystore files;
  see the commented block in `main.env`.
- **`debugging/`, `performance/`, `execution/`:** replace the
  `MONGO_DB_AUTH_*` placeholders in `secrets.env`; tune `mongodb.env` host
  and `main.env` port as usual. `debugging/` is interactive-only — do not
  deploy it unattended.

## Secrets warning

Presets contain `REPLACE_ME`-style placeholder secrets only — never realistic
credential values. Replace them in the copied files before deploy, and never
commit the edited copies or any file containing real secrets. Secret values
are held as `char[]` and wiped after startup; they must never appear in logs.

## Related documentation

- Scenario references: `expl/environment/` (`minimal-mongo`, `mongo-auth`,
  `vault-secrets`, `file-logging`, `execution-module`,
  `infra-plane-performance`) — index in `expl/README.md`.
- Per-variable reference: `docs/2.0.0/arguments/` (infra-plane) and core's
  `docs/2.0.0/arguments/` (core-owned families).
- Compose template expectations: `docker/README.md`,
  `expl/docker/java-27-template-expectations.md`,
  `docs/guides/integration/docker.md`.
- Vault contract: `expl/vault/vault-expectations.md`,
  `expl/vault/network-secret.example.json`.
