# core-delta-impact — verified interaction analysis (core `5eb98ff..1f940de`)

Planner-verified against core `origin/main` = `1f940de`
(`/home/main/Projects/Repositories/own/sdks/core`) and infra-plane `dev`
(`Main.java`, `AdditionalSecrets_Loader.java`). This is the evidence base for
the "no code change" decision; reviewers should re-verify the cited lines.

## 1. Env surface — unchanged at 152

Core `docs/reference/configuration/README.md:10` still declares **152
variables**. The delta adds zero env vars; the only env-adjacent change is
`315311e` documenting `MAIN_MODULE_NEVER_TERMINATE_MODE` +
`CORE_DEFAULT_PRESET_FALLBACK` in core's own env examples (vars themselves
landed in the resync-5 range). Infra-plane parses only its own 17 vars;
**no infra-plane code reads core env vars directly**
(research/infra-plane-env-inventory.md §1).

## 2. Trust-all HTTP client — semantics change, API unchanged

- `core/.../builders/clients/TrustEveryOneHttpClientBuilder.java:25-35`:
  SEC-001 double opt-in unchanged — build refused unless BOTH
  `BUILD_TRUST_EVERY_ONE_HTTP_CLIENT` and
  `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE` are true.
- `TrustEveryOneHttpClientBuilder.java:~44-56`: now constructs
  `TrustEveryOneHttpClientImpl` (OkHttp-backed). Comment in source states
  the fix explicitly: the old JDK `HttpClient` always enforced HTTPS
  SAN/hostname verification, so `setEndpointIdentificationAlgorithm("")`
  was a no-op — the client was never really trust-all. The new impl bypasses
  chain AND hostname verification.
- `core/core/pom.xml:119-123`: `okhttp-jvm:5.5.1` at **default compile
  scope** → transitively on infra-plane's classpath; spring-boot repackage
  bundles it. No `infra-plane/pom.xml` change (dep stays
  `io.github.dp-3510:core:2.0.0-beta-01-SNAPSHOT`).
- Old JDK trust-all path is GONE — no fallback; DEFAULT/CUSTOM clients
  remain plain JDK.
- infra-plane's only consumer: `AdditionalSecrets_Loader`
  (`infra-plane/src/main/java/io/github/dp3510/infra_plane/loaders/remote/
  AdditionalSecrets_Loader.java:86`) calls
  `ModuleManager.getPreferredHttpClient()` — CUSTOM→DEFAULT→TRUST_EVERY_ONE
  fallback order unchanged (`core/.../core/ModuleManager.java:624-633`).
  Return type is still `java.net.http.HttpClient` (the impl subclasses it).
- **Test decision**: NO new infra-plane test. Rationale: (a) no infra-plane
  code changed; (b) `AdditionalSecrets_LoaderTest` already covers the
  preferred-client order/fallback with a stub `HttpClient` — unaffected;
  (c) the OkHttp impl itself is covered by core's
  `TrustEveryOneHttpClientImplTest`. The only behavioral delta is *which*
  TLS checks are bypassed inside core's client — core-owned, core-tested.
- Doc nuance required wherever trust-all is described: it now bypasses
  hostname/SAN verification too (stronger warning warranted, SEC-001
  wording stays accurate but "disables certificate validation" understates
  it).

## 3. JvmLivenessSentinelModule — engaged, invisible to shutdown

`core/.../lifecycle/JvmLivenessSentinelModule.java`:

- Non-daemon thread `jvm-liveness-sentinel`, 30 s poll
  (`:29-30,73-78`); single-flight under `SENTINEL_LOCK` (`:57-86`).
- Engaged by `CoreStarterModule` immediately after `BASIC_STARTED` when
  `MAIN_MODULE_FAILSAFE_MODE` **or** `MAIN_MODULE_NEVER_TERMINATE_MODE`
  parses true (`CoreStarterModule.java:160-164`) — covers both the
  `CoreBootstrapModule` and direct `CoreStarterModule` paths.
- NEVER_TERMINATE additionally calls
  `TerminalKeepAliveModule.ensureNonDaemonTerminalAlive()` at bootstrap
  (`CoreStarterModule.java:177-182`); FAILSAFE deliberately does NOT
  (failure-path only, `:168-176` comment).
- Sentinel never calls `System.exit`/shutdown; exits on interrupt or
  `SHUTTING_DOWN`/`TERMINATED` (`:146-176`). `shutdown(0)`, `$ terminate`,
  `$ g-stop`, `Runtime.halt` unaffected.

## 4. infra-plane interaction — verified line-by-line

Boot order in `infra-plane/.../Main.java`:

1. `CoreBootstrapModule.builder().startTerminal(false).build().start()`
   (`Main.java:27-32`) → runs `CoreStarterModule`.
   - `NEVER_TERMINATE=true`: sentinel engaged AND
     `ensureNonDaemonTerminalAlive()` creates + starts a non-daemon
     `TerminalModule` and sets `KEEP_ALIVE_TERMINAL_ENGAGED`
     (`TerminalKeepAliveModule.java:36-85`). `terminal.start()` is
     non-blocking (spawns `terminal-thread`,
     `TerminalModule.java:283-292`) so core bootstrap does NOT hang.
   - `FAILSAFE=true` only: sentinel engaged; no keep-alive.
2. `ModuleManager.initTerminal(false)` (`Main.java:42`):
   - NEVER_TERMINATE path → terminal already exists → `initTerminal`
     returns immediately (`ModuleManager.java:1138-1146` null-check before
     and inside the lock). The keep-alive terminal is already non-daemon.
   - Other paths → builds non-daemon terminal (spring-lifecycle work).
3. L2 bootstrap registers commands via `terminal.placeCommand` on the
   existing `TerminalModule`'s command registry — works identically whether
   the terminal was created by keep-alive or by `initTerminal(false)`.
4. `terminal.start()` (`Main.java:68`):
   - NEVER_TERMINATE path → "already running" early return
     (`TerminalModule.java:251-252`, success `data=false`); Main ignores
     the result — fine.
   - Other paths → real start; non-daemon +
     `!isKeepAliveTerminalEngaged()` → sets
     `NORMAL_TERMINAL_SESSION_ESTABLISHED`
     (`TerminalModule.java:296-303`).

Shutdown-suppression semantics (`ShutdownControllerModule.
evaluateShutdownSuppression`, `:199-256`):

- `NEVER_TERMINATE_MODE=true` → suppresses every `status != 0` shutdown for
  the app lifetime; keep-alive re-invoked per call, already-engaged session
  suffices. **Unchanged conclusion: infra-plane's `Main` `shutdown(1)`
  calls are suppressed for the app lifetime — as documented.**
- `FAILSAFE_MODE=true` → suppresses only while
  `isKeepAliveTerminalEngaged() || !isNormalTerminalSessionEstablished()`.
  For infra-plane this means: protects the window between core bootstrap
  and `terminal.start()` at `Main.java:68` — i.e. core/L2 bootstrap
  failures routed through `shutdown(1)` (`Main.java:36,49,57,64,72`).
  Once the terminal session starts, FAILSAFE is permanently inert **by
  design**. Docs must describe it as bootstrap-window survivability, not
  session-long.
- Sentinel adds JVM pinning during that same window (and for NEVER_TERMINATE
  for app lifetime) even if all other threads are daemon — belt-and-braces
  with the non-daemon terminal.

**Conclusion: zero production-code changes.** All deltas are consumed
through unchanged core APIs (`getPreferredHttpClient`, env flags re-read by
core, `initTerminal`, `placeCommand`, `shutdown`).

## 5. Residual risks / things the verify step must confirm

- okhttp/okio/kotlin-stdlib actually bundled in the built jar
  (`unzip -l infra-plane/target/*.jar`).
- `Parse.java:285` `toSha256(String)` citation still correct at `1f940de`
  (delta touched no `Parse.java`, but confirm).
- `perf.env.example` recount vs core index (research suspected ~30 vs 36
  drift; planner recount shows ~36 `PERF_*` names — likely stale note;
  completeness critic confirmed 36).
- okhttp transitives under the Spring Boot BOM: `okhttp-jvm` pulls
  `kotlin-stdlib`/`okio`; infra-plane's `spring-boot-starter-parent:4.2.0`
  BOM may manage `kotlin-stdlib`, potentially shifting its resolved
  version. Low risk — the baseline `dependency:tree` check
  (verification.md §baseline item 3) records resolved versions; flag only
  on an unexpected downgrade/conflict.
- Any preset surface that documents trust-all as "chain-only" or
  "certificate validation" needs the hostname-bypass nuance.
