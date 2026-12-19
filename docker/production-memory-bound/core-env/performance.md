# performance.env — Core PerformanceTuningModule + stats logging

Consumed by `PerformanceTuningModuleBuilder` (`PERF_*`) and
`PerformanceModuleBuilder` (`PERFORMANCE_MODULE_*`).

**Profile rationale:** Tight thresholds aligned with the ecosystem
memory-bound preset — heap pressure is detected early on a small host;
smaller worker pool and faster monitoring cadence trade a little overhead
for earlier warning.

| Variable group | Value | Why |
|---|---|---|
| `*_IS_CUSTOM` | `true` | Honor the tuned values. |
| `PERF_MAX_REAL_CORES` | `0` | 0 = use the JVM/runtime-visible core count — correct inside a container where cgroup limits decide. |
| `PERF_RESERVED_CORES` / `PERF_MAX_WORKER_THREADS` / `PERF_DEFAULT_WORKER_PRIORITY` | `1` / `8` / `5` | Reserve 1 core for IO/GC; worker ceiling halved vs bigger profiles to bound concurrent work on a small host; priority 5 is the neutral default. |
| `PERF_HEAP_WARNING_PERCENT` / `CRITICAL_PERCENT` | `60` / `80` | Warning < critical is a builder constraint; on a 2 g heap the pair is set lower than the balanced profile's 75/90 so operators are warned well before the critical threshold forces cleanup/GC action (aligned with the ecosystem preset convention). |
| `PERF_NON_HEAP_WARNING_BYTES` / `DIRECT_MEMORY_WARNING_BYTES` | `256MB` / `128MB` | Byte-size knobs accept `MB`/`GB` suffixes; sized to expected metaspace/direct-buffer use on a small heap. |
| `PERF_MEMORY_PRESSURE_CHECK_INTERVAL_MS` / `ALLOCATION_RATE_WARNING_BYTES_PER_SEC` | `2000` / `32MB` | Pressure sampled every 2 s; allocation-rate warning halved vs bigger profiles (> 0 required). |
| `PERF_CLEANUP_AFTER_BATCH/TASK/CYCLE` / `HEAP_PERCENT_THRESHOLD` | `true` / `65` | Proactive cleanup after units of work keeps heap flat across long uptimes; threshold sits just above the 60 % warning percent. |
| `PERF_EXPLICIT_GC_ENABLED` / `TEMP_RESOURCE_SWEEP_ENABLED` | `false` / `true` | Explicit `System.gc()` is avoided (pause cost); temp-resource sweep is cheap and safe. |
| `PERF_GC_*` | monitor + notification + auto-request on | Auto-requested GC at 75 % heap — above the 60 % warning, below the 80 % critical — with 30 s cooldown and a 5-per-window cap to prevent GC thrash; pause warning surfaces long pauses. Cooldown > 0 required while auto-request is on. |
| `PERF_ADAPTIVE_*` | enabled, band `45`–`75` | Adaptive engine nudges worker counts between LOW and HIGH heap percent; LOW < HIGH is a builder constraint. The band sits around the warning threshold so the pool shrinks before/while pressure is reported; check interval/cooldown > 0 required while enabled (aligned with the ecosystem preset convention). |
| `PERF_MONITOR_INTERVAL_MS` / `METRICS_HISTORY_WINDOW` / `PERF_WORKLOAD_METRICS_*` | `1000` / `300` / enabled, file log `15000` ms | Metrics sampled every second, ring buffer of 300 samples (5 min), workload metrics mirrored to the file log every 15 s — sized for a small heap and cheap consoles. |
| `PERFORMANCE_MODULE_STATS_LOG_*` | `true` / `30000` | Live performance line written to the file log on activation and every 30 s — the operator's runtime health signal (interval > 0). |
