# performance.env — Core PerformanceTuningModule + stats logging

Consumed by `PerformanceTuningModuleBuilder` (`PERF_*`) and
`PerformanceModuleBuilder` (`PERFORMANCE_MODULE_*`).

**Profile rationale:** Thresholds aligned with the ecosystem
production-balanced preset (75/90 heap band, adaptive engine on, 32
workers); the deliberate dev deltas are the fast sampling cadences — 1 s
monitor and 15 s stats line — so the live metrics line is easy to watch
while iterating.

| Variable group | Value | Why |
|---|---|---|
| `*_IS_CUSTOM` | `true` | Honor the tuned values. |
| `PERF_MAX_REAL_CORES` | `0` | 0 = use the JVM/runtime-visible core count — correct inside a container where cgroup limits decide. |
| `PERF_RESERVED_CORES` / `PERF_MAX_WORKER_THREADS` / `PERF_DEFAULT_WORKER_PRIORITY` | `1` / `32` / `5` | Reserve 1 core for IO/GC; 32 workers is ample for a dev service; priority 5 is the neutral default. |
| `PERF_HEAP_WARNING_PERCENT` / `CRITICAL_PERCENT` | `75` / `90` | Builder defaults; warning < critical is a builder constraint — operators get warned before the critical threshold forces cleanup/GC action. Against `-Xmx2g` that is ~1.5 g / ~1.8 g. |
| `PERF_NON_HEAP_WARNING_BYTES` / `DIRECT_MEMORY_WARNING_BYTES` | `512MB` / `256MB` | Byte-size knobs accept `MB`/`GB` suffixes (decimal-1000 units); sized to expected metaspace/direct-buffer use on a small heap. |
| `PERF_MEMORY_PRESSURE_CHECK_INTERVAL_MS` / `ALLOCATION_RATE_WARNING_BYTES_PER_SEC` | `3000` / `64MB` | Pressure sampled every 3 s; allocation-rate warning at 64 MB/s surfaces runaway allocation early in dev. Both must be > 0 / parseable byte sizes. |
| `PERF_CLEANUP_AFTER_BATCH/TASK/CYCLE` / `HEAP_PERCENT_THRESHOLD` | `true` / `75` | Proactive cleanup after units of work keeps heap flat across long dev sessions; threshold sits between warning and critical. |
| `PERF_EXPLICIT_GC_ENABLED` / `TEMP_RESOURCE_SWEEP_ENABLED` | `false` / `true` | Explicit `System.gc()` is avoided (pause cost); temp-resource sweep is cheap and safe. |
| `PERF_GC_*` | monitor + notification + auto-request on | Auto-requested GC at 80 % heap with 45 s cooldown and a 5-per-window cap prevents GC thrash; 200 ms pause warning surfaces long pauses. All interval knobs > 0 as required when their flag is on. |
| `PERF_ADAPTIVE_*` | enabled, 15 s check, 80/55 band | Adaptive engine nudges worker counts between LOW and HIGH heap percent; LOW < HIGH is a builder constraint; cooldown 60 s and 5 stabilization samples avoid flapping. |
| `PERF_MONITOR_INTERVAL_MS` / `METRICS_HISTORY_WINDOW` / `PERF_WORKLOAD_METRICS_*` | `1000` / `600` / enabled + file `true` @ `30000` | Metrics sampled every 1 s for dev visibility; 600-sample ring buffer covers ~10 min; workload metrics mirrored to the file log every 30 s. Intervals must be > 0 when enabled. |
| `PERFORMANCE_MODULE_STATS_LOG_*` | `true` / `15000` | Live performance line written to the file log on activation and every 15 s — the operator's runtime health signal while iterating. Interval must be > 0 while enabled. |
