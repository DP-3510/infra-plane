# rs-04 review — docs parity for new core modules

- Step: rs-04 (N1, docs parity)
- Review round: 1
- Date: 2026-12-18
- Verdict: **CHANGES_REQUESTED**

## Evidence inspected (produced independently by reviewer)

1. **Recount at core@9a6d653** (`/home/main/Projects/Repositories/own/sdks/core`, HEAD = `9a6d653`):
   - `grep -oE 'environment\.parse[A-Za-z]*\("[A-Z_]+"'` over `core/core/src/main/java/io/github/dp3510/core/builders/env/modules/*.java` + `loaders/env/secrets/*.java`, `sort -u` → **137 unique vars**. Per-file: PerformanceTuning 35, Clients 26, FileLogging 17, Execution 15, Network 10, Debugging 9, Progress 8, Vault 4, Main 3, secrets 2+2, Security 2, RootProtection 2, Performance 2.
   - Phase-1 = 3+9+17+2+35+15+2+2+8 = **93**; Phase-2 = 10+4+26 = **40**; secrets = 4. Matches the documented 137/93/40/4 split and the per-family counts in `docs/reference/configuration/README.md`.
2. **Pointer targets exist in core repo**: `core/docs/2.0.0/arguments/security/` (README + 2 per-var pages), `.../arguments/progress/` (README + 8 per-var pages), `core/docs/reference/configuration/variables/security/` and `.../progress/` — all present with the exact variable names. The `core/docs/...` prefix convention matches the pre-existing rows (e.g. `arguments/network/`).
3. **Stale counts**: `grep -rnE '\b(122|127|83|81|37)\b' docs/ expl/ docker/ README.md` filtered to env-var contexts → only false positive (`MongoDBModule_EnvLoader.java:26-37` line range). No stale 122/127/83/81/37 variable counts remain.
4. **BASIC_MODULE_KEYS** (`core/.../builders/ModuleBuilderControllerModule.java:55-65`): 9 keys — debugging, file-logging, main, performance, **performance-tuning**, execution, root-protection, security, progress. Security and progress confirmed Phase-1.
5. **module-security.md accuracy**: `SecurityModule.java:17-18` declares the two `SECURITY_TOKEN_*` fields; `TokenManagerModule.java:845,1499` consumes them as manager defaults; the `registry-unlock` privileged channel exists (`TokenManagerModule.java:161,272,722`). Claim that infra-plane `Tokens_Service` is unaffected is consistent — the vars are parsed by core `SecurityModuleBuilder`, not by infra-plane loaders.
6. **`bash tools/docs/check-docs.sh`** → markdownlint 0 issues (93 files), links OK, mermaid OK, freshness OK → **EXIT 0** (run by reviewer).
7. **`git status`**: only `docs/`, `expl/`, `docker/` env examples, and `plan/` modified; **no `src/` changes**. Diff inspected in full for all 7 doc files.

## Findings

### Blocking

1. **`docs/guides/getting-started.md:71` — Phase-1 module enumeration is incomplete.** The parenthetical now reads `(main, debugging, file-logging, performance, execution, root-protection, security, progress)` — 8 names. Core `ModuleBuilderControllerModule.BASIC_MODULE_KEYS` has **9** entries; **`performance-tuning-module` is missing**. The omission predates rs-04 (the list already skipped it), but this step edits exactly this enumeration for parity and `docs/guides/configuration.md` correctly treats `PERFORMANCE_MODULE_*` and `PERF_*` (performance-tuning) as separate Phase-1 families, so "performance" cannot be read as covering it. **Fix:** add `performance-tuning` to the list, e.g. `(main, debugging, file-logging, performance, performance-tuning, execution, root-protection, security, progress)`.

### Non-blocking observations

- `docs/reference/configuration/README.md` breakdown arithmetic `3 + 9 + 17 + 2 + 35 + 15 + 2 + 2 + 8 = 93` is correct but the ordering interleaves the two `2`s (performance, root-protection, security) without labels — readable enough; no change required.
- The arguments/core pointer-table row for `TERMINAL_PROGRESS_*` says "(8 vars)" — accurate.
- rs-03's env-example placements (SECURITY_TOKEN_* in `expl/environment/file-logging.env.example`, TERMINAL_PROGRESS_* in docker file-logging) are consistent with the expl/README wording added here.

## Verification commands run by reviewer

- `git rev-parse HEAD` in core → `9a6d653` (matches spec).
- env-var recount greps (above) → 137 / 93 / 40 / 4.
- `ls` of the four core doc directories → all exist with per-var pages.
- `grep` for stale counts → clean.
- `bash tools/docs/check-docs.sh` → EXIT 0.
- `git status`/`git diff` on infra-plane → docs/env/plan only, no src.

## Re-review

Required after the one-word fix to `getting-started.md` (trivial pass; everything else verified clean).
