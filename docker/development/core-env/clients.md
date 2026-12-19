# clients.env — Core ClientsModule (HTTP)

Every outbound call (Vault secret fetches, remote config/report loads,
service-to-service calls) goes through these clients.

| Variable | Value | Why |
|---|---|---|
| `CLIENTS_MODULE_IS_CUSTOM` | `true` | Honor the values below. |
| `CUSTOM_HTTP_CLIENT_*` | `10000` ms, `TLSv1.3`, **not built** while `SSL_ENABLED=false`, no fallback | The custom client is NOT built in this preset: `CustomHttpClientBuilder` rejects a custom client when TLS is disabled, so `BUILD_CUSTOM_HTTP_CLIENT=false` keeps bootstrap alive. The remaining values are still parsed but inert. Re-enabling requires `SSL_ENABLED=true` with real key/trust-store paths, types, and alias plus `KEY_STORE_PWD`/`TRUST_STORE_PWD` in `core-env/secrets.env`, then `BUILD_CUSTOM_HTTP_CLIENT=true`. |
| `DEFAULT_HTTP_CLIENT_*` | `30000` ms connect, `TLSv1.3`, built, fallback `true` | Workhorse client. 30 s tolerates slow dev-network latency; TLS fallback avoids failing a whole batch on a transient handshake issue. |
| `TRUST_EVERY_ONE_HTTP_CLIENT_*` | built `false`, override `false` | The trust-all client is never constructed — infra-plane only talks to trusted endpoints, and the insecure path is removed entirely (both flags are required to build it, SEC-001 double opt-in). Kept off even in dev: no dev flow needs an unverified-TLS client. If ever enabled it bypasses BOTH certificate-chain and HTTPS hostname/SAN verification (OkHttp-backed since core `1f940de`). |
| `HTTP_REQUESTS_TIME_OUT_MS` | `60000` | 60 s per-request ceiling: large remote-config/report payloads need headroom over the 30 s connect timeout. |
| `HTTP_RESPONSE_MAX_BODY_BYTES` / `AGGREGATE_MAX_BODY_BYTES` | `25MB` / `100MB` | Caps per-body and total buffered response size — large enough for remote documents, small enough to bound heap on a 2 g heap. |
| `HTTP_REQUESTS_RETRY_*` | `250`/`500`/`5000`/`100` ms, stages `tls-handshake,connect`, non-idempotent `false` | One fast retry on transient transport failures only. POST writes are NOT retried (not idempotent — infra-plane has no dedup). |
| `HTTP_BODY_READER_POOL_SIZE` / `QUEUE_CAPACITY` / `WAIT_*` | `8` / `256` / `true` / `2000` ms | Bounded pool of streaming body readers; bounded wait prevents unbounded queue growth under backpressure. |
