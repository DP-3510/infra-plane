# main.env — Core MainModule

Consumed by `MainModuleBuilder` during L0 bootstrap (`CoreStarter`).

| Variable | Value | Why |
|---|---|---|
| `MAIN_MODULE_IS_CUSTOM` | `true` | Parse the custom values below instead of silently falling back to pure defaults; a typo in a var name would otherwise go unnoticed. |
| `MAIN_MODULE_CORE_AUTO_START` | `true` | Required for the full bootstrap: config modules, secrets loading, HTTP clients, and the network module only run when core auto-start is on. With it on, the REST API binds `MAIN_MODULE_APP_PORT` (see `network.env`). |
| `MAIN_MODULE_APP_NAME` | `infra-plane` | Application identity used in logs, remote config/report resolution, and service registration. |
| `MAIN_MODULE_IS_APP_ACTIVE` | `true` | Marks the process as a live application for activity/watchdog checks (`EXECUTION_MODULE_ACTIVITY_WATCH_INTERVAL_MS` polls this). |
| `MAIN_MODULE_FAILSAFE_MODE` | `true` | Requested parity/config knob — note that infra-plane `Main` currently still calls `ShutdownControllerModule.shutdown(1)` on failed core bootstrap, which ultimately `System.exit`s, so the failsafe terminal does NOT stay usable today unless `Main` is changed to preserve it. |
