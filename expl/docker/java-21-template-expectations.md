# Java 21 Docker template expectations for infra-plane

Unlike core (a library JAR), infra-plane **is** the deployable application: the
Maven build produces an executable Spring Boot fat JAR
(`infra-plane/target/infra-plane-<version>.jar` via the Spring Boot repackage
goal). The `docker/java-21/` template — delivered by the companion docker step
— is therefore a real application container template, not a consumer-library
scaffold.

This file records the expectations the template must satisfy. It is written
generically so it stays valid regardless of the exact file layout landed under
`docker/java-21/`; verify the actual compose file and env groups against this
list before deploying.

## Template shape expectations

1. Base image `eclipse-temurin:21-jdk` (or a JRE variant) matching the
   project's Java 21 / Spring Boot 4.x toolchain.
2. The container runs the infra-plane fat JAR, e.g.
   `java ${JAVA_OPTS} -jar ${APP_DATA_PATH}/${JAR_NAME}` — there is no separate
   core bootstrap step; `io.github.dp3510.infra_plane.Main` performs core
   bootstrap, L2 module loading, Spring Boot startup, and terminal startup in
   one process.
3. `tty: true` and `stdin_open: true` support the interactive terminal
   (`$ help`, `$ ls-*`, `$ rl-*`, `$ pg-*`, `$ spring-*`, `$ mongo-status`,
   `$ iperf-stats` commands). Detached/`docker run -d`
   operation loses the interactive workflow; file logging
   (`FILE_LOGGING_TERMINAL_CAPTURE`) is the fallback for session capture.
4. The embedded Tomcat binds `MAIN_MODULE_APP_PORT` **only when**
   `MAIN_MODULE_CORE_AUTO_START=true` (core's `SslSetterModule` null-guards the
   network module). With auto-start off the server falls back to Spring's
   default port 8080 and `GET /infra-plane/status` returns HTTP 500 — see
   [../../docs/guides/getting-started.md](../../docs/guides/getting-started.md)
   and [../../docs/guides/configuration.md](../../docs/guides/configuration.md).
5. Environment is supplied through `.env` plus grouped env files mirroring the
   variable families: main/bootstrap (incl. `SECURITY_*` and
   `ROOT_PROTECTION_*`), MongoDB connection, collections, secrets (incl. the
   commented core TLS/Vault secret keys), vault, network (`SSL_*`/`mTLS_*`/
   `KEY_STORE_*`/`TRUST_STORE_*`), clients (the full `*_HTTP_CLIENT_*` /
   `HTTP_REQUESTS_*` / `HTTP_RESPONSE_*` / `HTTP_BODY_READER_*` family),
   infra-plane performance, file logging (incl. `DEBUGGING_MODULE_*`
   console toggles), and execution-module tuning — eleven `env_file` groups
   in total, covering the full core-owned env surface documented under
   [../environment/](../environment/) and the core
   `docs/2.0.0/arguments/` tree.
6. Operator-created `.env`/`*.env` files are local deployment configuration and
   must never be committed; only `*.env.example` templates are tracked.
7. Every `infra-plane-env/*.env.example` template has a `*.filled.env.example`
   sibling that sets every documented variable to a concrete custom value
   (`*_IS_CUSTOM=true` for the core module families). Filled files are
   reference examples for operators — review them before use, and
   `secrets.filled.env.example` must never carry real secret values.
8. Real images belong to the separate `docker-images` repository; this
   repository ships the template and examples only.

## Secret expectations in containers

- Prefer Vault (`vault-secrets.env.example` shape) or a protected secret
  manager over baking `MONGO_DB_AUTH_*` values into env files.
- TLS material, when `SSL_ENABLED=true`, is mounted read-only; keystore and
  truststore passwords come from Vault (`NTW_VAULT_SECRET_*`) or the
  environment secret path — never from committed files.
- The trust-all HTTP client (`BUILD_TRUST_EVERY_ONE_HTTP_CLIENT=true` plus the
  SEC-001 second opt-in `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE=true`) is a
  development-only fallback and must stay disabled in production deployments;
  it bypasses both certificate-chain and HTTPS hostname/SAN verification.

## Smoke check after `up`

```bash
curl -s http://localhost:<port>/infra-plane/status
```

A plain-text status body means the service is up. A `500` on `/status` with a
healthy listener usually means `MAIN_MODULE_CORE_AUTO_START=false` (no network
module) — check the container logs for the L2 bootstrap milestones.
