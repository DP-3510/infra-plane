# Critic review — ecosystem-correctness lens

- Initiative: `core-latest-sync`
- Plan reviewed: PLAN.md + sections/* + research/* + STATUS.md, dated 2026-12-20
- Lens: ecosystem correctness (no-code-change decision, preset/env claims,
downstream impact of `ebe964c`/`d2566ae`, step sizing/disjointness)
- Verified against: infra-plane `dev` worktree; core `origin/main` = `1f940de`
  (merge of `c8ff009`; local checkout at `c8ff009` — content identical for all
  cited files)

## Verdict: CHANGES

The core technical thesis is **correct and well-evidenced** — I re-verified
every load-bearing claim and it holds. Three precise defects need correction
before approval: one wrong path in the verification runbook, one misleading
revision expectation, and one acceptance-criterion conflict with the
`*.filled.env.example` files that the preset step will hit on day one.

## Verified-correct claims (evidence)

1. **No-code-change decision — CONFIRMED.**
   - `Main.java:27-32` bootstraps `CoreBootstrapModule` with
     `startTerminal(false)`; `Main.java:42` calls
     `ModuleManager.initTerminal(false)`; `Main.java:68` calls
     `terminal.start()`. Matches plan exactly.
   - `ModuleManager.initTerminal(boolean)` (core
     `core/src/main/java/io/github/dp3510/core/core/ModuleManager.java:1138-1153`)
     returns early when a `TerminalModule` already exists — double-checked
     outside and inside the lock. The NEVER_TERMINATE keep-alive path is safe.
   - `TerminalKeepAliveModule.ensureNonDaemonTerminalAlive()`
     (`core/.../lifecycle/TerminalKeepAliveModule.java:36-85`) creates +
     starts a non-daemon terminal and marks `KEEP_ALIVE_TERMINAL_ENGAGED`
     *before* `start()`; engaged only for NEVER_TERMINATE at bootstrap
     (`CoreStarterModule.java:177-182` region, comment at `:168-176`
     confirms FAILSAFE deliberately excluded). Verified.
   - `TerminalModule.start()` "already running" early return verified
     (`TerminalModule.java:~249-251`); the `NORMAL_TERMINAL_SESSION_ESTABLISHED`
     marker now requires `!daemonThread && !isKeepAliveTerminalEngaged()`
     (`TerminalModule.java:~296-303`, changed by `d2566ae`) — infra-plane's
     non-daemon terminal still sets it. Verified.
   - `ShutdownControllerModule.evaluateShutdownSuppression`
     (`ShutdownControllerModule.java:~199-256`): NEVER_TERMINATE suppresses
     all `status != 0` for app lifetime; FAILSAFE only while
     `isKeepAliveTerminalEngaged() || !isNormalTerminalSessionEstablished()`
     — i.e. bootstrap-window-only for infra-plane, exactly as the plan
     states. Verified.
   - `JvmLivenessSentinelModule`: non-daemon `jvm-liveness-sentinel`, 30 s
     poll, single-flight under `SENTINEL_LOCK`, exits on interrupt /
     `SHUTTING_DOWN` / `TERMINATED`, never initiates shutdown. Engaged after
     `BASIC_STARTED` when either flag parses true
     (`CoreStarterModule.java:160-164`). Verified.
   - `ModuleManager.resetForTests()` now stops the sentinel first
     (`ModuleManager.java` diff in `d2566ae`) — infra-plane's 41 test files
     calling `resetForTests()` are safe; no test pins the surefire JVM.

2. **Trust-all client claims — CONFIRMED.**
   - SEC-001 double opt-in unchanged (`TrustEveryOneHttpClientBuilder.java:25-35`).
   - `TrustEveryOneHttpClientImpl extends java.net.http.HttpClient`
     (`tools/network/TrustEveryOneHttpClientImpl.java:88`), OkHttp-backed,
     `HostnameVerifier` always-true (`:144`) — chain AND SAN/hostname bypass
     is real. Old JDK path gone.
   - `core/pom.xml:119-123`: `com.squareup.okhttp3:okhttp-jvm:5.5.1`,
     **compile scope** (no `<scope>`) → transitive; spring-boot repackage
     bundles it. infra-plane `pom.xml` has no okhttp and no dependency
     that would conflict (deps: core, jackson-databind, spring-boot-starter-
     web, mongodb-driver-sync). No native-image/AOT config exists in
     infra-plane (only jacoco `prepare-agent`) — no agent/native concerns.
   - Sole infra-plane consumer verified: `AdditionalSecrets_Loader.java:86`
     `ModuleManager.getPreferredHttpClient()` → CUSTOM→DEFAULT→TRUST_EVERY_ONE
     (`ModuleManager.java:624-633`). Return type still `HttpClient`.
     Vault fetch goes through `VaultServerAdapterModule.fetchSecrets(client,…)`
     — the trust-all client is genuinely on that path.
   - `Parse.java:285` `toSha256(String)` confirmed present at `1f940de`.

3. **Preset/env claims — CONFIRMED (spot-checked).**
   - All 9 `docker/env-presets/*/main.env` carry all 3 survivable vars
     (grep count = 3 each). `CORE_DEFAULT_PRESET_FALLBACK` and
     `MAIN_MODULE_NEVER_TERMINATE_MODE` each appear in 21 files under
     `docker/`+`expl/`; `MAIN_MODULE_FAILSAFE_MODE` in 22 — consistent with
     the inventory's claim that every `MAIN_MODULE_*` surface carries them.
   - `docker/env-presets/dev-trust-all/vault.env:20-22`: both SEC-001 flags
     `true` + `TRUST_EVERY_ONE_HTTP_CLIENT_FALLBACK_ENABLED=true`. Confirmed.
   - Stale-sha citations confirmed at cited lines: `docker/README.md:43`
     (`db1d491`), `docker/java-21/infra-plane-env/file-logging.env.example:2`
     (`db1d491`), `docs/reference/configuration/README.md:162` (`5eb98ff`),
     `docs/api/components/auth-hash-support.md:10` (`5eb98ff`),
     `docker/development/README.md:72` (`core@5eb98ff`).
   - Core env index still declares **152 variables**
     (`sdks/core/docs/reference/configuration/README.md:10`).
   - All docs/expl files cited in sections exist.

4. **Step sizing / disjointness — SOUND.** Wave 0 gate → two parallel steps
   with disjoint `touches` (`docker/`+`expl/` vs `docs/`+`CHANGELOG.md`) →
   final gate. `STATUS.md` is the only shared file and is written
   sequentially by the two expl steps. `preset-env-sync` is large in file
   count but uniformly mechanical (comments/stamps/wording, values frozen)
   with an explicit escalate-on-value-change rule — acceptable for one
   focused session.

## Findings (required corrections)

### F1 — verification.md:30 uses a nonexistent core docs path (blocking for baseline-verify)

`sections/verification.md:30` runs:
`grep -c "" /home/main/Projects/Repositories/own/sdks/core/core/docs/reference/configuration/README.md`

The actual index is at the **core repo root**:
`/home/main/Projects/Repositories/own/sdks/core/docs/reference/configuration/README.md`
(verified: `sdks/core/core/docs/...` does not exist; `sdks/core/docs/...`
does, and line 10 declares 152 variables). The baseline step's env-count
go/no-go would fail on a wrong path. **Correction:** fix the path in
verification.md §"Baseline gate" item 4 (and mirror in PLAN.md §11
baseline-verify acceptance, which cites the same file relatively — that
one is fine since it says "Core
`docs/reference/configuration/README.md`" without the extra `core/`).

### F2 — verification.md:13 mislabels the expected revision (minor, fix for clarity)

`git rev-parse origin/main` will print `1f940de90ff...` — the **merge
commit** `1f940de` ("Merge pull request #37 from DP-3510/dev"), whose
second parent is `c8ff009`. The runbook comment "expect c8ff009... (1f940de
tip)" is backwards/confusing: `c8ff009` is the dev tip that was merged,
not the tip of `origin/main`. The PLAN.md acceptance (`git rev-parse HEAD`
= `1f940de...` after `git checkout origin/main`) is correct. **Correction:**
reword verification.md:13 to "expect `1f940de...` (merge of dev `c8ff009`)".

### F3 — `*.filled.env.example` files violate the preset step's own acceptance rule (blocking ambiguity)

`docker/java-21/infra-plane-env/main.filled.env.example:35` has an
**uncommented** `MAIN_MODULE_NEVER_TERMINATE_MODE=true`, and
`docker/java-21/infra-plane-env/vault.filled.env.example:47` has an
**uncommented** `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE=true` (with
`BUILD_TRUST_EVERY_ONE_HTTP_CLIENT=true` at `:45`). These are intentional:
the file header states "Filled example — all variables set to custom
values" and the NEVER_TERMINATE comment says "Shown enabled here as the
feature example — the shipped default is false".

Yet `sections/preset-env-sync.md` "Hard rules" and PLAN.md preset-env-sync
acceptance both say: *"No uncommented `NEVER_TERMINATE_MODE=true` or
trust-all `*_OVERRIDE=true` outside `dev-trust-all/`."* As written, the
step either (a) fails its own acceptance grep, or (b) forces the
implementer to comment out values that are the documented purpose of the
`.filled` examples — a semantic change the plan elsewhere forbids ("env
VALUES should not change"). Section C's inventory mentions
`main.filled.env.example`/`vault.filled.env.example` only for "verify
comments" and never addresses this conflict.

**Correction:** explicitly whitelist `docker/java-21/infra-plane-env/*.filled.env.example`
(and any other `*.filled.*` surfaces) in the hard rule and acceptance
grep — e.g. scope the check to `*.env` non-filled files or add "except
`*.filled.env.example`, which are feature examples by design" — and add
a one-line note in section C confirming these stay uncommented. Also note
`expl/environment/*.example` and `expl/docker/*-expectations.md` contain
`TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE=true`/`NEVER_TERMINATE_MODE=true`
only inside prose/comments (verified: expl env examples comment the flag
out; `expl/README.md:37`, `expl/vault/vault-expectations.md:56`,
`expl/docker/java-21-template-expectations.md:58` are documentation
prose) — the whitelist wording should cover prose mentions too, or the
grep should be restricted to uncommented env assignments.

## Non-blocking observations

- **okhttp transitives under the Spring Boot BOM:** `okhttp-jvm` pulls
  `kotlin-stdlib`/`okio`; infra-plane's `spring-boot-starter-parent:4.2.0`
  BOM may manage kotlin-stdlib, potentially shifting its resolved
  version. Low risk (baseline `unzip -l` + optional `mvn dependency:tree`
  in verification.md already gates this), but worth one line in
  core-delta-impact §5 residual risks so the implementer checks
  `dependency:tree` output, not just jar presence.
- **`docs/2.0.0/arguments/core/README.md`** exists and is cited correctly;
  `docs/2.0.0/` footer exemption is consistent with the docs gate.
- No missed downstream impact found for `ebe964c`/`d2566ae`: no other
  okhttp consumers, no Vault-SDK okhttp path in infra-plane, no native/AOT
  surface, test-JVM pinning already handled by core's `resetForTests()`
  sentinel stop.

## Open questions

None beyond the plan's own §14 user-gate items (java-21 partial surface,
INFR_VAULT parity, perf.env recount, sentinel preset comments, boot smoke)
— all reasonable as posed.

## Recommendation

Return to planner for a targeted revision fixing F1–F3 (all small,
mechanical). After revision, a quick re-check of the three diffs suffices;
no full second critique round is required unless the planner expands scope.
