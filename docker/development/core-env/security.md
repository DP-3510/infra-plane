# security.env — Core SecurityModule

Consumed by `SecurityModuleBuilder`; values are read lazily by
`TokenManagerModule` at token issuance.

| Variable | Value | Why |
|---|---|---|
| `SECURITY_MODULE_IS_CUSTOM` | `true` | Honor the values below. |
| `SECURITY_TOKEN_SECRET_LENGTH_CHARS` | `48` | Stricter than the 32-char default (minimum 16); token volume in infra-plane is low so the extra entropy costs nothing. Applies when a token type does not declare its own length. |
| `SECURITY_TOKEN_ID_GENERATION_ATTEMPTS` | `24` | More retries before declaring an id collision (minimum 1) — halves collision probability vs the 16 default at trivial cost. These tune core's token manager only — infra-plane's own `Tokens_Service` is unaffected. |
