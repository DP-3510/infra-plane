# root-protection.env — Core RootProtectionModule

Consumed by `RootProtectionModuleBuilder`.

| Variable | Value | Why |
|---|---|---|
| `ROOT_PROTECTION_IS_CUSTOM` | `true` | Honor the values below. |
| `ROOT_PROTECTION_MODE` | `STRICT_PROTECTION` | Builder default and safest choice: protection rules cannot be relaxed at runtime. `DYNAMIC_ACCESS` exists for interactive dev boxes but is not needed here — the container terminal is already operator-only. |
| `ROOT_PROTECTION_MAX_ACTIVE_TOKENS` | `8` | Builder default; enough concurrent operator/root sessions for a single-service dev deployment. |
