# execution.env — Core ExecutionModule

Consumed by `ExecutionModuleBuilder`; infra-plane's background workload
execution routes through this engine.

| Variable | Value | Why |
|---|---|---|
| `EXECUTION_MODULE_IS_CUSTOM` / `ENABLED` | `true` / `true` | Honor and enable the tuned values. |
| `MAX_CONCURRENCY` / `MAX_WORKLOADS` / `MAX_PARALLEL_TASKS_PER_WORKLOAD` | `4` / `4` / `2` | Aligned with the ecosystem memory-bound preset — lower ceilings than `production-balanced` (8/8/4); all values must be >= 1. |
| `MAX_CYCLES` / `QUEUE_CAPACITY` / `SHUTDOWN_DRAIN_MS` | `-1` / `512` / `15000` | `-1` = unlimited cycles (builder default); queue halved vs `production-balanced` to bound buffered tasks on a small host (>= 1); 15 s drain (>= 0). |
| `FAILURE_POLICY` | commented (unset) | Unset = builder default `FAIL_FAST` — one failed workload stops the engine. Documented here for reference: `CONTINUE_INDEPENDENT` runs all tasks then fails loudly; `RETRY_ONCE` retries each failed task once. Uncomment only if this deployment needs different semantics. |
| `CANCELLATION_ENABLED` / `ABANDON_TIMEOUT_MS` | `true` / `30000` | Graceful shutdown relies on task cancellation; 30 s abandon deadline prevents hung tasks from blocking shutdown forever (>= 0). |
| `ACTIVITY_WATCH_INTERVAL_MS` | `250` | How often the engine polls `MAIN_MODULE_IS_APP_ACTIVE`; builder default, responsive enough for lifecycle commands (>= 50). |
| `METRICS_ENABLED` / `METRICS_LOG_INTERVAL_MS` | `true` / `60000` | Engine metrics in the log once a minute — cheap observability for workload throughput (>= 0). |
| `PERMIT_WAIT_ENABLED` / `PERMIT_WAIT_MILLIS` | `true` / `15000` | Tasks wait up to 15 s for execution permits instead of failing instantly — smooths bursty submission under the concurrency ceiling (>= 0). |
