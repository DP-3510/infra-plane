# Review — rs5-02 (DOCS), core-resync-5, round 1

- **Step:** rs5-02 — docs resync to core `5eb98ff` (counts, family table, failsafe/never-terminate semantics, `.log` suffix, CHANGELOG)
- **Stage:** N1 (implementation) / review round 1
- **Date:** 2026-12-19
- **Reviewer:** independent reviewer subagent

## Verdict: APPROVED

## Evidence inspected

### Scope (checklist 1)

`git status` / `git diff --stat`: the working tree contains docker/ + expl/
changes (rs5-01 scope, already APPROVED r1) plus the rs5-02 scope —
`CHANGELOG.md` and 7 files under `docs/`:

- `docs/reference/configuration/README.md`
- `docs/reference/README.md`
- `docs/guides/configuration.md`
- `docs/api/components/auth-hash-support.md`
- `docs/architecture/boot-sequence.md`
- `docs/2.0.0/getting-started.md`
- `docs/2.0.0/arguments/core/README.md`

`git diff` on the rs5-02 files shows only the documented edits (counts
149→152, Phase-1 102→105, new `modules` family row, `MAIN_MODULE_*` 4→6,
failsafe/never-terminate note, `.log` suffix note, sha citations, CHANGELOG
entry, footer bumps). No docker//expl/ content appears in the docs diff —
rs5-02 did not touch rs5-01's domain. `git diff --check` on docs/ +
CHANGELOG.md: clean.

### Arithmetic (checklist 2) — independently recomputed

Core repo `/home/main/Projects/Repositories/own/sdks/core` @ `origin/main`
(`540599f`; `git diff 5eb98ff..540599f` touches ONLY
`docker/java-21/core-env/*.env.example` + `expl/environment/*.env.example` —
64 insertions, no source/docs changes — so the `5eb98ff` citation remains
accurate and acceptable):

- Per-directory var-page counts under
  `docs/reference/configuration/variables/` (excl. README.md):
  clients 27, debugging 10, execution 16, file-logging 18, main 7, modules 1,
  network 10, perf-module 36, performance 3, progress 9, root-protection 3,
  security 3, vault 5, secrets 4 → **152 total**. Matches.
- Parse-call recount in
  `core/src/main/java/io/github/dp3510/core/builders/env/modules/*.java`
  (pattern `parse*\("[A-Za-z_0-9]+"`, case-corrected for `mTLS_ENABLED`):
  Clients 27, Debugging 10, Execution 16, FileLogging 18, Main 5,
  Network 11 (incl. `MAIN_MODULE_APP_PORT`), Performance 3,
  PerformanceTuning 36, Progress 9, RootProtection 3, Security 3,
  Vault 5 = 146 builder vars; plus `MAIN_MODULE_NEVER_TERMINATE_MODE`
  (call-time read, not a builder parse) + `CORE_DEFAULT_PRESET_FALLBACK`
  (`ModuleBuilderControllerModule`) + 4 secret-loader vars
  (`KEY_STORE_PWD`, `TRUST_STORE_PWD`, `NTW_VAULT_SECRET_PATH`,
  `NTW_VAULT_SECRET_TOKEN` in `loaders/env/secrets/`) = **152**. Matches.
- Doc arithmetic `6 + 1 + 10 + 18 + 3 + 36 + 16 + 3 + 3 + 9 = 105` Phase-1;
  `11 + 5 + 27 = 43` Phase-2; 4 secrets — verified term by term against the
  pointer table (`docs/reference/configuration/README.md:150-151,158-171`).
  `main/` holds 7 pages: 6 Phase-1 `MAIN_MODULE_*` + `MAIN_MODULE_APP_PORT`
  counted in the 11-var network family — no double counting; family counts
  reconcile exactly with directory page counts.

### Semantic accuracy vs core source @ 5eb98ff (checklist 3)

- **FAILSAFE** — `core/.../lifecycle/ShutdownControllerModule.java:185-194`:
  `MAIN_MODULE_NEVER_TERMINATE_MODE` evaluated first (subsumes failsafe for
  `status != 0`); failsafe requires `isKeepAliveTerminalEngaged() ||
  !isNormalTerminalSessionEstablished()` (bootstrap window open). `status == 0`
  claims the latch immediately at `:94` and never reaches suppression —
  "status == 0 never suppressed" confirmed. Flags re-read at call time via
  `isShutdownModeFlagEnabled` → `environment.parseBoolean(flag, false)`
  (`:220-242`). Bootstrap-failure keep-alive confirmed in
  `core/.../core/CoreBootstrapModule.java:78-109` (non-daemon terminal,
  env re-read at failure time). Doc wording in `boot-sequence.md` and the
  pointer-table row is accurate.
- **CORE_DEFAULT_PRESET_FALLBACK** —
  `core/.../builders/ModuleBuilderControllerModule.java:430` default `false`;
  parsed in BOTH `buildBasicModules` (`:107`) and `buildAdditionalModules`
  (`:129`) → Phase 1+2 claim correct; fallback calls
  `builder.buildDefaultPreset()` (`:494`) and logs `WARNING` (`:501`);
  `modules/` var dir contains only this variable — no `_IS_CUSTOM` flag.
  `LxBuildableInt.buildDefaultPreset()` is a `default` method
  (`interfaces/modules/LxBuildableInt.java:41`) → infra-plane's builder
  unaffected. All claims in `guides/configuration.md` and the new pointer
  row verified.
- **`.log` suffix** —
  `core/.../modules/FileLoggingModule.java:158-161,180-187`:
  `ensureLogFileSuffix` appends `.log` (case-insensitive check) to the three
  `*_FILE_NAME` fields when missing. getting-started.md claim "a name without
  the `.log` suffix gets it appended automatically" is accurate.
- **`Parse.toSha256`** — `git show 5eb98ff:.../tools/Parse.java`:
  `toSha256(String)` at line **285** — `auth-hash-support.md` citation still
  correct.
- Core pointer paths cited by `docs/2.0.0/arguments/core/README.md` exist:
  `core/docs/2.0.0/arguments/modules/CORE_DEFAULT_PRESET_FALLBACK.md` and
  `core/docs/reference/configuration/variables/modules/`.

### Stale-content sweep (checklist 4)

- `grep -rn "149\|db1d491" docs/ CHANGELOG.md`: only hits are the legitimate
  historical CHANGELOG entries for the *previous* resync
  (`CHANGELOG.md:56,59` — "resynced to `db1d491`", "137 to 149"). No live doc
  retains the old counts.
- `102` hits in docs/ are unrelated (data-model example, line-number cite).
- No failsafe "doesn't work / not usable" caveats remain anywhere in docs/,
  docker/, or expl/ (the rs5-01-fixed `main.md` files now describe the new
  semantics correctly).

### Docs gate (checklist 5)

`bash tools/docs/check-docs.sh` → **exit 0** (reviewer-run):
markdownlint 0 issues / 148 files, internal links OK, mermaid OK (16 blocks),
freshness OK (50 files, 28 exemptions, 0 violations).

### Footers (checklist 6)

All five touched footer-bearing pages bumped `Last verified` to
`2.0.0-beta-01 — 2026-12-19`: `auth-hash-support.md`, `boot-sequence.md`,
`guides/configuration.md`, `reference/README.md`,
`reference/configuration/README.md`. The two touched `docs/2.0.0/` pages are
correctly footer-exempt per `docs/DOCUMENTATION_STANDARDS.md:65-68`
(freshness gate treats `docs/\d*/` as exempt).

## Findings

None blocking.

## Non-blocking observations

1. `docs/reference/configuration/README.md:148-149` says the 152 count was
   "counted from the core `builders/env/modules/*Builder.java` +
   `loaders/env/secrets/*LoaderModule.java` call sites" — strictly, 2 of the
   152 (`MAIN_MODULE_NEVER_TERMINATE_MODE`, `CORE_DEFAULT_PRESET_FALLBACK`)
   are not builder/loader call sites (call-time env reads in
   `ShutdownControllerModule` / `ModuleBuilderControllerModule`). The same
   sentence immediately defers to the maintained core index, which lists all
   152, and the family table annotates both vars' real parse sites — so the
   doc is accurate in substance; the counting-method parenthetical is just
   slightly loose. Not worth a re-spin.
2. `docs/guides/configuration.md` Phase-1 bullet lists five `MAIN_MODULE_*`
   names without `IS_CUSTOM`; the general `_IS_CUSTOM` note in the reference
   page covers it, and the count (105) is correct. Cosmetic only.

## Re-review required?

No — APPROVED as-is.
