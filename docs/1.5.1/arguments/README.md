# Environment Variables Index (Boot Contracts)

Every configuration value in infra-plane can be supplied through an **environment
variable**. Each variable is documented in its own file below. These files are the boot
contracts an operator customizes.

The `INFRA_PLANE_*` performance variables form one all-or-nothing group
(`infra-plane-performance-config`): they are parsed together at bootstrap, and if **any**
of them fails to parse or is out of range, the whole group falls back to defaults —
a per-knob mix is never applied. The failure is non-fatal; the service continues to boot
on defaults.

> Other infra-plane variable families (MongoDB connection, collections, Vault secrets,
> terminal daemon) are documented under the core-alignment `arguments/infra-plane/`
> scope and are not listed here yet.

---

## Infra-plane performance configuration

| Variable | Type | Default | File |
|----------|------|---------|------|
| `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` | long (ms) | `600000` | [infra-plane/INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS.md](infra-plane/INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS.md) |
| `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` | int (`-1` = unlimited) | `10000` | [infra-plane/INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE.md](infra-plane/INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE.md) |
| `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` | int (`>= 1`) | `1000` | [infra-plane/INFRA_PLANE_UNIVERSAL_BATCH_SIZE.md](infra-plane/INFRA_PLANE_UNIVERSAL_BATCH_SIZE.md) |

**Loaded in:** L2 environment-data stage (`AdditionalDataLoadController_Impl.loadEnvDataWithResult`)

**Example file:** `expl/environment/infra-plane-performance.env.example`
