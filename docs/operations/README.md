# Operations Documentation

Runtime-operations pages for running infra-plane in production: the interactive
terminal command surface, diagnostics, known issues, and platform support.

## Pages

| Page | Content | Status |
|------|---------|--------|
| [terminal.md](terminal.md) | Full `$`-command reference: infra-plane `ls-`/`rl-`/`pg-` commands (engine-executed reload/purge with `WORKLOAD_RUN_ID` honest-outcome contract and a spring-running + mongo-available reload precondition), the `spring-stop`/`spring-start`/`spring-restart` lifecycle commands (graceful web-layer stop/start/restart while core and the terminal stay alive), the `$ mongo-status`/`$ iperf-stats` status commands, the `$ rb-modules` infra-plane overlay (core rebuild + env-data/secrets/perf-cache rebuild), plus all 28 core built-ins (`$ env*`, `$ rb-*`, `$ exe-*`, `$ log-*`, `$ *-stats`, lifecycle) | landed (docs-10a) |
| [known-issues.md](known-issues.md) | Evergreen known-issues and design-constraint summary | landed (docs-10a) |
| [platform-support.md](platform-support.md) | Evergreen platform-support matrix (CI-verified Linux/Java 21; Unix terminal; MongoDB requirements) | landed (docs-10a) |

## Subdirectories

| Directory | Content | Status |
|-----------|---------|--------|
| [examples/](examples/) | Example terminal sessions and operational transcripts | planned |

Version-scoped known-issues, platform-support, and getting-started pages
currently live under [../2.0.0/](../2.0.0/); the evergreen pages above are
the current-line equivalents and link back where version-scoped detail
matters.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-19
