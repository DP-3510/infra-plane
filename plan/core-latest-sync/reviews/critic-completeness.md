# Critic review — core-latest-sync (completeness + verification-realism lens)

- Lens: completeness (file-inventory coverage vs research Categories A–F) +
  stale-claim sweep adequacy + verification-command realism + acceptance
  testability.
- Plan version reviewed: PLAN.md + sections/* + research/* + STATUS.md as of
  2026-12-20 (pre-implementation).
- Verdict: **CHANGES_REQUESTED**

## Findings (ordered by severity)

### F1 — MAJOR: docs-sync inventory misses the "what keeps the JVM alive" narrative — sentinel makes several claims stale

`sections/docs-sync.md` inventories survivable-liveness edits only at
`docs/2.0.0/getting-started.md:85-86,234`,
`docs/architecture/boot-sequence.md:196-199`, and conditional checks of
`docs/architecture/README.md` / `docs/operations/known-issues.md`. But the
new `jvm-liveness-sentinel` **non-daemon** thread (engaged when
`MAIN_MODULE_FAILSAFE_MODE` or `MAIN_MODULE_NEVER_TERMINATE_MODE` is true)
changes the truth of existing "the non-daemon terminal thread is what keeps
the JVM alive" / "every other core thread is a daemon" claims, and several
carrier files are NOT in the inventory:

- `docs/architecture/boot-sequence.md:78-81` — "makes the terminal thread
  **non-daemon**: every other core thread is a daemon … keeps the JVM …
  alive." Under either survivable flag the sentinel is a second non-daemon
  core thread; the absolute claim is now wrong. Same page `:156-158`
  ("it is the non-daemon terminal thread … that keeps the JVM alive").
  The plan only assigns `:196-199`.
- `docs/operations/terminal.md:19` and `:161` — "the non-daemon terminal
  thread is what keeps the JVM alive after the embedded Tomcat threads
  exit" / "The JVM does not exit because … a non-daemon terminal thread
  outlives the Tomcat threads." Footer-bearing page (Last verified
  2026-12-19) — absent from the docs-sync inventory entirely.
- `docs/guides/getting-started.md:118-119` — "non-daemon terminal thread —
  keeps the JVM alive after `$ spring-stop`". Not inventoried at all
  (only `docs/2.0.0/getting-started.md` is).
- `docs/2.0.0/components/README.md:24` — "non-daemon terminal init
  (`initTerminal(false)`, keeps the JVM alive after `$ spring-stop`)".
  Footer-exempt but still a stale-claim surface.
- `docs/testing/guarantees-registry.md:90` — the graceful-drain/JVM
  keep-alive guarantee row names only `initTerminal(false)` as the
  keep-alive mechanism; the file IS inventoried but only for the `:39`
  trust-all row.

Required correction: extend `sections/docs-sync.md` with (a) these files
as explicit inventory entries, (b) the `boot-sequence.md:78-81,156-158`
line ranges, and (c) a grep sweep analogous to the trust-all one —
e.g. `grep -rniE "non-daemon|keeps the JVM|daemon thread" docs/` — so no
carrier is missed. Claims need not all change (the terminal thread still
keeps the JVM alive in the default config), but each must be verified and,
where survivable modes are discussed, acknowledge the sentinel as a second
non-daemon pin.

### F2 — MAJOR: verification.md env-count command counts lines, not variables

`sections/verification.md:30` —
`grep -c "" .../core/docs/reference/configuration/README.md` "count
variable rows — expect 152" is wrong: `grep -c ""` counts ALL lines of the
file, not the 152 variable rows. The command will never produce 152 and
the GO/NO-GO gate (`env count != 152 → STOP`) would misfire or be ignored.

Required correction: replace with a command that actually counts the
declared variables — e.g. count rows in core's family table
(`grep -cE '^\| `' core/docs/reference/configuration/README.md` adjusted
to the real table format) or simply state "verify the page still declares
**152 variables**" as a manual check matching the PLAN.md acceptance
wording. The planner should pick the exact pattern after looking at the
core file's table shape.

### F3 — MINOR: preset-env-sync per-file actions reference stamps/wording that do not exist as described

- `sections/preset-env-sync.md:30-31` says `env-presets/README.md` carries
  "'verified at core @hash' stamps → `1f940de`". Grep shows NO core-hash
  stamp in `docker/env-presets/README.md` (only `core \`docs/…\`` path
  references at `:12,87-88`). Reword to "verify core-version citations;
  update any that denote current core" — do not send the implementer
  hunting for a nonexistent stamp.
- `docker/README.md:95` ("`dev-trust-all` builds core's insecure trust-all
  HTTP…") is a trust-all wording surface under `docker/README.md`, but
  §C's per-file action names only `:43` (hash) and `:70-74` (deferral).
  Add `:95` (and any sibling trust-all prose in that file) to the
  hostname-bypass nuance list.

### F4 — MINOR: inventory gaps vs research Categories B/D/F — surfaces exist but are not listed even as "verify only"

Cross-check of research/infra-plane-env-inventory.md Categories A–F
against the step inventories:

- Category B `app-env/` (4 `.env` + 4 `.md` per deployment preset ×3 =
  24 files): `preset-env-sync.md` §B covers `core-env/*` and preset
  README/compose docs but never mentions `app-env/`. Content is
  infra-plane-owned vars (no core-var claims expected), but the inventory
  should state "app-env/*: verify only — no core-owned vars" for
  completeness/auditability.
- `expl/downstream/` (`integration-expectations.md`,
  `rest-api.example.http`) is not under any §D bullet; the former cites
  core `Parse.toSha256` (`:39`) — same symbol family as the
  `auth-hash-support.md` citation being re-verified. List as
  verify-only.
- Category F research lists `docs/2.0.0/migration.md:44`,
  `docs/service/secrets-management.md:52`,
  `docs/2.0.0/arguments/README.md:62` — none appear in docs-sync.md. I
  verified content: migration env-rename history, secrets tables, and
  NTW_VAULT scope — no stale trust-all/survivable claims, so "no change"
  is the correct disposition, but they should be listed as checked so the
  implementer doesn't skip them silently.

### F5 — MINOR: `docker/java-21/docker-compose.yml` exists — drop the "if present" hedge

`sections/preset-env-sync.md` acceptance and `sections/verification.md:52`
condition the java-21 compose check on the file being present; it IS
present (`docker/java-21/docker-compose.yml`, 9 `env_file` entries all
`required: false`). Make the check unconditional. Also note the
`required: false` env_file semantics mean `config -q` validates only
compose syntax/interpolation, not env-file contents — acceptable, but the
plan shouldn't imply deeper validation.

## Verified-as-sound items (no change needed)

- Env-file layout fully matches research: 9 presets × 9 files, 3
  deployment presets (11 core-env + 4 app-env + root `.env`), java-21
  18 files (9 example + 9 filled), expl/environment 6 files — all covered
  by the step `touches` globs.
- Stale core-hash citations found by grep are exactly the five the plan
  lists (`docker/README.md:43`, `file-logging.env.example:2`,
  `docs/reference/configuration/README.md:162`,
  `auth-hash-support.md:10`, `docker/development/README.md:72`);
  CHANGELOG `db1d491`/`5eb98ff` hits are legitimate history.
- Trust-all "disables certificate validation"/"trusts any certificate"
  wording carriers (`dev-trust-all/vault.env:1-3`, `env-presets/README.md:26,58`,
  `expl/environment/vault-secrets.env.example:112`,
  `expl/vault/vault-expectations.md:57`, `clients.md` ×3, `expl/README.md:35-39`,
  `java-21-template-expectations.md:57-58`) are all inside the planned
  per-file actions or the docs grep sweep.
- Count arithmetic `6+1+10+18+3+36+16+3+3+9=105` / `11+5+27=43` /
  +4 secrets = 152 verified correct.
- `tools/docs/check-docs.sh` exists; `mvn -B -ntp -f
  ./infra-plane/pom.xml clean verify` matches repo layout
  (`infra-plane/infra-plane/pom.xml`); `perf.env.example` recount = 36
  unique `PERF_*` names — plan's "~36, likely stale research note" is
  confirmed.
- `docker compose config -q` applies to the 3 deployment presets +
  java-21 (env-presets have no compose files — correctly not claimed).
- Acceptance criteria are testable; grep-based ones are interpretive but
  paired with exact commands in verification.md.

## Corroboration of concurrent ecosystem review

`reviews/critic-ecosystem.md` (filed during this review) independently
found two verification.md defects overlapping this lens: the wrong core
docs path at `verification.md:30` (`core/core/docs/...` → `core/docs/...`)
and the mislabeled `origin/main` tip at `:13` (`c8ff009` is a mid-range
commit; tip is `1f940de`). Both confirmed. Its F3 — `*.filled.env.example`
files intentionally carry uncommented `NEVER_TERMINATE_MODE=true` /
`TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE=true`, conflicting with the
preset-env-sync acceptance grep "no uncommented … outside dev-trust-all/"
— is also confirmed from this lens (research §4: filled sets all three
survivable vars `true`); the acceptance criterion needs an explicit
java-21-filled-example whitelist. Fold all of these into the same planner
revision.

## Open questions / unverified assumptions

- Core worktree is currently at `c8ff009` while `origin/main` = `1f940de`;
  baseline-verify requires `git fetch` + `git checkout origin/main`
  (detached) plus `mvn clean install` inside the "authorized read-only"
  core root. verification.md has the commands, but STATUS.md should record
  that the core worktree will be left on detached `1f940de` (or restored)
  — confirm this is acceptable to the user.
- Whether FAILSAFE's keep-alive wording in `docker/*/core-env/main.md:11`
  ("On core bootstrap failure engages the non-daemon terminal
  keep-alive") remains accurate post-sentinel: keep-alive for FAILSAFE is
  invoked per suppressed shutdown call, not at bootstrap — the preset step
  should re-verify this row against `CoreStarterModule.java:168-176`
  rather than assume.
