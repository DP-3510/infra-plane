# Review: rs5-01 — core resync env/example surface (core db1d491 → 5eb98ff)

- Step: rs5-01 (N1), review round 1
- Date: 2026-… (session date)
- Verdict: **APPROVED**

## Evidence inspected

- `git status --short` / `git diff` in `/home/main/Projects/Repositories/own/apps/infra-plane` (branch `dev`): exactly 27 modified files, all under `docker/` and `expl/`; no `src/`, no `docs/` prose, no unrelated edits. +191/−11.
- Core source at authorized read-only root `/home/main/Projects/Repositories/own/sdks/core` (working tree `315311e`, one docs/env-example commit past `origin/main` = `5eb98ff`; feature source files identical — verified via `git diff HEAD origin/main --stat`, only `expl/environment/*.example` differ):
  - `core/src/main/java/io/github/dp3510/core/lifecycle/ShutdownControllerModule.java:173-213` (`evaluateShutdownSuppression`): `MAIN_MODULE_NEVER_TERMINATE_MODE` checked first and suppresses every `status != 0` shutdown for app lifetime; `MAIN_MODULE_FAILSAFE_MODE` suppresses `status != 0` only while the bootstrap window is open (`isKeepAliveTerminalEngaged() || !isNormalTerminalSessionEstablished()`); `status == 0` claims the latch immediately at line 94 and is never suppressed; flags re-read from env at call time via `isShutdownModeFlagEnabled` (lines 220-242).
  - `core/src/main/java/io/github/dp3510/core/builders/ModuleBuilderControllerModule.java:430,465,485-494`: `CORE_DEFAULT_PRESET_FALLBACK` parsed with default `false`; on failed build `tryPlaceDefaultPreset` falls back to `builder.buildDefaultPreset()`.
  - `core/src/main/java/io/github/dp3510/core/modules/FileLoggingModule.java:177-187` (`ensureLogFileSuffix`): appends `.log` when the name does not already end with it (case-insensitive); applied in constructor (lines 158-161) and builder (FileLoggingModuleBuilder.java:55-57,143-145).
- Repo-wide greps (reviewer-run):
  - `git grep -niE "does not stay usable|not stay usable|unless .?Main.? is changed|still calls .?ShutdownControllerModule.shutdown.?.?1|parity/config knob"` → **zero hits** in tracked files (stale failsafe caveat fully removed from `docker/development/README.md`, all three `core-env/main.md`, and all `core-env/main.env` comment blocks).
  - `grep "NEVER_TERMINATE_MODE" docker/ expl/ | grep "=true"` → only commented occurrences (`# MAIN_MODULE_NEVER_TERMINATE_MODE=true`); **no uncommented `=true` anywhere**.
  - `git diff --check` → clean, no whitespace errors.
- `docker compose config -q` run by reviewer in all three presets: `docker/development`, `docker/production-balanced`, `docker/production-memory-bound` → all OK.
- Core docs path cited in new comments `docs/2.0.0/arguments/main/` exists in core and contains `MAIN_MODULE_FAILSAFE_MODE.md` / `MAIN_MODULE_NEVER_TERMINATE_MODE.md`.

## Checklist results

1. **Scope** — PASS. Only env/example/md files under `docker/` + `expl/`; 27 files, matching the step's declared touch domain. No `src/`, no `docs/` prose (rs5-02 scope), no unrelated edits.
2. **Semantics vs core@5eb98ff** — PASS. Every comment accurately describes core behavior: NEVER_TERMINATE flagged `DANGEROUS opt-in` / `hazard opt-in` everywhere it appears uncommented-adjacent; FAILSAFE described as bootstrap keep-alive + `status != 0` suppression "while the bootstrap window is open" and "re-read … at failure and shutdown-call time" — matches `evaluateShutdownSuppression` exactly; `status == 0` never suppressed is stated in the java-21 and deployment `.md` files. `CORE_DEFAULT_PRESET_FALLBACK` described as WARNING-logged fallback to the builder's factory-default preset — matches `tryPlaceDefaultPreset`/`buildDefaultPreset`. Stale "failsafe does not stay usable / unless `Main` is changed" caveat: zero remaining hits repo-wide.
3. **Value sanity** — PASS. All 9 `docker/env-presets/*/main.env` and all 3 deployment `core-env/main.env` ship `MAIN_MODULE_FAILSAFE_MODE=true` (consistent with pre-existing preset values), `MAIN_MODULE_NEVER_TERMINATE_MODE=false`, `CORE_DEFAULT_PRESET_FALLBACK=false`. `docker/java-21/.../main.filled.env.example` has `FAILSAFE=true`, `FALLBACK=true`, `NEVER_TERMINATE` commented with `#`; `main.env.example` has all three commented as `<boolean>`/documented. All 4 expl files ship `FAILSAFE=false`, `FALLBACK=false`, `NEVER_TERMINATE` commented.
4. **`.log` suffix comments** — PASS. Claim "core appends `.log` when missing" verified against `FileLoggingModule.ensureLogFileSuffix` (appends when missing; also already-suffixed names pass through). Six note locations confirmed: 2× java-21 file-logging examples, `expl/environment/file-logging.env.example:73-74`, and 3× deployment `core-env/debugging.env`.
5. **No fabricated vars** — PASS. All three var names exist verbatim in core source (`ShutdownControllerModule.java:185,192`; `ModuleBuilderControllerModule.java:430`) and in core's own env examples.
6. **Compose validation** — PASS (reviewer-run, see evidence).
7. **Spot checks** — PASS. env-presets block is byte-identical across all 9 files, placed after `MAIN_MODULE_APP_PORT` and before the `SERVER_PORT` comment — consistent style. expl files carry the same documented block; `execution-module.env.example` and `infra-plane-performance.env.example` correctly untouched (verified: neither contains any `MAIN_MODULE_*` assignment — only a comment mention in the former).

## Findings

None blocking.

## Non-blocking observations

- Suppression additionally requires `TerminalKeepAliveModule.ensureNonDaemonTerminalAlive()` to succeed (ShutdownControllerModule.java:202-205); comments say "suppresses … while the bootstrap window is open," which is accurate at the documented level of detail — no change needed.
- `MAIN_MODULE_NEVER_TERMINATE_MODE` subsumes `MAIN_MODULE_FAILSAFE_MODE` when both are set (core evaluates it first); not stated in the new comments, but not required for correctness.
- STATUS.md already flags that QRE presets lack the 3 new vars — out of scope here; parent should surface to user as a follow-up resync decision.

## Re-review required?

No — APPROVED as-is.
