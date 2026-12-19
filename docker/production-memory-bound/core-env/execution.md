# execution.env — Core ExecutionModule

Consumed by `ExecutionModuleBuilder`; infra-plane's background workload
execution routes through this engine.

| Variable | Value | Why |
|---|---|---|
| `EXECUTION_MODULE_IS_CUSTOM` / `ENABLED` | `true` / `true` | Honor and enable the tuned values. |
| `MAX_CONCURRENCY` / `MAX_WORKLOADS` / `MAX_PARALLEL_TASKS_PER_WORKLOAD` | `4` / `8` / `2` | Same ceilings as `production-balanced` — this preset does NOT lower execution limits; the RAM savings come from the heap cap, caches, and batch sizes documented elsewhere. Values identical across presets; all must be >= 1. |
| `MAX_CYCLES` / `QUEUE_CAPACITY` / `SHUTDOWN_DRAIN_MS` | `-1` / `1024` / `10000` | `-1` = unlimited cycles (builder default); queue at the builder default 1024 (>= 1); 10 s drain matches `production-balanced` (development uses 15000) so shutdown does not stall (>= 0). |
| `FAILURE_POLICY` | `FAIL_FAST` | Core default failure semantics, kept explicit: one failed workload stops the engine. Switch to `CONTINUE_INDEPENDENT` (run-all-then-fail) or `RETRY_ONCE` if the workload mix needs it — all three are valid enum values. |
| `CANCELLATION_ENABLED` / `ABANDON_TIMEOUT_MS` | `true` / `30000` | Graceful shutdown relies on task cancellation; 30 s abandon deadline prevents hung tasks from blocking shutdown forever (>= 0). |
| `ACTIVITY_WATCH_INTERVAL_MS` | `250` | How often the engine polls `MAIN_MODULE_IS_APP_ACTIVE`; builder default, responsive enough for lifecycle commands (>= 50). |
| `METRICS_ENABLED` / `METRICS_LOG_INTERVAL_MS` | `true` / `60000` | Engine metrics in the log once a minute — cheap observability for workload throughput (>= 0). |
| `PERMIT_WAIT_ENABLED` / `PERMIT_WAIT_MILLIS` | `true` / `15000` | Tasks wait up to 15 s for execution permits instead of failing instantly — smooths bursty submission under the concurrency ceiling (>= 0). |
