# execution.env — Core ExecutionModule

Consumed by `ExecutionModuleBuilder`; the engine the infra-plane
saved-entities reload/purge workloads run through.

| Variable | Value | Why |
|---|---|---|
| `EXECUTION_MODULE_IS_CUSTOM` / `ENABLED` | `true` / `true` | Honor and enable the tuned values. |
| `MAX_CONCURRENCY` / `MAX_WORKLOADS` / `MAX_PARALLEL_TASKS_PER_WORKLOAD` | `8` / `8` / `4` | Aligned with the ecosystem production-balanced preset — dev runs share the same ceilings; all values satisfy the builder minimums (>= 1). |
| `MAX_CYCLES` / `QUEUE_CAPACITY` / `SHUTDOWN_DRAIN_MS` | `-1` / `1024` / `30000` | Unlimited cycles (builder default), queue at the preset value (>= 1), 30 s drain so in-flight tasks finish on shutdown. |
| `EXECUTION_MODULE_FAILURE_POLICY` | commented (unset) | Unset = builder default `FAIL_FAST`. Documented here for reference: `CONTINUE_INDEPENDENT` runs all tasks then fails loudly; `RETRY_ONCE` retries each failed task once. Uncomment only if a dev workflow needs it. |
| `CANCELLATION_ENABLED` / `ABANDON_TIMEOUT_MS` | `true` / `30000` | Graceful stop relies on task cancellation; 30 s abandon deadline prevents hung tasks from blocking shutdown forever. |
| `ACTIVITY_WATCH_INTERVAL_MS` | `250` | Builder default; how often the engine polls `MAIN_MODULE_IS_APP_ACTIVE` — responsive enough for stop commands (must be >= 50). |
| `METRICS_ENABLED` / `METRICS_LOG_INTERVAL_MS` | `true` / `5000` | Engine metrics in the log every 5 s — tighter than the 60 s default for dev visibility into task throughput/failures. |
| `PERMIT_WAIT_ENABLED` / `PERMIT_WAIT_MILLIS` | `true` / `15000` | Tasks wait up to 15 s for execution permits instead of failing instantly — smooths bursty dev submissions (aligned with the ecosystem preset; builder default is disabled/30000 ms). |
