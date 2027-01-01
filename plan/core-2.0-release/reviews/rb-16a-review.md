# Review — rb-16a (mechanical `core.interfaces.*` import sweep)

- Step: rb-16a — mechanical import sweep remapping flat `io.github.dp3510.core.interfaces.*` imports to the 13 new subpackages, plus `LxDataLoadControllerInt` signature alignment.
- Stage: implementation review, round 1.
- Date: 2026-12-18.
- Reviewer: independent subagent (did not implement).

## Verdict: APPROVED

## Evidence inspected (all produced independently by this reviewer)

### 1. Acceptance greps (re-run by reviewer)

- `grep -rn "core\.interfaces\.[A-Z]" infra-plane/src` → **0 hits** (exit 1). No flat `interfaces.<Capitalized>` imports remain.
- `grep -rn "core\.main\.\|core\.configs\." infra-plane/src` → **0 hits** (exit 1). No stragglers.
- `grep -rn "core\.interfaces\.\*\|import io\.github\.dp3510\.core\.interfaces;" infra-plane/src` → 0 hits; no wildcard/package imports.
- `grep -rn "LxTerminalProgress" infra-plane/src` → 0 hits (old flat progress type names fully gone).

### 2. Import inventory vs. spec

`grep -rh "import io\.github\.dp3510\.core\.interfaces" infra-plane/src | sort | uniq -c` → exactly **34 import lines across 24 files** (22 main + 2 test), matching the implementer's "~34 sites / 24 files" claim:

| import | count |
|---|---|
| `interfaces.commands.LxNonInteractiveCommandInt` | 8 |
| `interfaces.environment.LxSecretStoreInt` | 7 |
| `interfaces.environment.LxEnvironmentInt` | 7 |
| `interfaces.commands.LxCommandInt` | 5 |
| `interfaces.modules.LxBuildableInt` | 2 |
| `interfaces.progress.{LxProgressControllerInt,LxProgressSessionInt,LxProgressTaskInt}` | 1 each |
| `interfaces.lifecycle.LxAppStarterInt` | 1 |
| `interfaces.environment.LxDataLoadControllerInt` | 1 |

### 3. Remap targets verified against core@646502d source tree

Core repo `/home/main/Projects/Repositories/own/sdks/core` is at `646502d` (verified `git rev-parse HEAD`); installed `~/.m2` core `2.0.0-beta-01-SNAPSHOT` jar timestamped today 07:41 (core-01 rebuild done — build used the correct core).

`find` under `core/src/main/java/io/github/dp3510/core/interfaces/` confirms every used target subpackage:

- `LxSecretStoreInt` → `environment/` ✓ (spot-check 1)
- `LxCommandInt`, `LxNonInteractiveCommandInt` → `commands/` ✓ (spot-check 2)
- `LxProgressSessionInt` → `progress/` ✓ (spot-check 3; `LxProgressControllerInt`, `LxProgressTaskInt` also in `progress/`)
- `LxBuildableInt` → `modules/` ✓ (spot-check 4)
- `LxAppStarterInt` → `lifecycle/` ✓ (spot-check 5)
- `LxDataLoadControllerInt`, `LxEnvironmentInt` → `environment/` ✓

All match the §4.1 remapping table in `plan/core-2.0-release/research/core-delta-feature-matrix.md` (lines 49–59).

### 4. Diff audit — import-lines-only claim

Working tree interleaves several uncommitted steps (rb-08 package moves, rb-09a renames, rb-16a sweep), so a per-step `git diff` is not isolatable; audited instead by content:

- `git diff -U0 -- infra-plane/src | grep "^[+-].*core\.interfaces"` → **every** changed line mentioning `core.interfaces` is an `import` line (verified: filtered output contained zero non-import lines). 51 unstaged + 1 staged changed lines; removed flat imports are the HEAD-era `core.interfaces.Lx*` names, added lines are the subpackage imports.
- One necessary non-import delta found in `main/L2AppStarterImpl.java`: type usages renamed `LxTerminalProgressControllerInt`→`LxProgressControllerInt`, `LxTerminalProgressInt`→`LxProgressSessionInt`, `LxTerminalProgressTaskInt`→`LxProgressTaskInt`. Verified against core: `ModuleManager.getTerminalProgressController()` returns `interfaces.progress.LxProgressControllerInt` (`core/ModuleManager.java:578`), `LxProgressTaskInt.processing(...)` exists (`interfaces/progress/LxProgressTaskInt.java:24`), and the old `LxTerminalProgress*` names no longer exist anywhere in core 2.0 — the rename is a mandatory mechanical consequence of the split, not a semantic edit. Whether authored by rb-05 or rb-16a, it is correct and required for compilation. Implementer's "import lines only" phrasing is slightly imprecise but the change is non-semantic.
- Spot-read diffs of `SavedConfigsListCommand.java`, `ReloadSavedTokensCommand.java`, `SavedTokens.java`: changes are package/import/rename lines only, consistent with rb-08/rb-09a/rb-16a scopes; nothing unrelated.

### 5. `LxDataLoadControllerInt` signature alignment

- Core contract (`interfaces/environment/LxDataLoadControllerInt.java:29,37,45,54`): four methods returning `ProcessingResult<Boolean>` — `loadEnvData`, `loadRemoteData`, `loadEnvSecrets`, `loadRemoteSecrets`.
- `loaders/L2DataLoadController.java:37,73,78,88`: all four `@Override public ProcessingResult<Boolean> loadX()` — exact match. Implementer's "already conformed, no signature changes" claim confirmed.

### 6. Test files remapped

`infra-plane/src/test/.../loaders/env/AdditionalVaultSecrets_EnvLoaderTest.java:8` and `MongoDBSecrets_EnvLoaderTest.java:8` import `interfaces.environment.LxSecretStoreInt`; usages (`ModuleManager.removeModule(LxSecretStoreInt.class)` etc.) resolve. Only the 2 test files that reference core interfaces needed remapping — consistent with the 24-file count.

### 7. Full build — own evidence

`mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS** (10.3s): compile + test-compile clean, **Tests run: 53, Failures: 0, Errors: 0**, jacoco report generated, Spring Boot repackage OK. This exceeds the spec minimum (compile may have stayed red for rb-16b; it did not — zero residual errors, consistent with implementer's claim).

## Findings

None blocking.

## Non-blocking observations

- Implementer report says "import lines only"; strictly, `L2AppStarterImpl.java` also contains the mandatory `LxTerminalProgress*`→`LxProgress*` type renames described above. Cosmetic reporting imprecision only — the edits are mechanical and required.
- `mvn clean verify` green ahead of schedule means rb-16b inherits a green baseline; its remaining scope is the semantic audit (SecretManager empty-key/defensive-copy, terminal posture, `LogStatus.CORE`), not compile repair.

## Re-review required?

No. Step approved as implemented.
