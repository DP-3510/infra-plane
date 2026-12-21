# docs-sync — step detail

Step `docs-sync` (PLAN.md §11). Stage `docs`. Touches `docs/**` +
`CHANGELOG.md` only — preset/expl wording lives in `preset-env-sync`;
keep the two disjoint.

All semantics claims must match the LANDED core `1f940de` behavior — see
`sections/core-delta-impact.md` for the verified model:

- **152 env vars, unchanged** (core index `docs/reference/configuration/
  README.md:10`). Counts arithmetic stays `6+1+10+18+3+36+16+3+3+9=105`
  Phase-1 / `11+5+27=43` Phase-2 / 4 secrets.
- **FAILSAFE_MODE**: bootstrap-window survivability only — suppresses
  `status != 0` shutdowns while no normal terminal session exists (or a
  keep-alive session is engaged); inert after `terminal.start()`.
  Engages the `jvm-liveness-sentinel` non-daemon thread at bootstrap.
- **NEVER_TERMINATE_MODE**: suppresses ALL `status != 0` shutdowns for the
  app lifetime; engages sentinel AND non-daemon terminal keep-alive at
  bootstrap; sentinel pins the JVM even over an all-daemon thread set.
- **Trust-all client**: OkHttp-backed; bypasses chain-of-trust AND HTTPS
  SAN/hostname verification; SEC-001 double opt-in
  (`BUILD_TRUST_EVERY_ONE_HTTP_CLIENT` + `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE`)
  unchanged; old JDK trust-all path removed.

## File inventory and per-file actions

### Counts / pointers / stamps

- `docs/reference/configuration/README.md:160-184` — verify 152 +
  arithmetic; update `5eb98ff` citation (`:162`) → `1f940de`; `MAIN_MODULE_*`
  row already lists both flags — extend the parenthetical to note the
  sentinel/keep-alive engagement if the table format allows a brief note.
- `docs/reference/README.md` — check for count/citation drift.
- `docs/guides/configuration.md:52-84` — counts (152/105) + narrative;
  verify `FAILSAFE_MODE`/`NEVER_TERMINATE_MODE` bullets (`:59`) match the
  refined semantics above.
- `docs/2.0.0/arguments/core/README.md:27-30` — pointer table; verify
  `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE` and client-family rows still
  accurate; add hostname-bypass nuance to trust-all description if present.
- `docs/api/components/auth-hash-support.md:10` — `5eb98ff` → `1f940de`
  ONLY after verifying `Parse.java:285` `toSha256(String)` still correct at
  `1f940de` (delta touched no `Parse.java` — expected yes).
- `docs/guides/integration/docker.md:19` — "nine application env groups"
  → eleven after the java-21 expansion (`network.env`, `clients.env`
  added); update the group list/description to match the landed
  `docker/java-21/infra-plane-env/` contents (cross-check with
  preset-env-sync output).

### "What keeps the JVM alive" narrative — sentinel makes absolute claims stale

The new non-daemon `jvm-liveness-sentinel` thread (engaged when either
survivable flag is true) is a SECOND non-daemon pin alongside the terminal
thread. Claims like "every other core thread is a daemon" or "the non-daemon
terminal thread is what keeps the JVM alive" are incomplete under
FAILSAFE/NEVER_TERMINATE — verify each carrier and qualify where survivable
modes are discussed (default config claims may stay, but must be checked):

- `docs/architecture/boot-sequence.md:78-81` — "every other core thread is
  a daemon … keeps the JVM … alive" (absolute claim now has a sentinel
  exception under survivable flags) AND `:156-158` ("it is the non-daemon
  terminal thread … that keeps the JVM alive"). The previously inventoried
  `:196-199` shutdown-suppression paragraph stays in scope too.
- `docs/operations/terminal.md:19` and `:161` — "the non-daemon terminal
  thread is what keeps the JVM alive after the embedded Tomcat threads
  exit" / "The JVM does not exit because … a non-daemon terminal thread
  outlives the Tomcat threads." Footer-bearing (Last verified 2026-12-19) —
  bump footer if edited.
- `docs/guides/getting-started.md:118-119` — "non-daemon terminal thread —
  keeps the JVM alive after `$ spring-stop`".
- `docs/2.0.0/components/README.md:24` — "non-daemon terminal init
  (`initTerminal(false)`, keeps the JVM alive after `$ spring-stop`)".
  Footer-exempt.
- `docs/testing/guarantees-registry.md:90` — graceful-drain/JVM keep-alive
  guarantee row names only `initTerminal(false)` as the mechanism; extend
  to mention the sentinel as the survivable-mode pin.
- Sweep: `grep -rniE "non-daemon|keeps the JVM|daemon thread" docs/` — every
  hit must be verified against the two-pin reality; no carrier missed.

### Survivable-liveness narrative

- `docs/2.0.0/getting-started.md:85-86` (env var comments) and `:234`
  (troubleshooting) — update semantics: sentinel thread, NEVER_TERMINATE
  keep-alive at bootstrap, FAILSAFE bootstrap-window-only. Footer-exempt
  (`docs/2.0.0/`).
- `docs/architecture/boot-sequence.md:196-199` — shutdown-suppression
  paragraph: add sentinel engagement point (after `BASIC_STARTED`,
  `CoreStarterModule`) and the FAILSAFE-inert-after-normal-session rule;
  bump footer.
- `docs/architecture/README.md`, `docs/architecture/module-orientation.md`
  — check for lifecycle/shutdown prose needing the same nuance.
- `docs/operations/known-issues.md` — consider a design-constraint note:
  `jvm-liveness-sentinel` appears in thread dumps when survivable modes
  are on; it never initiates shutdown. Add only if the page covers
  lifecycle/shutdown topics.

### Trust-all / SEC-001

- `docs/testing/guarantees-registry.md:39` — the `ADDITIONAL_VAULT_*`
  guarantee row mentions the preferred-client fallback + SEC-001 double
  opt-in; extend with "bypasses chain-of-trust AND hostname/SAN
  verification"; bump footer.
- Any other `docs/` page describing the trust-all client — grep
  `TRUST_EVERY_ONE|trust-all|trust every` under `docs/` and apply the same
  nuance.

### Verify-only (checked, expected no change — record in step notes)

- `docs/2.0.0/migration.md:44` — env-rename history; no stale claims.
- `docs/service/secrets-management.md:52` — secrets tables; unaffected.
- `docs/2.0.0/arguments/README.md:62` — `NTW_VAULT_SECRET_*` scope note;
  unaffected.

### CHANGELOG

- `CHANGELOG.md` `## [2.0.0-beta-01] - Unreleased` — add an entry under the
  appropriate section (likely `Changed` or a resync note mirroring the
  resync-5 entry style at `:56-65`): core resynced to `1f940de` —
  OkHttp-backed trust-all client (real hostname-verification bypass),
  JVM liveness sentinel + never-terminate keep-alive, env surface
  unchanged at 152; no infra-plane code changes.

## Hard rules

- Docs describe the ACTUAL landed state — verify every claim against core
  `1f940de` source or infra-plane code before writing (docs-sync
  invariant).
- `bash tools/docs/check-docs.sh` must exit 0 (markdownlint, links, mermaid,
  freshness).
- Stale-claim sweep executed and recorded: `grep -rniE
  "non-daemon|keeps the JVM|daemon thread" docs/` — every hit verified
  against the terminal-thread + `jvm-liveness-sentinel` two-pin reality;
  plus the trust-all sweep below.
- Footer-bearing pages get `**Last verified:** 2.0.0-beta-01 — <YYYY-MM-DD>`;
  `docs/2.0.0/**` exempt.
- No claims about behavior not in landed code; no forward references to
  unlanded work.
- LF endings, no tabs, no trailing whitespace.
