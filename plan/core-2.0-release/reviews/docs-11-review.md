# Review — docs-11 (reference env vars + conventions)

- **Step:** docs-11 — env-var consolidated reference + conventions
- **Stage:** N4 docs parity
- **Review round:** r1
- **Date:** 2026-12-18
- **Reviewer:** independent reviewer subagent

## Verdict: CHANGES_REQUESTED

The primary deliverable — the consolidated env-var reference — is fully verified
and accurate. The blocking defect is in `docs/reference/conventions/result-statuses.md`:
its grep occurrence counts and three file:line citations are stale relative to the
current tree because feat-02b (generalized `execution/` engine migration of all
`rl-*`/`pg-*` commands) landed **after** docs-11 was written (src mtimes 08:08–08:11
vs docs mtimes 08:06–08:07). Under the docs-sync invariant (docs describe what the
code IS), the page must be corrected.

## Evidence inspected (all produced by this reviewer)

### 1. `docs/reference/configuration/README.md` — infra-plane vars (VERIFIED)

Independently enumerated every `environment.parse*` call under
`infra-plane/src/main/java`: exactly **17 unique variable names**, matching the
doc's 4+5+5+3 table split. Spot-checked ≥8 rows against source — all exact:

- `MONGO_DB_USE`/`HOST`/`PORT`/`AUTH` → `MongoDBModule_EnvLoader.java:40,51,52,62`
  (parseBoolean/parseString/parsePort/parseBoolean — types correct).
- `INFRASTRUCTURE_DATA_BASE_NAME`, `SERVICES_COLLECTION_NAME`,
  `CONFIGS_COLLECTION_NAME`, `SERVICES_REPORTS_COLLECTION_NAME`,
  `TOKENS_COLLECTION_NAME` → `:55–59`; all-or-nothing gate and
  `clearDependentModules` (`:26–37`) match the "required when `MONGO_DB_USE=true`"
  claims; `MONGO_DB_USE` has no default and failure is fatal — confirmed.
- `MONGO_DB_AUTH_DATA_BASE`/`_USER`/`_PWD` → `MongoDBSecrets_EnvLoader.java:33,42,51`
  (parseCharArray → `LxSecretStoreInt.put`); gating verified at
  `MongoDBSecrets_EnvLoader.java:89–93` (skipped when `VAULT_USE` or
  `MONGO_DB_AUTH` falsy) and `AdditionalVaultSecrets_EnvLoader.java:44–52`
  (`VAULT_USE && MONGO_DB_AUTH` gate for `ADDITIONAL_VAULT_SECRET_PATH/TOKEN` at
  `:29–30`).
- `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS`/`_MAX_SIZE`/`UNIVERSAL_BATCH_SIZE` →
  `InfraPlanePerformanceModuleBuilder.java:40,41,44` with defaults
  `600000L`/`10000`/`1000`, `<= 0` range check at `:55`, all-or-nothing build,
  non-fatal fallback in `L2DataLoadController` (`new InfraPlanePerformanceModule()`
  on failure). `INFRA_PLANE_PERFORMANCE_MODULE_KEY = "infra-plane-performance"`
  confirmed at `L2DataLoadController.java:22`.
- `AdditionalSecrets_Loader.java:93` `fetchSecrets(...)` and `:106–107`
  coordinate removal confirmed; doc's `:54–56` cites are the `requireText` lines
  that read each secret key — accurate.
- `Main.clearSecrets` at `Main.java:85–94` removes exactly the five keys listed.
- `VAULT_*` correctly attributed to core (infra-plane reads `VaultModule.VAULT_USE`
  only). No other `System.getenv`/`parse*` sites exist in infra-plane src.

### 2. Core pointer table (VERIFIED)

Re-counted `environment.parse*` call sites in core
`core/src/main/java/io/github/dp3510/core/builders/env/modules/*Builder.java`:

- Phase-1: Main 3, Debugging 9, FileLogging 17, PerformanceModule 2,
  PerformanceTuning (`PERF_*`) 35, Execution 13, RootProtection 2 → **81** ✓
- Phase-2: Network 10 (`mTLS_ENABLED` is lowercase — parsed at
  `NetworkModuleBuilder.java:69`, missed by uppercase-only greps but present),
  Vault 4, Clients 23 → **37** ✓
- Core secrets: `KEY_STORE_PWD`, `TRUST_STORE_PWD`, `NTW_VAULT_SECRET_PATH`,
  `NTW_VAULT_SECRET_TOKEN` → **4** ✓
- Total **122**, matching core's own `docs/reference/configuration/README.md:10`
  ("122 variables") and all 11 `variables/<family>/` index dirs existing.
- `MAIN_MODULE_CORE_AUTO_START` default-false → Phase-2-not-parsed claim is
  consistent with core builder-phase gating; `SslSetterModule` null-NetworkModule
  early return noted in implementer report (spot-checked file exists).

### 3. `result-statuses.md` — LogStatus meanings + counts (PARTIALLY STALE — blocking)

- Enum meanings and the WARNING success/error split description are correct.
- `ServiceReports_Service.java:128` `error(WARNING, "Access denied.")` inconsistency
  confirmed (7 other denials in the file are `SECURITY`).
- **Counts are wrong vs current tree.** Reviewer ran
  `grep -rho "LogStatus\.<STATUS>" infra-plane/src/main/java | wc -l`:
  actual = ERROR **152**, EXCEPTION **123**, WARNING **51**, SECURITY **49**,
  INFO **84**, MESSAGE **4**, CORE **0**.
  Doc claims ERROR 121, EXCEPTION 118, WARNING 50, INFO 79 (SECURITY/MESSAGE/CORE
  match). Delta is consistent with feat-02b's post-docs-11 `execution/` +
  command rewrites.
- **Dead citations:** `SavedTokensReloadTask.java` no longer exists — feat-02b
  generalized it into `execution/SavedEntitiesReloadTask` /
  `SavedEntitiesExecutor` / `SavedEntitiesPurgeTask`. Three references are stale:
  - `:24` representative `success(WARNING)` site → now
    `SavedEntitiesReloadTask.java:169` ("reload finished with [N] unresolved
    entities").
  - `:43` cancelled-reload `error(WARNING)` sites → now
    `SavedEntitiesReloadTask.java:110` (cancelled before start) and `:129`
    (cancelled at item); related new WARNING sites also at
    `SavedEntitiesPurgeTask.java:99` and `SavedEntitiesExecutor.java:232`.
  - `:46` `success(WARNING)` paragraph → same `:169` replacement; the "rare"
    characterization still holds (exactly 2 `success(WARNING)` sites remain:
    `SavedEntitiesReloadTask.java:169`, `L1CommandSetter.java:26`).

### 4. `command-naming.md` (VERIFIED, one nit)

- `L1CommandSetter.java`: exactly **16 registrations** — 1 `replaceCommand("$ help")`
  at `:63` + 15 `placeCommand` (`$ ls-/rl-/pg-` × 5 entities at `:80–176`).
- Contract types verified per class: reload commands `implements LxCommandInt`;
  purge + help + `SavedEntitiesListCommandBase` `implements LxNonInteractiveCommandInt`.
- Help descriptions verbatim vs `L1HelpCommand.java:22–46` (all 15 strings match).
- No `getScanner` anywhere under `commands/` or `execution/` — non-interactive
  claim holds. I8 `$ rb-modules` limitation consistent with
  `L2DataLoadController` comments.
- Nit (non-blocking): `$ ls-entities` row claims contract "via
  `SavedEntitiesListCommandBase`", but `SavedEntitiesListCommand` implements
  `LxNonInteractiveCommandInt` directly (the other four `ls-*` commands do extend
  the base).

### 5. Docs gate (VERIFIED — reviewer-run)

`bash tools/docs/check-docs.sh` → **EXIT 0**: markdownlint 72 files / 0 issues;
check-links OK (3 pre-existing KNOWN-VIOLATIONs for planned docs/2.0.0 pages);
check-mermaid OK (12 blocks); check-freshness OK (35 scanned, 25 exemptions,
0 warnings — footers enforced). The previously reported transient
`coding-style-pointer.md → result-statuses.md` link failure does not reproduce;
link resolves.

### 6. Scope (VERIFIED)

`find docs/2.0.0 -newermt '2026-12-18 08:00'` → empty; no `docs/2.0.0/` edits.
No `infra-plane/src` edits attributable to docs-11 (the 33 src files touched
after 08:00 are feat-02b's execution-engine migration, a different step).
Index updates present in `docs/README.md`, `docs/reference/README.md`,
`docs/reference/configuration/README.md` (skeleton), `docs/reference/conventions/README.md`.

## Required changes (blocking)

All in `docs/reference/conventions/result-statuses.md`:

1. **Update occurrence counts** (`:29–31`) to current grep-verified values:
   ERROR 152, EXCEPTION 123, WARNING 51, SECURITY 49, INFO 84, MESSAGE 4, CORE 0
   — or drop the brittle exact counts in favor of "dominated by ERROR/EXCEPTION"
   phrasing. Re-run the grep at fix time; feat-02c or later steps may shift them
   again, so a dated count must match the tree at acceptance.
2. **Replace dead `SavedTokensReloadTask` citations:**
   - `:24` → `execution/SavedEntitiesReloadTask.java:169` (`success(WARNING)`).
   - `:43` → `SavedEntitiesReloadTask.java:110,129` for cancelled reloads
     (optionally also cite `SavedEntitiesPurgeTask.java:99` /
     `SavedEntitiesExecutor.java:232`).
   - `:46` → `SavedEntitiesReloadTask.java:169`; keep the "rare" claim (still 2
     `success(WARNING)` sites) and the `L1CommandSetter.java:26` cite.
   - Re-check the whole page for any other `SavedTokens*`/`Saved*ReloadTask`
     references after the rename.
3. Re-run `bash tools/docs/check-docs.sh` → EXIT 0 after edits.

## Non-blocking observations

- `command-naming.md` `$ ls-entities` "(via `SavedEntitiesListCommandBase`)"
  parenthetical is inaccurate for that one class (implements the interface
  directly). Optional one-word fix.
- `configuration/README.md` `AdditionalSecrets_Loader.java:54–56` cites point at
  the `requireText` reads rather than the `secretManager.put` lines (`:62–64`);
  defensible as "where each secret is consumed" — no change required.

## Re-review

Focused re-review required after the result-statuses.md fix (counts + citations
only); the env-var reference and command-naming pages need no re-verification
unless touched.

---

# Re-review r2 — 2026-12-18 — APPROVED

Focused re-review of the r1 blocking finding after the implementer fix cycle.

## Evidence produced by this reviewer (r2)

- Re-ran the count grep myself: `grep -rho "LogStatus\.<STATUS>"
  infra-plane/src/main/java | wc -l` → ERROR **152**, EXCEPTION **123**,
  WARNING **51**, SECURITY **49**, INFO **84**, MESSAGE **4**, CORE **0** —
  now matches `result-statuses.md:31–32` exactly (page correctly notes
  "post feat-02b execution-engine migration").
- `grep -rn "SavedTokensReloadTask\|SavedTokensReloadExecutor" docs/` → **0 hits**;
  all dead citations replaced.
- Spot-checked new citations against source:
  - `execution/SavedEntitiesReloadTask.java:169` → `success(WARNING, "...reload
    finished with [N] unresolved entities.")` ✓; `:110` "reload cancelled before
    start" and `:129` "reload cancelled at item" `error(WARNING)` ✓ (verified r1).
  - `execution/SavedEntitiesPurgeTask.java:99` → purge-cancelled `error(WARNING)` ✓;
    `execution/SavedEntitiesExecutor.java:232` → sync drain-budget `error(WARNING)`
    "outcome unknown, check [$ exe-status]" ✓.
  - `Universal_RepositoryImpl.java:206` → `error(WARNING, "Data to place by id
    [... already exist.")` — the corrected cite (was `:187`) is accurate ✓.
  - `Tokens_RepositoryImpl.java:70` → `error(WARNING, "Token with id [...]
    doesn`t exist.")` ✓.
- `success(WARNING)` rarity claim still holds: exactly 2 sites remain
  (`SavedEntitiesReloadTask.java:169`, `L1CommandSetter.java:26`).
- r1 non-blocking nit fixed: `command-naming.md:89` `$ ls-entities` now reads
  "`LxNonInteractiveCommandInt` (implemented directly, not via the base)" —
  matches `SavedEntitiesListCommand.java:10`.
- Reviewer re-ran `bash tools/docs/check-docs.sh` → **EXIT 0** (markdownlint
  72 files 0 issues; check-links OK, 3 pre-existing KNOWN-VIOLATIONs; mermaid
  12 blocks; freshness 35 scanned/25 exemptions, 0 warnings). Footer intact at
  `result-statuses.md:76`.

## Verdict

**APPROVED.** All r1 blocking findings closed with verified corrections; no new
issues introduced. docs-11 is DONE — the env-var reference, core pointer table,
and all three conventions pages now describe the actual landed code.
