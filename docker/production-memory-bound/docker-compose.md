# docker-compose.yml — infra-plane container

Adapted from `docker/java-21/docker-compose.yml` for the
production-memory-bound preset.

| Element | Choice | Why |
|---|---|---|
| `image` | `eclipse-temurin:21-jre` | Java 21 is the project baseline; JRE image (not JDK) is smaller — appropriate for a RAM-constrained host where only the fat jar runs. |
| `tty` / `stdin_open` | `true` | The core terminal is interactive (raw mode via `/dev/tty`, Unix-only) — keep both or the `$` command loop and progress bars cannot work. The REST API stays usable without a TTY, but the compose template keeps them for parity with `docker/java-21`. |
| `env_file` | all 11 `core-env/*.env` + all 4 `app-env/*.env` | Complete env surface in dependency order (core modules first, then MongoDB/collections/secrets/infra-plane knobs); every file ships filled values for this preset. |
| `volumes` | data rw, tls ro, logs rw | The fat jar lives on the data mount (`${APP_DATA_PATH}/${JAR_NAME}`); file logging writes into the logs mount (`FILE_LOGGING_BASE_DIRECTORY=/app/logs`); `/app/tls` matches the store paths in `core-env/network.env` and is mounted read-only so TLS material can never be written from inside the container (SSL/mTLS are still disabled there). |
| `ports` | `${APP_NET_PORT}:${CONTAINER_PORT}` | infra-plane is a REST service — the API must be reachable; 8080→8080 matches `MAIN_MODULE_APP_PORT` in `core-env/network.env`, which is the active bind config (`MAIN_MODULE_CORE_AUTO_START=true`). This preset intentionally does not set `SERVER_PORT` — there is no embedded-Tomcat fallback to configure. |
| `networks` / `network_mode` | commented | Optional static IP / host networking — uncomment only when the deployment needs it (set `APP_IPV4` in `.env` first). |
| `entrypoint` | `java ${JAVA_OPTS} -jar ${APP_DATA_PATH}/${JAR_NAME}` | Thin entrypoint from the java-21 template; `Main` is the entry point, `JAVA_OPTS` carries the profile heap (`-Xmx2g -Xms512m`). |
