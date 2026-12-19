# debugging.env — Core DebuggingModule + FileLoggingModule

Consumed by `DebuggingModuleBuilder` and `FileLoggingModuleBuilder`.

| Variable | Value | Why |
|---|---|---|
| `DEBUGGING_MODULE_IS_CUSTOM` / `FILE_LOGGING_IS_CUSTOM` | `true` | Honor the custom values below. |
| `DEBUGGING_MODULE_TOGGLE_TIME_HOURS` | `0` | Debug toggles never auto-expire; production runs until operator action. |
| `DEBUGGING_MODULE_INFO_OUT_PUT` | `false` | Routine INFO lines are muted — they are high-volume on a request-serving service and drown operator milestones. |
| `DEBUGGING_MODULE_MESSAGE/SECURITY/WARNING/ERROR/EXCEPTION/CORE/CORE_EVENT_OUT_PUT` | `true` | Milestones, auth events, warnings, failures, and core internals all reach the console — the operator's live signal via `docker logs`. |
| `FILE_LOGGING_ENABLED` | `true` | Durable audit trail in the mounted logs volume (`APP_LOGS_PATH=/app/logs`); container stdout alone is lost on restart. |
| `FILE_LOGGING_BASE_DIRECTORY` | `/app/logs` | Matches `APP_LOGS_PATH` in `.env` — the host `${APP_ROOT_PATH}/logs` mount. Required explicitly when enabled. |
| `FILE_LOGGING_MODE` | `PER_TYPE` | One file per log status (`info.log`, `message.log`, …) under the run directory — per-severity files are easier to rotate and grep on a long-running service than a single ALL_IN_ONE file. |
| `FILE_LOGGING_ALL_IN_ONE_FILE_NAME` / `FILE_LOGGING_CORE_EVENT_FILE_NAME` | `infra-plane-all.log` / `infra-plane-events.log` | Still parsed in PER_TYPE mode (and used by MIXED); must be valid, distinct file names — app-prefixed for attribution. |
| `FILE_LOGGING_*_OUT_PUT` | INFO `false`, rest `true` | Same verbosity split as console: milestones and above are persisted, routine INFO is not. |
| `FILE_LOGGING_TASK_LOGS_ENABLED` / `TASKS_DIRECTORY_NAME` | `true` / `task-logs` | Per-task log sessions under the base directory — post-mortem material for failed background work. |
| `FILE_LOGGING_TERMINAL_CAPTURE` / `FILE_LOGGING_TERMINAL_SESSION_FILE_NAME` | `true` / `infra-plane-session.log` | Mirrors console output + submitted input — the only record of interactive `$` commands inside the container. |
