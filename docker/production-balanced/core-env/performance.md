# performance.env — Core PerformanceTuningModule + stats logging

Consumed by `PerformanceTuningModuleBuilder` (`PERF_*`) and
`PerformanceModuleBuilder` (`PERFORMANCE_MODULE_*`).

**Profile rationale:** Balanced thresholds for a typical production host —
warnings fire early enough to react, ceilings leave headroom for request
peaks, and the adaptive engine stays off (manual, predictable tuning).

| Variable group | Value | Why |
|---|---|---|
| `*_IS_CUSTOM` | `true` | Honor the tuned values. |
| `PERF_MAX_REAL_CORES` | `0` | 0 = use the JVM/runtime-visible core count — correct inside a container where cgroup limits decide. |
| `PERF_RESERVED_CORES` / `PERF_MAX_WORKER_THREADS` / `PERF_DEFAULT_WORKER_PRIORITY` | `1` / `16` / `5` | Reserve 1 core for IO/GC; 16 workers is modest for a request-serving service (unlike batch workloads); priority 5 is the neutral default. |
| `PERF_HEAP_WARNING_PERCENT` / `CRITICAL_PERCENT` | `70` / `85` | Warning < critical is a builder constraint; 70 warns with enough lead time on a 4 g heap (`JAVA_OPTS=-Xmx4g`), 85 is the critical band before GC auto-request at 80 kicks in earlier. |
| `PERF_NON_HEAP_WARNING_BYTES` / `DIRECT_MEMORY_WARNING_BYTES` | `512MB` / `256MB` | Byte-size knobs accept `KB`/`MB`/`GB` suffixes; sized to expected metaspace/direct-buffer use on a balanced host. |
| `PERF_MEMORY_PRESSURE_CHECK_INTERVAL_MS` / `ALLOCATION_RATE_WARNING_BYTES_PER_SEC` | `3000` / `64MB` | Pressure sampled every 3 s; 64 MB/s allocation-rate warning catches runaway allocation early without false positives on normal traffic. |
| `PERF_CLEANUP_AFTER_BATCH/TASK/CYCLE` / `HEAP_PERCENT_THRESHOLD` | `true` / `70` | Proactive cleanup after units of work keeps heap flat on a long-running service; threshold sits at the warning percent. |
| `PERF_EXPLICIT_GC_ENABLED` / `TEMP_RESOURCE_SWEEP_ENABLED` | `false` / `true` | Explicit `System.gc()` is avoided (pause cost); temp-resource sweep is cheap and safe. |
| `PERF_GC_*` | monitor + notification + auto-request on | Auto-requested GC at 80 % heap (between warning 70 and critical 85) with 45 s cooldown and a 5-per-window cap prevents GC thrash; 200 ms pause warning surfaces long pauses. |
| `PERF_ADAPTIVE_*` | `ENABLED=false`, rest defaults | Adaptive engine OFF — the core default; worker counts stay operator-controlled rather than oscillating with heap pressure. Remaining values are the shipped defaults kept for a future enablement (`LOW 60 < HIGH 85` is a builder constraint). |
| `PERF_MONITOR_INTERVAL_MS` / `METRICS_HISTORY_WINDOW` / `PERF_WORKLOAD_METRICS_*` | `1000` / `600` / `true` / `true` / `30000` | 1 s sampling with a 600-sample ring (~10 min of history); workload metrics also persisted to the file log every 30 s — the operator's runtime health signal. |
| `PERFORMANCE_MODULE_STATS_LOG_*` | `true` / `45000` | Live performance stats line written to the file log on activation and every 45 s while the monitor is active. |
