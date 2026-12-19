# network.env — Core NetworkModule

Consumed by `NetworkModuleBuilder`.

| Variable | Value | Why |
|---|---|---|
| `NETWORK_MODULE_IS_CUSTOM` | `true` | Honor the values below. |
| `MAIN_MODULE_APP_PORT` | `8080` | The embedded REST server binds this port; it must equal `APP_NET_PORT`/`CONTAINER_PORT` in `.env` so the compose `ports` mapping reaches it. |
| `SSL_ENABLED` / `mTLS_ENABLED` | `false` | Server-side TLS is off in this preset — a valid configuration needs real keystores mounted into the container plus store passwords (`core-env/secrets.env`), which are deployment-specific. Uncomment the block in `network.env` together with mounted PKCS12 stores to enable later. `mTLS_ENABLED` additionally requires a client-CA truststore. |
| `TLS_VERSION` | `TLSv1.3` | Newest stable TLS; parsed even while SSL is off and kept current so enabling TLS later is safe. |
| `SSL_CONTEXT_NAME` | `unused-ssl-context` | SSL context identifier; ignored while `SSL_ENABLED=false` (aligned with the ecosystem preset convention). |
| `KEY_STORE_PATH` / `KEY_STORE_TYPE` / `TRUST_STORE_PATH` / `TRUST_STORE_TYPE` / `KEY_STORE_ALIAS` | `/app/tls/*.p12`, `PKCS12`, `unused-key-alias` | TLS store paths/types/alias are parsed only when `SSL_ENABLED=true`; while SSL is off they are not read, so placeholders are safe. `/app/tls` is the read-only `APP_TLS_PATH` mount (`${APP_ROOT_PATH}/tls` on the host) — drop real PKCS12 stores there to enable TLS later. Store types default to `PKCS12` when SSL is enabled — set explicitly anyway. |
