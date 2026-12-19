# main.env — Core MainModule

Consumed by `MainModuleBuilder` during L0 bootstrap (`CoreStarter`).

| Variable | Value | Why |
|---|---|---|
| `MAIN_MODULE_IS_CUSTOM` | `true` | Parse the custom values below instead of silently falling back to pure defaults; a typo in a var name would otherwise go unnoticed. |
| `MAIN_MODULE_CORE_AUTO_START` | `true` | **Required for infra-plane.** Phase-2 modules (network, clients, vault) are only built on full bootstrap; without it the REST API does not bind `MAIN_MODULE_APP_PORT` and the service is unusable. |
| `MAIN_MODULE_APP_NAME` | `infra-plane-dev` | Application identity used in logs, remote config/report resolution, and service registration; the `-dev` suffix distinguishes this deployment in shared logs/registries. |
| `MAIN_MODULE_IS_APP_ACTIVE` | `true` | Marks the process as a live application for activity/watchdog checks (`EXECUTION_MODULE_ACTIVITY_WATCH_INTERVAL_MS` polls this). |
| `MAIN_MODULE_FAILSAFE_MODE` | `true` | Bootstrap-window survivability: while no normal terminal session exists yet, `status != 0` shutdowns are suppressed and the non-daemon terminal keep-alive engages on the failure path, so a workable operator terminal survives a `FAILED` bootstrap; re-read from the environment at failure and shutdown-call time. Once the normal terminal session starts the suppression is permanently inert by design. Core also engages the non-daemon `jvm-liveness-sentinel` thread at bootstrap whenever this flag (or `MAIN_MODULE_NEVER_TERMINATE_MODE`) parses true. |
| `MAIN_MODULE_NEVER_TERMINATE_MODE` | `false` | Suppresses every `ShutdownControllerModule.shutdown(status != 0)` for the app lifetime — no teardown, no `System.exit`; `status == 0` shutdowns are never suppressed. At bootstrap core proactively engages the non-daemon terminal keep-alive and the `jvm-liveness-sentinel` thread. Dangerous opt-in, kept off. |
| `CORE_DEFAULT_PRESET_FALLBACK` | `false` | Parsed by `ModuleBuilderControllerModule`: when `true` a failed core module build falls back to the builder's factory-default preset (WARNING logged); kept `false` so build failures fail loudly. |
