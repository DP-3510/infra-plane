# Review — preset-env-sync (core-latest-sync)

- Step: `preset-env-sync` (stage: implementation)
- Review round: 1
- Date: 2026-12-20
- Reviewer: independent subagent review
- Verdict: **APPROVED**

## Evidence inspected

- Plan inputs: `plan/core-latest-sync/PLAN.md` (amended §3/§11),
  `sections/preset-env-sync.md`, `STATUS.md` (incl. deviations D1–D3).
- Full working-tree diff under `docker/**` + `expl/**` (35 files,
  +218/−98) plus the 4 untracked java-21 env templates
  (`network.env.example`, `network.filled.env.example`,
  `clients.env.example`, `clients.filled.env.example`).
- Reference surfaces: `docker/development/core-env/{network,clients,
  debugging,root-protection}.env`, `docker/env-presets/*/main.env`,
  `docker/env-presets/secured/main.env`, core
  `builders/env/modules/DebuggingModuleBuilder.java:37-48`.
- Commands run by reviewer (all green):
  - `docker compose -f docker/java-21/docker-compose.yml config -q` → OK
    (11 `env_file` entries confirmed at `docker-compose.yml:19-46`,
    `network.env`/`clients.env` inserted after `vault.env`, both
    `required: false`).
  - `docker compose -f docker/{development,production-balanced,
    production-memory-bound}/docker-compose.yml config -q` → all OK.
  - `bash tools/docs/check-docs.sh` → exit 0 (markdownlint 148 files 0
    issues, links/mermaid/freshness OK).
  - `git diff --check` → clean.
  - `grep -rn "db1d491\|5eb98ff" docker/ expl/` → zero hits.
  - `grep -rnE "^(MAIN_MODULE_NEVER_TERMINATE_MODE|
    TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE|
    BUILD_TRUST_EVERY_ONE_HTTP_CLIENT)=true" docker/ expl/` → only
    `main.filled.env.example:35`, `clients.filled.env.example:38,40`
    (whitelisted feature examples) and `env-presets/dev-trust-all/
    vault.env:24-25` (the preset itself). No violations.
  - Cross-stem duplicate-var scan over `infra-plane-env/*.env.example`:
    no env var is defined uncommented under two different file stems —
    D1's no-double-definition invariant holds.

## Acceptance criteria check

1. **Survivable vars / trust-all / stamps** — PASS. All 9
   `env-presets/*/main.env` gained the identical sentinel comment block;
   `dev-trust-all/vault.env:1-2,15-20` and `env-presets/README.md:26,57`
   now state chain-of-trust AND hostname/SAN bypass under SEC-001;
   deployment-preset `core-env/{clients.env,clients.md,main.md}` carry
   the same nuance with correct FAILSAFE bootstrap-window /
   NEVER_TERMINATE keep-alive+sentinel semantics (matches
   `CoreStarterModule` behavior per plan §3); `development/README.md:72`
   stamp `5eb98ff`→`1f940de`; `docker/README.md:43` `db1d491`→`1f940de`;
   `file-logging.env.example:2` stamp updated.
2. **java-21 expansion** — PASS.
   - `network.env.example`/`network.filled.env.example`: 10 vars
     (`NETWORK_MODULE_IS_CUSTOM`, `SSL_ENABLED`, `SSL_CONTEXT_NAME`,
     `TLS_VERSION`, `mTLS_ENABLED` lowercase-leading preserved,
     `KEY_STORE_PATH/TYPE/ALIAS`, `TRUST_STORE_PATH/TYPE`);
     `MAIN_MODULE_APP_PORT` correctly stays in `main.env` with pointer
     comments (deviation D2 — spec's "(11 vars)" was internally
     inconsistent; 10 is the only consistent reading).
   - `clients.env.example`/`clients.filled.env.example`: exactly the 27
     spec'd vars; values mirror `core-env/clients.env` (verified
     line-by-line: 10000/30000/4000 timeouts, TLSv1.3/TLSv1.3/TLSv1.2,
     BUILD flags, 60000 timeout, 25MB/100MB caps, retry
     250/500/5000/100 + `tls-handshake,connect` + non-idempotent false,
     body-reader 8/256/true/2000). The three trust-all `true` flags in
     `clients.filled` are the whitelisted SEC-001 feature example with a
     correct hostname-bypass warning (`:29-35`).
   - Folds verified: `file-logging.env(.example/.filled)` gained all 10
     `DEBUGGING_MODULE_*` vars — names match
     `core-env/debugging.env` exactly; the commented defaults claim in
     `file-logging.env.example` ("INFO muted; others on;
     TOGGLE_TIME_HOURS=0") verified against core
     `DebuggingModuleBuilder.java:37-48`. `main.env(.example/.filled)`
     gained `ROOT_PROTECTION_IS_CUSTOM/MODE/MAX_ACTIVE_TOKENS`
     (`STRICT_PROTECTION`/`4` in filled, matching the
     `env-presets/secured` precedent). `secrets.env.example` gained the
     commented `KEY_STORE_PWD`/`TRUST_STORE_PWD`/`NTW_VAULT_SECRET_*`
     block; `secrets.filled.env.example` carries them uncommented with
     obvious fake values (deviation D3 — consistent with that file's
     all-variables-set contract and WARNING header).
   - `vault.env.example` keeps its commented client-policy subset plus a
     pointer to `clients.env.example`; `vault.filled.env.example` client
     block removed and replaced by a pointer (deviation D1 — see below).
   - `docker-compose.yml` 9→11 `env_file` entries; `docker/README.md`
     env-group table updated with `network.env`/`clients.env` rows,
     fold notes on `main`/`secrets`/`file-logging`/`vault`, deferral
     paragraph rewritten to "covers the full core-owned env surface",
     env-presets nine-file wording corrected.
3. **env-presets / deployment presets** — PASS. Only comment/doc edits;
   zero env VALUE changes to pre-existing vars (diff is +comment lines
   and wording only). Spot-checked all 9 preset `main.env` diffs,
   `dev-trust-all/vault.env`, `env-presets/README.md`, and all 3
   deployment presets' `clients.env`/`clients.md`/`main.md` +
   `development/README.md`. `app-env/` untouched as specified.
4. **expl/** — PASS. `vault-secrets.env.example:112-114` and
   `expl/vault/vault-expectations.md:54-59` carry the hostname/SAN
   nuance with SEC-001 warning intact; `expl/README.md:36-41` same;
   `expl/docker/java-21-template-expectations.md` item 5 rewritten for
   eleven env groups — accurate against the landed compose file;
   `expl/environment/` other 5 files and `expl/downstream/` untouched
   (verify-only per spec).
5. **Deviation audit** — all three justified and correctly recorded in
   `STATUS.md` §Deviations:
   - **D1** (vault.filled client block removed): the pre-edit
     `vault.filled.env.example` carried the full 27-var client family
     UNCOMMENTED, which would have collided with the new
     `clients.filled.env.example` under compose `env_file` merge —
     silent shadowing. Removal + pointer is the only consistent reading
     of "the full client family lives in `clients.env`". Verified: no
     var is now defined under two stems.
   - **D2** (network = 10 vars, not 11): spec listed 10 network vars
     plus stated `MAIN_MODULE_APP_PORT` stays in `main.env` — the
     "(11 vars)" count was self-contradictory; 10 implemented with the
     port documented via comments.
   - **D3** (secrets.filled uncommented): matches the file's
     filled-example contract; fake values only.
6. **Scope / conventions** — PASS. Step's own diff is confined to
   `docker/**` + `expl/**`; the `docs/**` + `CHANGELOG.md` modifications
   in the same working tree belong to the parallel `docs-sync` step
   (expected in wave 1, not scope creep here). English is clean; no
   real secrets (all credential-shaped values are obvious fakes:
   `change-me-*`, `hvs.4RtY...`, `REPLACE_ME`).

## Non-blocking observations

1. `network.filled.env.example` uses custom values that differ from the
   `core-env/network.env` dev reference (`TLS_VERSION=TLSv1.2` vs
   `TLSv1.3`; `SSL_CONTEXT_NAME`, store paths, and `KEY_STORE_ALIAS`
   differ). This is consistent with the established filled-example
   convention — filled files carry illustrative custom values
   (`main.filled` uses port 9090, `vault.filled` a custom host) — and
   every value is inert while `SSL_ENABLED=false`. `clients.filled`
   happened to mirror the reference; no action required.
2. `expl/README.md:38` still says "the default secure JDK client". The
   DEFAULT client remains JDK-based (only the trust-all client moved to
   OkHttp), so the wording is still accurate — noted only because the
   same file now correctly describes the trust-all client as OkHttp-era.
3. The working tree contains uncommitted changes from both wave-1 steps
   (`preset-env-sync` under `docker/`+`expl/`, `docs-sync` under
   `docs/`+`CHANGELOG.md`). Commit splitting at publication must keep
   them separated per the split-commit rule.

## Follow-up

No further review pass required for this step. Proceed to `final-verify`
(or publication per pipeline) once `docs-sync` is also reviewed.
