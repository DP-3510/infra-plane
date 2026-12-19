# security.env — Core SecurityModule

Consumed by `SecurityModuleBuilder`; values are read lazily by
`TokenManagerModule` at token issuance.

| Variable | Value | Why |
|---|---|---|
| `SECURITY_MODULE_IS_CUSTOM` | `true` | Honor the values below. |
| `SECURITY_TOKEN_SECRET_LENGTH_CHARS` | `32` | Builder default; meets the minimum secret length (>= minimum enforced by the builder). |
| `SECURITY_TOKEN_ID_GENERATION_ATTEMPTS` | `16` | Builder default retry count before declaring an id collision (>= 1). |
