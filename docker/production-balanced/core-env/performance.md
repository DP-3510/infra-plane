# performance.env — Core PerformanceTuningModule + stats logging

Consumed by `PerformanceTuningModuleBuilder` (`PERF_*`) and
`PerformanceModuleBuilder` (`PERFORMANCE_MODULE_*`).

**Profile rationale:** Balanced thresholds aligned with the ecosystem
preset convention — moderate heap thresholds and worker pool for a typical
production host; cleanup and GC auto-request stay enabled, and the
adaptive engine is ON.

| Variable group | Value | Why |
|---|---|---|
| `*_IS_CUSTOM` | `true` | Honor the tuned values. |
| `PERF_MAX_REAL_CORES` | `0` | 0 = use the JVM/runtime-visible core count — correct inside a container where cgroup limits decide. |
| `PERF_RESERVED_CORES` / `PERF_MAX_WORKER_THREADS` / `PERF_DEFAULT_WORKER_PRIORITY` | `1` / `32` / `5` | Reserve 1 core for IO/GC; 32 workers covers request peaks on a typical production host (aligned with the ecosystem preset convention); priority 5 is the neutral default. |
| `PERF_HEAP_WARNING_PERCENT` / `CRITICAL_PERCENT` | `75` / `90` | Warning < critical is a builder constraint; on a 4 g heap (`JAVA_OPTS=-Xmx4g`) the pair warns with enough lead time before the critical band; aligned with the ecosystem preset convention. |
| `PERF_NON_HEAP_WARNING_BYTES` / `DIRECT_MEMORY_WARNING_BYTES` | `512MB` / `256MB` | Byte-size knobs accept `KB`/`MB`/`GB` suffixes; sized to expected metaspace/direct-buffer use on a balanced host. |
| `PERF_MEMORY_PRESSURE_CHECK_INTERVAL_MS` / `ALLOCATION_RATE_WARNING_BYTES_PER_SEC` | `3000` / `64MB` | Pressure sampled every 3 s; 64 MB/s allocation-rate warning catches runaway allocation early without false positives on normal traffic. |
| `PERF_CLEANUP_AFTER_BATCH/TASK/CYCLE` / `HEAP_PERCENT_THRESHOLD` | `true` / `75` | Proactive cleanup after units of work keeps heap flat on a long-running service; threshold sits at the warning percent. |
| `PERF_EXPLICIT_GC_ENABLED` / `TEMP_RESOURCE_SWEEP_ENABLED` | `false` / `true` | Explicit `System.gc()` is avoided (pause cost); temp-resource sweep is cheap and safe. |
| `PERF_GC_*` | monitor + notification + auto-request on | Auto-requested GC at 80 % heap (between warning 75 and critical 90) with 45 s cooldown and a 5-per-window cap prevents GC thrash; 200 ms pause warning surfaces long pauses. |
| `PERF_ADAPTIVE_*` | enabled, 15 s check, 80/55 band, step 20, cooldown 60 s, 5 samples | Adaptive engine ON — aligned with the ecosystem preset convention; worker counts are nudged between LOW and HIGH heap percent (`LOW 55 < HIGH 80` is a builder constraint) with cooldown/stabilization samples that avoid flapping. |
| `PERF_MONITOR_INTERVAL_MS` / `METRICS_HISTORY_WINDOW` / `PERF_WORKLOAD_METRICS_*` | `2000` / `600` / `true` / `true` / `30000` | 2 s sampling with a 600-sample ring (~20 min of history); workload metrics also persisted to the file log every 30 s — the operator's runtime health signal. |
| `PERFORMANCE_MODULE_STATS_LOG_*` | `true` / `45000` | Live performance stats line written to the file log on activation and every 45 s while the monitor is active. |
