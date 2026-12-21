# rs-03 review — env examples for new core modules

- Step: rs-03 (N1)
- Stage: env-example adoption of SecurityModule + ProgressModule + byte-size suffix notes (spec: `research/core-delta-9a6d653.md` §ADOPT item 2)
- Review round: 1 — 2026-12-18
- Verdict: **APPROVED**

## Evidence inspected (all produced independently by this reviewer)

### 1. Var names + defaults vs core@9a6d653 builders

Core repo `/home/main/Projects/Repositories/own/sdks/core` (read-only authorized root).

`builders/env/modules/SecurityModuleBuilder.java`:
- `:50` `parseInt("SECURITY_TOKEN_SECRET_LENGTH_CHARS", 32)`; `:51` `parseInt("SECURITY_TOKEN_ID_GENERATION_ATTEMPTS", 16)`; validators `:35` (>=16) and `:40` (>=1). Expl example sets `=32` / `=16` — exact match; comments state both constraints correctly.

`builders/env/modules/ProgressModuleBuilder.java` `:93-100` — all eight names and defaults verified one-by-one against `expl/environment/file-logging.env.example` additions:

| Var | Core default | Example value | Match |
|---|---|---|---|
| `TERMINAL_PROGRESS_DEFAULT_WIDTH` | 80 | 80 | yes |
| `TERMINAL_PROGRESS_MIN_WIDTH` | 13 | 13 | yes |
| `TERMINAL_PROGRESS_MIN_LINE_WIDTH` | 71 | 71 | yes |
| `TERMINAL_PROGRESS_MAX_LINE_WIDTH` | 120 | 120 | yes |
| `TERMINAL_PROGRESS_NAME_MAX_LENGTH` | 24 | 24 | yes |
| `TERMINAL_PROGRESS_DESCRIPTION_MAX_LENGTH` | 48 | 48 | yes |
| `TERMINAL_PROGRESS_BLINK_PERIOD_MS` | 500 | 500 | yes |
| `TERMINAL_PROGRESS_MAX_VISIBLE_ROWS` | 8 | 8 | yes |

Constraint comments verified: `MIN_LINE_LAYOUT_FLOOR` = `FIXED_COLUMNS_OVERHEAD(53) + MIN_BAR_WIDTH(10) + MIN_DESCRIPTION_WIDTH(8)` = **71** (`TerminalProgressLineBuilderModule.java:23-25`), so "MIN_LINE_WIDTH must be >= 71" is exact; `maxLineWidth >= minLineWidth` rule at builder `:63` matches the comment. No fabricated vars — exactly the 10 vars core parses.

### 2. Placement sanity

- Core's own env examples place `SECURITY_TOKEN_*` in `expl/environment/basic-bootstrap.env.example:43-44` and `TERMINAL_PROGRESS_*` in `core expl/environment/file-logging.env.example:74-81` — implementer's claim of mirroring core placement is accurate. infra-plane's `expl/environment/file-logging.env.example` already hosts other Phase-1 BASIC knobs (`MAIN_MODULE_*`, `DEBUGGING_MODULE_*`) and is the minimal Phase-1-only scenario file, so hosting both new BASIC-module families there is consistent.
- Docker side: `main.env.example` gets commented `# SECURITY_TOKEN_*=<integer>` placeholders; `file-logging.env.example` gets commented `# TERMINAL_PROGRESS_*=<integer>` x8 — commented-placeholder convention for optional core knobs is respected (same style as the existing commented optional vars in `vault.env.example`). Placement rationale (progress UI relates to terminal session capture already covered in that file) is sound; docker has no dedicated security/progress env files, unlike core's `docker/java-21/core-env/{security,progress}.env.example` — infra-plane's coarser per-feature split makes the chosen hosts reasonable.
- Byte-size notes: `Parse.toBytes` (`Parse.java:126-213`) confirmed — suffix uppercased (`:146`) so KB/MB/GB are case-insensitive; multipliers 1000 / 1000² / 1000³ (`:152-157`) = decimal-1000, NOT 1024; plain suffix-less value parses as strict `long` bytes (`:164-179`). The "512MB = 512000000" example in all three notes is arithmetically correct.
- Coverage completeness: `grep parseBytes` across core builders yields exactly 5 vars — `HTTP_RESPONSE_MAX_BODY_BYTES`, `HTTP_RESPONSE_AGGREGATE_MAX_BODY_BYTES` (`ClientsModuleBuilder.java:152,154`), `PERF_NON_HEAP_WARNING_BYTES`, `PERF_DIRECT_MEMORY_WARNING_BYTES`, `PERF_ALLOCATION_RATE_WARNING_BYTES_PER_SEC` (`PerformanceTuningModuleBuilder.java:99-102`). All five sit under the annotated sections in `expl/environment/vault-secrets.env.example`, `docker/java-21/infra-plane-env/vault.env.example`, and `docker/java-21/infra-plane-env/perf.env.example`. No byte-sized var was missed; `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` correctly untouched (entry count, per spec).
- expl has no perf env file (`infra-plane-performance.env.example` contains only `INFRA_PLANE_*` vars) — docker `perf.env.example` is the only perf file, matching the spec's "perf env file".

### 3. Docs gate

- Ran `bash tools/docs/check-docs.sh` myself → markdownlint 0 issues, links OK, mermaid OK, freshness OK → **exit 0**.

### 4. Scope / tree cleanliness

- `git status --short` → exactly 6 modified files, all env examples: `expl/environment/{file-logging,vault-secrets}.env.example`, `docker/java-21/infra-plane-env/{file-logging,main,perf,vault}.env.example`. `git diff` inspected in full — comments + var lines only, no value changes to existing vars.
- Zero `src/` or `docs/` edits (docs counts/pointer tables correctly deferred to rs-04). `plan/` is gitignored (`!! plan/`), so STATUS/review updates do not dirty the tree.

## Findings

None blocking.

## Non-blocking observations

- In docker `perf.env.example` the note says "The `*_BYTES` knobs" while `PERF_ALLOCATION_RATE_WARNING_BYTES_PER_SEC` ends in `_PER_SEC`; it is byte-denominated and sits in the annotated section, so the phrasing is acceptable — a "`*_BYTES*` knobs" wording would be marginally more precise. Cosmetic only.
- Docker splits the two families across `main.env.example` (security) and `file-logging.env.example` (progress) while expl puts both in one file — a mild asymmetry, but each docker host is defensible and the spec only mandated the `docker/java-21/infra-plane-env` directory.

## Follow-up

No further review pass required for rs-03.
