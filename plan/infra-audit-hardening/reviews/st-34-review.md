# st-34 review — docker env-presets: add network.env + clients.env

- Step: st-34 (implementation stage)
- Review round: 2 (re-verification; round 1 approved 2026-12-21 — this round
  independently re-inspected the diff and additionally ran
  `docker compose config --quiet`)
- Date: 2026-12-22

## Verdict: APPROVED

All acceptance criteria are satisfied, now including a live
`docker compose config --quiet` run (exit 0). The one stale docs section
(`docker/README.md:86-96`) remains outside st-34's touch domain and is
assigned to st-26 (docs gate); see finding F1.

## Evidence inspected (round 2, produced by this reviewer)

- `docker/java-21/docker-compose.yml:19-40` — `env_file` list references
  exactly 11 entries: main, mongodb, collections, secrets, vault, network,
  clients, infra-plane, file-logging, execution, perf.
- `ls docker/env-presets/<preset>/` for all 9 preset dirs (debugging,
  dev-trust-all, execution, full, minimal, mongo-auth, performance, secured,
  vault): each contains all 11 files including the new `network.env` +
  `clients.env` — 18 new files total, matching the spec exactly.
- `docker compose -f docker/java-21/docker-compose.yml config --quiet` in
  `docker/java-21/` → exit 0 (`COMPOSE_OK`), Docker 29.8.1. Acceptance
  criterion 1 verified live (round 1 inspected files only).
- `diff` of all 9 `network.env` files against `minimal/network.env`: only
  the `# <preset> preset — review before deploy.` header and secured's TLS
  comment block differ; values identical to
  `infra-plane-env/network.filled.env.example` (`NETWORK_MODULE_IS_CUSTOM=true`,
  `SSL_ENABLED=false`, `TLS_VERSION=TLSv1.2`, `SSL_CONTEXT_NAME`,
  lowercase `mTLS_ENABLED=false`, PKCS12 store coordinates).
- `diff` of all 9 `clients.env` files against `minimal/clients.env`:
  scenario-correct variations only — `secured/` adds TLSv1.3 default client,
  `HTTP_REQUESTS_RETRY_NON_IDEMPOTENT_METHODS=false`, 10MB/50MB response
  caps; `dev-trust-all/` enables the SEC-001 double opt-in
  (`BUILD_TRUST_EVERY_ONE_HTTP_CLIENT=true` +
  `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE=true` + fallback) with prominent
  dev-only warnings; `vault/` and `secured/` carry the vault.env-mirror NOTE.
- vault.env↔clients.env mirror claim verified by grep: `vault/vault.env`,
  `dev-trust-all/vault.env`, `secured/vault.env` client-policy blocks match
  their `clients.env` files key-for-key and value-for-value; the other six
  presets' `vault.env` contain zero client-policy vars (no accidental
  duplication). Compose applies `clients.env` after `vault.env`, so ordering
  is safe.
- Secret scan of all 18 new files: no passwords/tokens/keys; only non-secret
  keystore paths/aliases and comments pointing at `secrets.env`.
- `MAIN_MODULE_CORE_AUTO_START=true` confirmed in all 9 `main.env` files, so
  the Phase-2 network/clients files are actually parsed — consistent with
  the in-file comments.
- `docker/env-presets/README.md` diff: "nine env_file entries" → "eleven",
  plus an accurate new paragraph documenting the two families and the
  vault.env↔clients.env sync requirement (verified true above).
- `docker/README.md:86-96`: confirmed still stale — claims nine files and
  "`network.env`/`clients.env` have no preset counterpart" (now false).
  st-26's touches include `docker/**`, so this is docs-gate scope.
- Spec cross-check (`sections/step-decomposition.md` st-34): touches list
  (`docker/env-presets/*/network.env`, `*/clients.env`,
  `docker/env-presets/README.md`) matches the actual diff exactly; no
  scope creep. `git status` shows only the README modification + 18
  untracked env files under `docker/env-presets/` for this step.

## Findings

1. **F1 (non-blocking for st-34; required docs fix, assign to st-26):**
   `docker/README.md:86-96` still states each preset "contains nine `.env`
   files", that the preset surface "intentionally stays at nine files", and
   that "`network.env`/`clients.env` have no preset counterpart" — all three
   claims are now false. Outside st-34's touch domain; st-26 (docs gate)
   must update this section to eleven files and remove the stale rationale.

## Non-blocking observations

- `network.env` presets keep `mTLS_ENABLED` uncommented with value `false`,
  matching `network.filled.env.example`; consistent with preset convention.
- Optional client knobs (custom/default connection timeouts, retry timing,
  reader pool) are deliberately left at core defaults with comments
  pointing at `clients.filled.env.example` — consistent with the preset
  convention of setting only scenario-relevant values.
- `secured/` and `vault/` rely on env_file ordering (clients.env after
  vault.env) for the mirrored client policy; this is documented in-file and
  in `env-presets/README.md`, and compose semantics guarantee the order.

## Re-review required?

No — implementation verified; F1 rides with st-26's docs-gate scope and its
reviewer should confirm the `docker/README.md` fix.
