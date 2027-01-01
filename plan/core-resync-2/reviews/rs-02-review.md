# rs-02 review — docs/env parity for new core knobs

- Step: rs-02 (N1)
- Stage: docs/env parity for new core knobs (spec: `research/core-api-delta.md` §"New env vars")
- Review round: 1 — 2026-12-18
- Verdict: **APPROVED**

## Evidence inspected (all produced independently by this reviewer)

### 1. Independent env-var recount against core@6ad3f52

Repo `/home/main/Projects/Repositories/own/sdks/core` at `6ad3f52cfc0e` (verified `git log -1`).

- Grepped all `environment.parse*("NAME", ...)` call sites under `core/src/main/java` (`builders/env/modules/*.java` + `loaders/env/secrets/*.java`): **127 unique variable names**.
- Per-file counts match the implementer's phase split exactly:
  - Phase-1 (always parsed): Main 3, Debugging 9, FileLogging 17, PerformanceModule 2, PerformanceTuning 35, Execution 15, RootProtection 2 → **83**.
  - Phase-2 (`MAIN_MODULE_CORE_AUTO_START=true`): Network 10, Vault 4, Clients 26 → **40**.
  - Secrets loaders: NetworkSecrets 2 (`KEY_STORE_PWD`, `TRUST_STORE_PWD`) + VaultSecrets 2 (`NTW_VAULT_SECRET_PATH`, `NTW_VAULT_SECRET_TOKEN`) → **4**.
  - 83 + 40 + 4 = **127**. Claim verified.
- Caveat found during recount: `mTLS_ENABLED` uses a lowercase `m`, so an uppercase-only regex undercounts Network at 9; the correct count is 10. The implementer's 10 is right.

### 2. Spot-check of newly documented vars vs core builders (≥8 required, 14 checked)

Verified in `builders/env/modules/ClientsModuleBuilder.java` / `ExecutionModuleBuilder.java` / `modules/ClientsModule.java`:

| Var | Core default | Doc/example value | Match |
|---|---|---|---|
| `HTTP_BODY_READER_POOL_SIZE` | 4 (`ClientsModule.DEFAULT_HTTP_BODY_READER_POOL_SIZE`) | 4 | yes |
| `HTTP_BODY_READER_QUEUE_CAPACITY` | 256 | 256 | yes |
| `HTTP_BODY_READER_WAIT_ENABLED` | false | false | yes |
| `HTTP_BODY_READER_WAIT_MILLIS` | 0 | 0 | yes |
| `HTTP_REQUESTS_RETRY_{DELAY,BACKOFF_BASE,BACKOFF_MAX,JITTER}_MS` | 0 | 0 | yes |
| `HTTP_REQUESTS_RETRYABLE_FAILURE_STAGES` | `""` | empty | yes |
| `HTTP_REQUESTS_RETRY_NON_IDEMPOTENT_METHODS` | false | false | yes |
| `HTTP_RESPONSE_{,AGGREGATE_}MAX_BODY_BYTES` | 1073741824 | 1073741824 | yes |
| `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE` | false | false | yes |
| `EXECUTION_MODULE_PERMIT_WAIT_ENABLED` | false | false | yes |
| `EXECUTION_MODULE_PERMIT_WAIT_MILLIS` | 30000 | 30000 | yes |
| `EXECUTION_MODULE_METRICS_ENABLED` / `METRICS_LOG_INTERVAL_MS` | true / 60000 | present in pointer table/notes | yes |

Semantics claims also verified in `tools/network/NetworkRequestSenderModule.java:612-650` ("zero/empty = not configured → every classified stage retryable") and `:316` (non-idempotent retry gated on the opt-in flag) — the env-example comments are accurate.

### 3. Docs consistency

- `docs/reference/configuration/README.md`: 122→127, breakdown rewritten as "counted from the core call sites at core `6ad3f52`" (correctly stops citing core's own stale "122" doc), family counts 83/40, `EXECUTION_MODULE_*` 13→15, HTTP clients 23→26 with `HTTP_BODY_READER_*` family.
- `docs/guides/configuration.md`: same updates (127, 83/40, 15, 26).
- `docs/reference/README.md`: 122→127.
- `docs/2.0.0/arguments/core/README.md`: ClientsModule pointer row gained the three new `HTTP_BODY_READER_*` vars; new notes bullets cover `PERMIT_WAIT_*`/`METRICS_*`, non-idempotent retry opt-in, and body-reader backpressure.
- `expl/README.md`: "thirteen"→"fifteen"; vault-secrets section now mentions the HTTP request-policy block.
- Grep for stale values across `docs/`, `expl/`, `docker/`: no remaining `122`, `thirteen`, `13 vars`, or `23 vars` references (the two `37` hits are REST-endpoint counts, unrelated).

### 4. Env example files

- `expl/environment/execution-module.env.example`: now lists all **15** unique `EXECUTION_MODULE_*` vars (verified by extraction); new `PERMIT_WAIT_*` pair commented at shipped defaults.
- `docker/java-21/infra-plane-env/execution.env.example`: same pair as `<placeholder>` lines, consistent with that file's style.
- `expl/environment/vault-secrets.env.example` + `docker/java-21/infra-plane-env/vault.env.example`: commented HTTP request-policy block with correct defaults. Placement is defensible — neither `expl/environment/` nor `docker/java-21/infra-plane-env/` has a dedicated clients env file, and these knobs govern the Vault fetch path (the files already hosted `HTTP_REQUESTS_TIME_OUT_MS` / `BUILD_*_HTTP_CLIENT`).
- Already-complete families spot-verified: `FILE_LOGGING_*`/`CORE_EVENT_*` = 17 unique vars across expl+docker examples; `PERF_*`+`PERFORMANCE_MODULE_*` = 37 (35+2) in docker `perf.env.example` + expl perf file. No change needed — implementer's claim holds.

### 5. Docs gate

- Ran `bash tools/docs/check-docs.sh` myself → markdownlint 0 issues, links OK, mermaid OK, freshness OK → **exit 0**.

### 6. No src/ changes

- `git status --short infra-plane/src/` → empty. All modified files are docs/expl/docker/pom (pom + rs-01 doc edits predate this step).

## Findings

None blocking.

## Non-blocking observations

- core's own `docs/reference/configuration/README.md` still claims "122 variables" — stale in the read-only core repo; correctly flagged by the implementer for the orchestrator rather than worked around. infra-plane docs now cite the call-site count at `6ad3f52`, which is the accurate source.
- Minor style nit: in `docker/java-21/infra-plane-env/vault.env.example` the pre-existing commented vars use `#VAULT_PROTOCOL` (no space) while the new block uses `# HTTP_...` (space after `#`). Cosmetic only; the expl file consistently uses `# VAR=`.
- `docs/2.0.0/arguments/core/README.md` is a pointer table, so the new vars are covered by family globs/rows rather than per-var lines — consistent with the file's existing convention.

## Follow-up

No further review pass required for rs-02. Recommend proceeding to verify-03.
