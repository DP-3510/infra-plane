# security.env — Core SecurityModule

Consumed by `SecurityModuleBuilder`; values are read lazily by
`TokenManagerModule` at token issuance.

| Variable | Value | Why |
|---|---|---|
| `SECURITY_MODULE_IS_CUSTOM` | `true` | Honor the values below. |
| `SECURITY_TOKEN_SECRET_LENGTH_CHARS` | `48` | Stricter than the 32-char default (must be `>= 16`); aligned with the ecosystem preset convention — token volume in infra-plane is low so the extra entropy costs nothing. |
| `SECURITY_TOKEN_ID_GENERATION_ATTEMPTS` | `24` | More retries before declaring an id collision (must be `>= 1`, default 16) — halves collision probability vs the default at trivial cost. |
