# execution.env — Core ExecutionModule

Consumed by `ExecutionModuleBuilder`; the engine behind infra-plane's
background/task execution.

| Variable | Value | Why |
|---|---|---|
| `EXECUTION_MODULE_IS_CUSTOM` / `ENABLED` | `true` / `true` | Honor and enable the tuned values. |
| `MAX_CONCURRENCY` / `MAX_WORKLOADS` / `MAX_PARALLEL_TASKS_PER_WORKLOAD` / `MAX_CYCLES` / `QUEUE_CAPACITY` / `SHUTDOWN_DRAIN_MS` | `8` / `8` / `4` / `-1` / `1024` / `30000` | Aligned with the ecosystem production-balanced preset: 8 concurrent tasks and 4 parallel tasks per workload; workloads 8 and queue 1024 are the core defaults; `-1` cycles = unlimited; 30 s drain gives in-flight work time to finish on shutdown. |
| `EXECUTION_MODULE_FAILURE_POLICY` | commented (unset) | Unset = builder default `FAIL_FAST` — the strict choice for a service: the first task failure aborts the workload instead of silently continuing. Documented here for reference: `CONTINUE_INDEPENDENT` runs all tasks then fails loudly; `RETRY_ONCE` retries each failed task once. Uncomment only if this deployment needs different semantics. |
| `CANCELLATION_ENABLED` / `ABANDON_TIMEOUT_MS` | `true` / `30000` | Graceful shutdown relies on task cancellation; the 30 s abandon deadline prevents a hung task from blocking shutdown forever. |
| `ACTIVITY_WATCH_INTERVAL_MS` | `250` | How often the engine polls `MAIN_MODULE_IS_APP_ACTIVE`; the builder default, responsive enough for stop commands. |
| `METRICS_ENABLED` / `METRICS_LOG_INTERVAL_MS` | `true` / `60000` | Engine metrics in the log once a minute — cheap observability for task throughput. |
| `PERMIT_WAIT_ENABLED` / `PERMIT_WAIT_MILLIS` | `true` / `15000` | Tasks wait up to 15 s for execution permits instead of failing instantly — smooths bursty submissions (opt-in over the `false` default). |
