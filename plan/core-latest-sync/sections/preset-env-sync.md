# preset-env-sync — step detail

Step `preset-env-sync` (PLAN.md §11). Stage `implementation`. Scope:
**verification + comments/stamps/wording for existing surfaces, PLUS the
user-approved java-21 template expansion** (new env files/vars — see §C).
For PRE-EXISTING vars, env VALUES should not change unless a real gap is
found (then STOP and escalate: value changes trigger the
docker-preset-consistency rule's QRE-parity check). New files/vars added
by the expansion must match the `docker/development/core-env/` reference
values per the same rule.

## Inventory and per-surface actions

### A. `docker/env-presets/` (9 presets × 9 files + README)

Survivable vars already present in all `*/main.env`
(`MAIN_MODULE_FAILSAFE_MODE`, `MAIN_MODULE_NEVER_TERMINATE_MODE`,
`CORE_DEFAULT_PRESET_FALLBACK`) — VERIFY, do not re-add.

- `dev-trust-all/vault.env:1-2,13-16,20-22` — comments say "disables
  certificate validation"-class wording; update to state the client now
  bypasses chain-of-trust AND HTTPS hostname/SAN verification (SEC-001
  double opt-in unchanged). Keep `BUILD_/OVERRIDE/FALLBACK = true`.
- `dev-trust-all/README.md` (if exists) + `env-presets/README.md:26,57` —
  same trust-all nuance; the preset now genuinely works against
  hostname-mismatched/self-signed Vault endpoints.
- `secured/vault.env`, `vault/vault.env`, other presets' `vault.env` —
  verify trust-all stays doubly disabled; fix wording only if it
  understates the bypass.
- `*/main.env` survivable-var comment blocks — OPTIONALLY add one comment
  line noting the `jvm-liveness-sentinel` non-daemon thread engages when
  FAILSAFE or NEVER_TERMINATE is true (open question 4 in PLAN.md — if the
  user declines, skip this sub-item entirely).
- `env-presets/README.md` — preset table semantics; it has NO
  "verified at core @hash" stamp (critic F3) — only verify core-version
  citations (`core \`docs/…\`` path references at `:12,87-88`) still point
  at valid core docs and update any prose that denotes "current core".

### B. `docker/{development,production-balanced,production-memory-bound}/`

Per-module 15-file layout; QRE `docker/<profile>/` is the reference
(docker-preset-consistency rule — shared var names must carry identical
values; comments/`.md` may differ where documented).

- `core-env/main.env` + `core-env/main.md` — survivable vars present;
  verify `.md` rows match. Re-verify the FAILSAFE keep-alive row
  (`main.md:~11`, "On core bootstrap failure engages the non-daemon
  terminal keep-alive") against `CoreStarterModule.java:168-182` +
  `CoreBootstrapModule.tryFailsafeTerminalKeepAlive`: FAILSAFE keep-alive
  is failure-path/per-suppressed-call, NEVER_TERMINATE now engages
  keep-alive + `jvm-liveness-sentinel` proactively at bootstrap — the
  `.md` rows may need that distinction (completeness-critic open
  question). Optional sentinel note applies here too.
- `core-env/clients.env` + `core-env/clients.md` — full 27-var client
  family present; trust-all rows (`TRUST_EVERY_ONE_HTTP_CLIENT_*`) get the
  hostname-bypass nuance in `.md` prose only (`.env` values unchanged).
- `core-env/secrets.env` + `.md` — `INFR_VAULT_SECRET_*` commented parity
  placeholders: KEEP as-is (open question 2). `KEY_STORE_PWD`/
  `TRUST_STORE_PWD`/`NTW_VAULT_SECRET_*` comments unchanged.
- `core-env/network.env`, `debugging.env`, `execution.env`,
  `performance.env`, `progress.env`, `root-protection.env`, `security.env`
  + their `.md` siblings — verify only; no delta impact expected.
- Preset `README.md` / `docker-compose.md` — update any trust-all or
  survivable-mode prose; `docker/development/README.md:72` cites
  `core@5eb98ff` → `1f940de`.
- `app-env/` (4 `.env` + 4 `.md` per preset ×3 = 24 files) — VERIFY ONLY:
  infra-plane-owned vars (`MONGO_DB_*`, collections, `INFRA_PLANE_*`), no
  core-owned vars; no delta impact expected. List them as checked in the
  step notes for auditability.
- `docker compose config -q` must pass for each preset after edits.

### C. `docker/java-21/` — EXPANSION (user gate: full core-env coverage)

The 9-file template becomes an 11-file template covering ALL core-owned
families. Layout decision (PLAN.md §3): fold where a natural merged-file
home exists (env-presets + Category-B `core-env` precedent), add new files
only for the two families with no home. Reference for names/values/comments:
`docker/development/core-env/{network,clients,debugging,root-protection,
security,secrets}.env` (+ `.md` siblings) — the QRE-convention reference.

**NEW FILES (4):**

- `infra-plane-env/network.env.example` + `network.filled.env.example` —
  `NETWORK_MODULE_IS_CUSTOM`, `SSL_ENABLED`, `SSL_CONTEXT_NAME`,
  `TLS_VERSION`, `mTLS_ENABLED` (lowercase-leading, case-sensitive per
  core index), `KEY_STORE_PATH`, `KEY_STORE_TYPE`, `KEY_STORE_ALIAS`,
  `TRUST_STORE_PATH`, `TRUST_STORE_TYPE` (11 vars). `MAIN_MODULE_APP_PORT`
  stays in `main.env`. Phase-2 gating note: parsed only when
  `MAIN_MODULE_CORE_AUTO_START=true`. Values mirror
  `core-env/network.env` (dev profile defaults; `SSL_ENABLED=false`,
  mTLS off, commented keystore block).
- `infra-plane-env/clients.env.example` + `clients.filled.env.example` —
  full 27-var family: `CLIENTS_MODULE_IS_CUSTOM`, `BUILD_CUSTOM_HTTP_CLIENT`,
  `BUILD_DEFAULT_HTTP_CLIENT`, `BUILD_TRUST_EVERY_ONE_HTTP_CLIENT`,
  per-client `CONNECTION_TIME_OUT_MS`/`FALLBACK_ENABLED`/`TLS_VERSION` ×3,
  `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE`, `HTTP_REQUESTS_TIME_OUT_MS`,
  retry sextet (`RETRY_DELAY_MS`, `RETRY_BACKOFF_BASE_MS`,
  `RETRY_BACKOFF_MAX_MS`, `RETRY_JITTER_MS`,
  `RETRYABLE_FAILURE_STAGES`, `RETRY_NON_IDEMPOTENT_METHODS`),
  `HTTP_RESPONSE_MAX_BODY_BYTES`, `HTTP_RESPONSE_AGGREGATE_MAX_BODY_BYTES`,
  `HTTP_BODY_READER_POOL_SIZE/QUEUE_CAPACITY/WAIT_ENABLED/WAIT_MILLIS`.
  SEC-001 trust-all triple documented with the new hostname-bypass nuance.
  Values mirror `core-env/clients.env`.

**FOLDS into existing files (example + filled variants):**

- `file-logging.env(.example/.filled)` += `DEBUGGING_MODULE_*` (10:
  `IS_CUSTOM`, `CORE_EVENT_OUT_PUT`, `CORE_OUT_PUT`, `ERROR_OUT_PUT`,
  `EXCEPTION_OUT_PUT`, `INFO_OUT_PUT`, `MESSAGE_OUT_PUT`, `SECURITY_OUT_PUT`,
  `WARNING_OUT_PUT`, `TOGGLE_TIME_HOURS`) — precedent:
  `env-presets/*/file-logging.env` already merges this family.
- `main.env(.example/.filled)` += `ROOT_PROTECTION_*` (3:
  `IS_CUSTOM`, `MAX_ACTIVE_TOKENS`, `MODE`) — `main.env` already carries
  the always-built `SECURITY_*` knobs; precedent: `env-presets/secured/
  main.env`. Keep `NEVER_TERMINATE`/trust-all uncommented-true rules in
  mind for the FILLED variants (feature examples, whitelisted).
- `secrets.env(.example/.filled)` += commented core-secrets section:
  `KEY_STORE_PWD`, `TRUST_STORE_PWD`, `NTW_VAULT_SECRET_PATH`,
  `NTW_VAULT_SECRET_TOKEN` — placeholder style per convention, never real
  values. (`INFR_VAULT_SECRET_*` stays OUT of java-21 — deployment-preset
  parity only.)
- `vault.env(.example/.filled)` — existing commented client-policy block
  (retry/response/body-reader subset) stays valid; add a one-line pointer
  that the full client family incl. `BUILD_*_HTTP_CLIENT` lives in
  `clients.env`. Trust-all wording gets hostname-bypass nuance.

**COMPOSE + DOCS:**

- `docker/java-21/docker-compose.yml` — add 2 `env_file` entries
  (`network.env`, `clients.env`, `required: false`, matching existing
  style) → 11 entries; header comment stays accurate.
- `docker/README.md` — env-group table: add `network.env` + `clients.env`
  rows; update `main.env` row (+`ROOT_PROTECTION_*`), `file-logging.env`
  row (+`DEBUGGING_MODULE_*`), `secrets.env` row (+core secrets),
  `vault.env` row (client-policy pointer); REWRITE the "Core-owned families
  not listed above" deferral paragraph (`:70-74`) — the template now covers
  the full core env surface; keep the pointer to core
  `docs/2.0.0/arguments/` for per-variable semantics. `:43` hash stamp →
  `1f940de`; `:95` trust-all nuance; `:84-85` "nine `.env` files matching
  the java-21 compose env_file entries" wording for env-presets — adjust
  (env-presets keep their own 9-file layout covering the same families;
  they do NOT gain new files).
- `file-logging.env.example:2` stamp `core@db1d491` → `core@1f940de`;
  new files carry equivalent "verified against core@1f940de" header
  comments in the established style.
- `perf.env` recount stays as before (~36 confirmed).
- `*.filled.env.example` WHITELIST NOTE (critic F3): the filled examples
  are feature examples BY DESIGN — `main.filled.env.example:35` carries
  uncommented `MAIN_MODULE_NEVER_TERMINATE_MODE=true` ("Shown enabled here
  as the feature example — the shipped default is false") and
  `vault.filled.env.example:45-47` carries uncommented
  `BUILD_TRUST_EVERY_ONE_HTTP_CLIENT=true` +
  `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE=true`. These MUST stay uncommented;
  the "no uncommented ... outside dev-trust-all" rule does NOT apply to
  `*.filled.env.example`. Verify their comments mention the new
  hostname-bypass semantics where trust-all is described.
### D. `expl/`

- `expl/environment/*.example` (6 files) — survivable vars present where
  `MAIN_MODULE_*` carried; trust-all comments in
  `vault-secrets.env.example:112-118` get hostname-bypass nuance; verify
  others.
- `expl/vault/vault-expectations.md:52-59` — SEC-001 paragraph: add that
  the trust-all client bypasses hostname/SAN verification as well as
  chain-of-trust; keep "never in production" warning.
- `expl/docker/java-21-template-expectations.md` — UPDATE for the
  expansion: it describes the template's env-file expectations; the
  surface is now 11 env groups (was 9) covering all core-owned families —
  verify every claim against the landed `docker/java-21/` state.
  `expl/README.md` — verify stamps/wording.
- `expl/downstream/` (`integration-expectations.md`,
  `rest-api.example.http`) — VERIFY ONLY (critic F4):
  `integration-expectations.md:39` cites core `Parse.toSha256` — same
  symbol family as the `auth-hash-support.md` citation; confirm still
  correct at `1f940de`, no other changes expected.

## Hard rules for this step

- No env VALUE changes to PRE-EXISTING vars (except fixing an outright
  wrong value — escalate first). The java-21 expansion ADDS new
  files/vars — those must mirror the `core-env/` reference values, not
  invent new ones.
- No uncommented `NEVER_TERMINATE_MODE=true` or trust-all
  `*_OVERRIDE=true` outside `dev-trust-all/` — EXCEPT `*.filled.env.example`
  feature examples (whitelisted above) and prose/comment mentions anywhere
  (the check applies to uncommented env ASSIGNMENTS in non-filled `.env`
  files only).
- Every edited file keeps its existing comment style (uppercase section
  comments, `#`-prefixed env files, values in `[...]`-style prose where the
  file already uses it).
- `git diff --check` clean; LF endings; no tabs.
