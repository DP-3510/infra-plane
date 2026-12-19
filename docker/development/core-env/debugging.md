# debugging.env — Core DebuggingModule + FileLoggingModule

Consumed by `DebuggingModuleBuilder` and `FileLoggingModuleBuilder`.

| Variable | Value | Why |
|---|---|---|
| `DEBUGGING_MODULE_IS_CUSTOM` / `FILE_LOGGING_IS_CUSTOM` | `true` | Honor the custom values below. |
| `DEBUGGING_MODULE_TOGGLE_TIME_HOURS` | `0` | Debug toggles never auto-expire; `0` keeps UTC timestamps (builder default). |
| `DEBUGGING_MODULE_*_OUT_PUT` | all `true` | **Dev preset:** every console channel on, including `INFO` (off by default) — full verbosity while developing. Expect a lot of output; mute `INFO_OUT_PUT` to quiet routine lines. |
| `FILE_LOGGING_ENABLED` | `true` | Durable audit trail in the mounted logs volume (`APP_LOGS_PATH=/app/logs`); container stdout alone is lost on restart. |
| `FILE_LOGGING_BASE_DIRECTORY` | `/app/logs` | Matches `APP_LOGS_PATH` in `.env` — the host `${APP_ROOT_PATH}/logs` mount. Mandatory when logging is enabled. |
| `FILE_LOGGING_MODE` | `ALL_IN_ONE` | One `infra-plane-dev.log` per run is the easiest to `tail -f` during development; `PER_TYPE`/`MIXED` are the alternatives. |
| `FILE_LOGGING_ALL_IN_ONE_FILE_NAME` / `FILE_LOGGING_CORE_EVENT_FILE_NAME` | `infra-plane-dev.log` / `infra-plane-dev-events.log` | App-prefixed names keep logs attributable and distinct from any production instance sharing conventions; the two names must differ (builder constraint). |
| `FILE_LOGGING_*_OUT_PUT` | all `true` | Same verbosity split as console: `INFO` included — the file log mirrors everything the console shows. |
| `FILE_LOGGING_TASK_LOGS_ENABLED` / `TASKS_DIRECTORY_NAME` | `true` / `task-logs` | Per-task log sessions under the base directory — useful for post-mortem on failed repository/service operations. |
| `FILE_LOGGING_TERMINAL_CAPTURE` / `FILE_LOGGING_TERMINAL_SESSION_FILE_NAME` | `true` / `infra-plane-dev-session.log` | Mirrors console output + submitted input — the only record of interactive `$` commands in the container; the file name must differ from the all-in-one log name (builder constraint). |
