# Core delta 5eb98ff..1f940de — downstream impact analysis

(Researcher deliverable, persisted by orchestrator. Infra-plane resynced to
`5eb98ff` in core-resync-5; core `origin/main` is now `1f940de`.)

## Key context — what 5eb98ff already contains

infra-plane `CHANGELOG.md` records the resync to `5eb98ff` as already
including: `MAIN_MODULE_FAILSAFE_MODE`, `MAIN_MODULE_NEVER_TERMINATE_MODE`,
`CORE_DEFAULT_PRESET_FALLBACK`, `.log` suffix normalization, env surface
149→152. Core `docs/reference/configuration/README.md` still says **152
variables** — the new range adds **zero new env vars**.

## Per-commit delta

| Commit | What changed | Env/API delta | Downstream impact |
|---|---|---|---|
| 315311e, 5b9890c | Survivable-mode groundwork + docs — inside resync-5 range | none | NONE/DOCS |
| ebe964c — OkHttp trust-all | `TrustEveryOneHttpClientBuilder` now builds `TrustEveryOneHttpClientImpl` — `java.net.http.HttpClient` subclass backed by **OkHttp** (`okhttp-jvm:5.5.1`, **default compile scope** in `core/core/pom.xml:119-123`; transitives kotlin-stdlib + okio land on consumer classpath automatically; spring-boot repackage bundles them). Real fix: old JDK client only disabled chain-of-trust — HTTPS SAN/hostname verification was still enforced, so it was never truly trust-all. New impl bypasses BOTH via trust-all `X509TrustManager` + always-true `HostnameVerifier` (`TrustEveryOneHttpClientImpl.java:140-153`). | No new env vars. SEC-001 double opt-in unchanged: `BUILD_TRUST_EVERY_ONE_HTTP_CLIENT` + `TRUST_EVERYONE_HTTP_CLIENT_OVERRIDE` (`TrustEveryOneHttpClientBuilder.java:25-35`). TLS version pin via OkHttp `ConnectionSpec`. Old JDK trust-all path is GONE — no fallback; DEFAULT/CUSTOM clients remain plain JDK. | CODE (transitive compile classpath) + DOCS |
| d2566ae — liveness sentinel | New `lifecycle/JvmLivenessSentinelModule.java`: single-flight **non-daemon** `jvm-liveness-sentinel` park thread (30 s poll), engaged by `CoreStarterModule` right after `BASIC_STARTED` when `MAIN_MODULE_FAILSAFE_MODE` **or** `MAIN_MODULE_NEVER_TERMINATE_MODE` parses true (`CoreStarterModule.java:160-164`). NEVER_TERMINATE additionally engages `TerminalKeepAliveModule.ensureNonDaemonTerminalAlive()` at bootstrap (`:177-182`). Sentinel never calls `System.exit`; exits on interrupt/`SHUTTING_DOWN`/`TERMINATED` (`JvmLivenessSentinelModule.java:146-176`). New `ShutdownControllerModule.terminate()` unconditional bypass; `stop()` routes through it (`:70-90`). `TerminalModule.start()` latches `NORMAL_TERMINAL_SESSION_ESTABLISHED` only for non-daemon sessions. | No new env vars — reuses the two existing flags. New public APIs: `JvmLivenessSentinelModule.ensureSentinelEngaged()/isSentinelEngaged()`, `ShutdownControllerModule.terminate()`, `TerminalModule.ensureNonDaemon()`. | CONFIG + DOCS |
| e69f68a, c8ff009 | Tests + docs for the above | — | DOCS |

## Behavior details for consumers

- **OkHttp client semantics**: read/write/call timeouts `0 = disabled`
  (JDK parity), connectTimeout honored; redirects `NEVER`;
  `retryOnConnectionFailure(false)`; per-request timeout → `call.timeout()`
  (`TrustEveryOneHttpClientImpl.java:154-166, 439-441`). Documented
  limitations: bodies fully buffered, `sslSession()` empty, no push
  promises, cookies not applied, `proxy()` returns empty.
- **Suppression gate** (`ShutdownControllerModule.java:199-256`):
  `status != 0` evaluated outside `SHUTDOWN_LOCK`; NEVER_TERMINATE
  suppresses for app lifetime (engagement latch, not liveness check);
  FAILSAFE only during bootstrap window, needs fresh keep-alive success
  per call. `status==0`/`terminate()` never suppressed.
- **Infra-plane changes needed**: none mandatory — okhttp is compile-scope
  so it lands transitively and the boot jar repackages it. Presets may
  optionally mention the sentinel thread under FAILSAFE/NEVER_TERMINATE.

## Env-var index verification

Core `docs/reference/configuration/README.md` — **152 variables**
(line 10). Families: `MAIN_MODULE_*` (6), `CORE_DEFAULT_PRESET_FALLBACK`
(1), `DEBUGGING_MODULE_*` (10), `FILE_LOGGING_*` (18), `ROOT_PROTECTION_*`
(3), `PERFORMANCE_MODULE_*` (3), `PERF_*` (~36 incl. `PERF_MODULE_IS_CUSTOM`),
`EXECUTION_MODULE_*` (16), `SECURITY_*` (3), `TERMINAL_PROGRESS_*` (9),
`NETWORK_MODULE_*`/`SSL_*`/`mTLS_*` (Phase 2), `VAULT_*`/`MONGO_DB_*`
(Phase 2), `ClientsModule` (~27 incl. trust-all triple, retry quintet,
body-reader quadruple), env secret loaders. Core secrets: `KEY_STORE_PWD`,
`TRUST_STORE_PWD`, `NTW_VAULT_SECRET_*`.

## Open questions

1. Whether infra-plane docs/presets that describe the trust-all client as
   "trust-all" need nuance now: it truly bypasses hostname verification
   (docs may claim chain-only).
2. Whether `jvm-liveness-sentinel` thread should be documented in
   docker/ops docs (cosmetic).
