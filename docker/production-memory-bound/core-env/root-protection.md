# root-protection.env — Core RootProtectionModule

Consumed by `RootProtectionModuleBuilder`.

| Variable | Value | Why |
|---|---|---|
| `ROOT_PROTECTION_IS_CUSTOM` | `true` | Honor the values below. |
| `ROOT_PROTECTION_MODE` | `STRICT_PROTECTION` | Builder default and safest choice: protection rules cannot be relaxed at runtime. `DYNAMIC_ACCESS` exists for interactive dev boxes, not production. |
| `ROOT_PROTECTION_MAX_ACTIVE_TOKENS` | `4` | Reduced vs the 8-token builder default — enough concurrent operator/root sessions for a single-service deployment (>= 1). |
