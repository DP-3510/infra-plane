# Vault expectations for infra-plane MongoDB secrets

infra-plane can load its MongoDB authentication credentials from HashiCorp Vault
KV v2. Vault is optional and is used only when `VAULT_USE=true` **and**
`MONGO_DB_AUTH=true`; when Vault is disabled and MongoDB auth is enabled, the
`MongoDBSecrets_EnvLoader` reads `MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER`,
and `MONGO_DB_AUTH_PWD` from the process environment instead.

All values in the examples under `expl/` are placeholders, reserved example
names, or safe documented defaults. Real Vault tokens, MongoDB passwords,
private keys, operator hosts, and operator-local paths must never be committed
to this repository.

## Address and authentication expectations

- `VAULT_PROTOCOL` supports `http` and `https`; `https` is the default and
  should be used for real Vault deployments.
- `VAULT_PORT` defaults to `8200` and must be a valid TCP port.
- `VAULT_HOST` has no independent enabled-mode default: when `VAULT_USE=true`,
  an explicit non-empty host is required.
- `VaultServerAdapterModule` constructs the request as
  `<VAULT_PROTOCOL>://<VAULT_HOST>:<VAULT_PORT>/v1/<ADDITIONAL_VAULT_SECRET_PATH>`.
- For Vault KV v2, the secret path must already contain the KV-v2 API `data`
  segment. The example path is `secret/data/infra-plane/mongodb-auth`.
- `ADDITIONAL_VAULT_SECRET_TOKEN` is sent in the `X-Vault-Token` request header.
- `MAIN_MODULE_CORE_AUTO_START=true` is required: `VaultModule` and the shared
  HTTP clients are Phase-2 modules built only during full bootstrap.

## Expected KV-v2 response shape

The adapter reads the JSON pointer `/data/data` exactly. That node must contain
non-empty string values for all three MongoDB auth secrets:

- `MONGO_DB_AUTH_DATA_BASE`
- `MONGO_DB_AUTH_USER`
- `MONGO_DB_AUTH_PWD`

See [network-secret.example.json](network-secret.example.json) for the exact
placeholder response shape. That file models the Vault response
`AdditionalSecrets_Loader` reads; it is not itself a `vault kv put` write
payload. A missing `/data/data` node, a missing key, an empty value, a
non-200 Vault response, or a request failure makes remote secret loading fail;
infra-plane does not invent fallback credentials.

## HTTP-client selection

`AdditionalSecrets_Loader` fetches through
`ModuleManager.getPreferredHttpClient()`, which resolves in this order:

1. the built custom TLS HTTP client, when present;
2. the built default secure JDK HTTP client, when present;
3. the trust-all HTTP client only when it was explicitly built.

The trust-all fallback is insecure and opt-in only. Core requires a double
opt-in: `BUILD_TRUST_EVERY_ONE_HTTP_CLIENT=true` plus
`TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE=true` (SEC-001 — the insecure client is
never built on the first flag alone). Since core `1f940de` the OkHttp-backed
client bypasses BOTH certificate-chain validation AND HTTPS hostname/SAN
verification — it accepts any certificate presented by any hostname. It must
not be used in production; prefer adding the Vault server CA to the truststore
or relying on the default JDK truststore for publicly trusted Vault endpoints.

## Scope notes specific to infra-plane

- `NTW_VAULT_SECRET_PATH` / `NTW_VAULT_SECRET_TOKEN` are **not** part of this
  flow. They belong to core's network-secret loading for server
  keystore/truststore passwords and are required only when `SSL_ENABLED=true`.
  The MongoDB-auth Vault fetch works with `SSL_ENABLED=false`.
- `KEY_STORE_PWD` / `TRUST_STORE_PWD` are unrelated to this example; they are
  consumed only by the SSL path.
- When `VAULT_USE=true`, `MongoDBSecrets_EnvLoader` skips the environment
  secret path entirely — do not rely on `MONGO_DB_AUTH_*` env vars being read
  in a Vault deployment.

## Secret lifecycle expectations

After a successful response, infra-plane stores the three fetched values in
`SecretManager` as `char[]` for `MongoDBSetter` to build the `MongoClient`
credentials. It then removes `ADDITIONAL_VAULT_SECRET_PATH` and
`ADDITIONAL_VAULT_SECRET_TOKEN` from `SecretManager`. After Spring Boot
startup, `SpringRuntimeModule.clearSecrets()` (invoked by `Main`) additionally
wipes `MONGO_DB_AUTH_DATA_BASE`,
`MONGO_DB_AUTH_USER`, and `MONGO_DB_AUTH_PWD` from the secret store. Failed
loading leaves the failure visible through `ProcessingResult` and does not
provide usable credentials.

## Copyable example

Use [../environment/vault-secrets.env.example](../environment/vault-secrets.env.example)
as the environment starting point. Replace its reserved example host, Vault
path, and `REPLACE_ME` token only in an operator-created private copy.

## Related documentation

- [Vault use](../../docs/2.0.0/arguments/core/README.md) (core argument
  reference covers `VAULT_USE`, `VAULT_PROTOCOL`, `VAULT_HOST`, `VAULT_PORT`)
- [Additional Vault secret path](../../docs/2.0.0/arguments/secrets/ADDITIONAL_VAULT_SECRET_PATH.md)
- [Additional Vault secret token](../../docs/2.0.0/arguments/secrets/ADDITIONAL_VAULT_SECRET_TOKEN.md)
- [MongoDB auth secrets](../../docs/2.0.0/arguments/secrets/MONGO_DB_AUTH_DATA_BASE.md)
- [Secrets management](../../docs/service/secrets-management.md)
- [REST endpoint reference](../../docs/api/interfaces/endpoints.md)
