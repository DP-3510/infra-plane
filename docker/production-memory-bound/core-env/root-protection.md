# root-protection.env — Core RootProtectionModule

Consumed by `RootProtectionModuleBuilder`.

| Variable | Value | Why |
|---|---|---|
| `ROOT_PROTECTION_IS_CUSTOM` | `true` | Honor the values below. |
| `ROOT_PROTECTION_MODE` | `STRICT_PROTECTION` | Builder default and safest choice: protection rules cannot be relaxed at runtime. `DYNAMIC_ACCESS` exists for interactive dev boxes, not production. |
| `ROOT_PROTECTION_MAX_ACTIVE_TOKENS` | `8` | Builder default and aligned with the ecosystem preset convention — enough concurrent operator/root sessions for a single-service deployment (>= 1). |
