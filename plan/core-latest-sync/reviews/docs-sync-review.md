# Review — docs-sync (core-latest-sync)

- Step: `docs-sync` (stage `docs`, review round 1)
- Date: 2026-12-20
- Reviewer: independent reviewer subagent
- Verdict: **APPROVED**

## Evidence inspected

- Working-tree diff: `git diff -- docs/ CHANGELOG.md` — 13 files,
  +108/−35. Scope is exactly `docs/**` + `CHANGELOG.md`; docker/+`expl/`
  changes belong to the parallel `preset-env-sync` step and were excluded.
- Core source (read-only, worktree `c8ff009`, trees identical to
  `origin/main` `1f940de` per baseline-verify):
  - `TrustEveryOneHttpClientImpl.java:140-153` — OkHttp builder with
    `hostnameVerifier` returning `true` for every host; comment confirms
    the JDK client's `setEndpointIdentificationAlgorithm("")` was a no-op
    and this is the real SAN/hostname bypass.
  - `CoreStarterModule.java:146-182` — sentinel engaged via
    `JvmLivenessSentinelModule.ensureSentinelEngaged()` immediately after
    `BASIC_STARTED` when either `MAIN_MODULE_FAILSAFE_MODE` or
    `MAIN_MODULE_NEVER_TERMINATE_MODE` parses true; NEVER_TERMINATE
    additionally calls `TerminalKeepAliveModule.ensureNonDaemonTerminalAlive()`
    at bootstrap; FAILSAFE keep-alive stays failure-path only.
  - `ShutdownControllerModule.java:199-256` — NEVER_TERMINATE suppresses
    every `status != 0` for the app lifetime; FAILSAFE suppresses only
    while `isKeepAliveTerminalEngaged() || !isNormalTerminalSessionEstablished()`
    (`:219-221`) — i.e. bootstrap-window only, inert after a normal
    terminal session.
  - `JvmLivenessSentinelModule.java:29-30,57-86,146-176` — non-daemon
    `jvm-liveness-sentinel` thread, 30 s poll, exits on interrupt or
    `SHUTTING_DOWN`/`TERMINATED`, never initiates shutdown.
  - `ModuleManager.java:1138-1151` — `initTerminal(false)` returns early
    when a `TerminalModule` already exists (keep-alive path).
  - `Parse.java:285` — `toSha256(String)` still present; the
    `auth-hash-support.md` citation update to `1f940de` is correct.
  - Core index `docs/reference/configuration/README.md:10` declares 152
    variables; `find .../variables -mindepth 2 -name '*.md' ! -name
    'README.md' | wc -l` → **152**. Delta added zero env vars.
- Reviewer-run sweeps:
  - `grep -rniE "non-daemon|keeps the JVM|daemon thread" docs/` — 24 hits;
    every absolute claim now carries the sentinel/second-pin qualification
    or is a bare non-absolute mention (`boot-sequence.md:35` mermaid label,
    `docs/2.0.0/getting-started.md:105` startup-order line). No stale
    carrier missed.
  - `grep -rniE "TRUST_EVERY_ONE|trust-all|trust every" docs/` — only
    carriers are `guarantees-registry.md:39` and
    `docs/2.0.0/arguments/core/README.md:62-67`, both updated with the
    hostname/SAN-bypass nuance.
  - `grep -rniE "FAILSAFE|NEVER_TERMINATE" docs/` — all carriers qualified;
    `docs/architecture/README.md` + `module-orientation.md` have no
    lifecycle/keep-alive prose needing the nuance (verify-only confirmed).
- `bash tools/docs/check-docs.sh` — run by reviewer, exit 0
  (markdownlint 148 files 0 issues, links OK, mermaid OK 16 blocks,
  freshness OK).
- Compose cross-check: `docker/java-21/docker-compose.yml` now lists
  **11** `env_file` path entries (`main`, `mongodb`, `collections`,
  `secrets`, `vault`, `network`, `clients`, `infra-plane`, `file-logging`,
  `execution`, `perf`) — the `docs/guides/integration/docker.md`
  "eleven application environment groups" claim is true at acceptance
  (preset-env-sync landed in parallel).

## Per-criterion results

1. **Claims vs core `1f940de`** — all verified: trust-all bypass wording
   (chain AND SAN/hostname), sentinel engagement point and flag coverage,
   FAILSAFE bootstrap-window-only suppression, NEVER_TERMINATE lifetime
   suppression + keep-alive, 152-var count and `5eb98ff`→`1f940de`
   citation updates. PASS.
2. **JVM-alive sweep** — executed independently; every hit accurate under
   the two-pin reality; sentinel correctly described as second non-daemon
   pin when survivable flags are on. PASS.
3. **Inventory completeness** — every file in `sections/docs-sync.md`
   covered: counts/pointers/stamps (`reference/configuration/README.md`,
   `guides/configuration.md`, `2.0.0/arguments/core/README.md`,
   `auth-hash-support.md`, `integration/docker.md`), JVM-alive carriers
   (`boot-sequence.md`, `terminal.md`, `getting-started.md`,
   `2.0.0/components/README.md`, `guarantees-registry.md`), survivable
   narrative (`2.0.0/getting-started.md`, `boot-sequence.md`,
   `known-issues.md` design-constraint note added), trust-all/SEC-001
   (`guarantees-registry.md:39`, `2.0.0/arguments/core/README.md`).
   Verify-only files (`migration.md:44`, `secrets-management.md:52`,
   `arguments/README.md:62`, `reference/README.md`) confirmed unchanged
   and still accurate. Footers `2.0.0-beta-01 — 2026-12-20` on all touched
   evergreen pages; `docs/2.0.0/**` carries no footers (exemption
   respected — `grep "Last verified" docs/2.0.0/` empty). PASS.
4. **CHANGELOG** — entry at `CHANGELOG.md:70-83` under `### Added`,
   mirrors resync-5 entry style; claims accurate (OkHttp trust-all,
   sentinel, keep-alive, FAILSAFE window, 152 unchanged, no infra-plane
   code changes). PASS.
5. **check-docs.sh** — green (reviewer-run). PASS.
6. **docker.md eleven-group claim** — compose now has 11 env_file entries;
   no wave-gate dependency remains. PASS.
7. **Diff scope** — `docs/**` + `CHANGELOG.md` only. PASS.

## Findings

None blocking.

## Non-blocking observations

- `docs/guides/configuration.md:62-64` compresses the FAILSAFE condition
  to "only while no normal terminal session exists — or a keep-alive
  session is engaged". The code is
  `isKeepAliveTerminalEngaged() || !isNormalTerminalSessionEstablished()`
  (`ShutdownControllerModule.java:219-221`); the doc phrasing is terse but
  matches the plan's stated semantics and the deviation is logged in
  STATUS.md. Acceptable.
- `docs/architecture/boot-sequence.md` says `initTerminal(false)` "finds
  the terminal already running and no-ops" under NEVER_TERMINATE —
  precisely it finds the `TerminalModule` already registered
  (`ModuleManager.java:1141-1142`); the keep-alive path also starts it.
  Substantively correct.

## Re-review

Not required — no changes requested.
