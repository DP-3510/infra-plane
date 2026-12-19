# root-protection.env — Core RootProtectionModule

Consumed by `RootProtectionModuleBuilder` (basic module — always built).

| Variable | Value | Why |
|---|---|---|
| `ROOT_PROTECTION_IS_CUSTOM` | `true` | Honor the values below. |
| `ROOT_PROTECTION_MODE` | `STRICT_PROTECTION` | Fail-safe default and safest choice: protection rules cannot be relaxed at runtime and no new root tokens are issued after the bootstrap window. `DYNAMIC_ACCESS` exists for interactive dev boxes — do NOT use it in production. Must be `STRICT_PROTECTION` or `DYNAMIC_ACCESS`. |
| `ROOT_PROTECTION_MAX_ACTIVE_TOKENS` | `4` | Bounds the number of simultaneously valid root tokens (must be `>= 1`, builder default 8); 4 is enough for operator sessions on a single-service deployment and limits token sprawl. |
