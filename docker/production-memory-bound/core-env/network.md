# network.env — Core NetworkModule

Consumed by `NetworkModuleBuilder`.

| Variable | Value | Why |
|---|---|---|
| `NETWORK_MODULE_IS_CUSTOM` | `true` | Honor the values below. |
| `MAIN_MODULE_APP_PORT` | `8080` | The port the embedded REST server binds; must match `CONTAINER_PORT` in `.env` and the compose `ports` mapping (`APP_NET_PORT` → `CONTAINER_PORT`). |
| `SSL_ENABLED` / `mTLS_ENABLED` | `false` | TLS termination is left to a reverse proxy / ingress in front of the container; the service speaks plain HTTP on the container network. Enabling either requires real PKCS12 stores under `${APP_DATA_PATH}/tls` plus `KEY_STORE_PWD`/`TRUST_STORE_PWD` in `core-env/secrets.env`. |
| `TLS_VERSION` | `TLSv1.3` | Newest stable TLS (`TLSv1.2`/`TLSv1.3` are the only accepted values); kept current so enabling SSL later is safe. |
| `SSL_CONTEXT_NAME` | `unused-ssl-context` | Context name used when `SSL_ENABLED=true`; ignored while SSL is off (aligned with the ecosystem preset convention). |
| `KEY_STORE_PATH` / `KEY_STORE_TYPE` | `/app/tls/keystore.p12`, `PKCS12` | TLS store paths/types are parsed only when `SSL_ENABLED=true`; while SSL is off they are not read, so placeholders are safe. `/app/tls` is the read-only `APP_TLS_PATH` mount (`${APP_ROOT_PATH}/tls` on the host) — drop real PKCS12 stores there to enable TLS later. |
| `TRUST_STORE_PATH` / `TRUST_STORE_TYPE` | `/app/tls/truststore.p12`, `PKCS12` | Same as the key store: parsed only when `SSL_ENABLED=true`; placeholders are inert while SSL/mTLS are off. |
| `KEY_STORE_ALIAS` | `unused-key-alias` | Parsed only when `SSL_ENABLED=true`; set it to the real key alias when enabling TLS. |
