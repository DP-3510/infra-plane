# Reference Documentation

Lookup references for infra-plane: configuration (every environment variable
with its real default and parsing site) and coding conventions.

## Subdirectories

| Directory | Content | Status |
|-----------|---------|--------|
| [configuration/](configuration/) | Consolidated env-var reference: all 17 infra-plane-owned variables (`MONGO_DB_*`, collection names, `INFRA_PLANE_*`, `ADDITIONAL_VAULT_*`) with defaults cited from `builders/env/**` and `loaders/env/**`, plus pointer tables to the 122 core-owned variable groups | landed (docs-11) |
| [conventions/](conventions/) | Coding conventions: [command naming](conventions/command-naming.md), [result statuses](conventions/result-statuses.md), [style pointer](conventions/coding-style-pointer.md) | landed (docs-11) |

The authoritative per-variable pages for the 2.0.0 line remain under
[../2.0.0/arguments/](../2.0.0/arguments/); the consolidated pages here are the
evergreen canonical reference.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-18
