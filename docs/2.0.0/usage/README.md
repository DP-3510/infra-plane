# Infra-plane usage guides

These pages describe how to use the infra-plane service
`2.0.0-beta-01-SNAPSHOT` — the REST contract, the interactive terminal, and the
configuration and integration entry points for this release line.

| Guide | Purpose |
|-------|---------|
| [Getting started from zero](../getting-started.md) | Build, configure, run, and smoke-test the service |
| [REST API contract](rest-api.md) | Base path, port rules, auth headers, response envelope, endpoint groups for this line |
| [Migration guide](../migration.md) | `1.5.x` → `2.0.0` breaking changes for operators |
| [Terminal commands](../../operations/terminal.md) | Full `$`-command reference (evergreen) |
| [Configuration](../../guides/configuration.md) | Env-var family overview (evergreen); per-variable boot contracts in [../arguments/](../arguments/) |
| [SDK consumer](../../guides/integration/sdk-consumer.md) | HTTP integration through `infra-plane-integration-sdk` (evergreen) |
| [Docker deployment](../../guides/integration/docker.md) | Container expectations and templates (evergreen) |

The per-endpoint REST tables — method, path, headers, body, response payload,
and required permission for all 47 endpoints — are the evergreen canonical
reference at [../../api/interfaces/endpoints.md](../../api/interfaces/endpoints.md);
[this page's REST section](rest-api.md) summarizes the wire contract of the
2.0.0 line without duplicating them. Component-level contracts live under
[../components/](../components/) and the evergreen
[../../api/](../../api/) tree.
