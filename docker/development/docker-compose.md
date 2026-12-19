# docker-compose.yml — infra-plane container (development preset)

Adapted from `docker/java-21/docker-compose.yml` (the repo template) and the
`production-balanced` preset layout.

| Element | Choice | Why |
|---|---|---|
| `image` | `eclipse-temurin:21-jre` | Matches the repo template (`docker/java-21`); Java 21 is the project baseline. JRE (not JDK) is sufficient — the service only runs the jar. |
| `tty` / `stdin_open` | `true` | infra-plane keeps an interactive terminal (`$` commands, progress bars); without a TTY the command loop cannot work. Keep them even in dev — file logging and terminal capture mirror this session. |
| `env_file` | all 11 `core-env/*.env` then all 4 `app-env/*.env` | Complete env surface in dependency order: core modules first (main → debugging → network → clients → vault → secrets → execution → performance → progress → root-protection → security), then the infra-plane-owned files (mongodb → collections → secrets → infra-plane). |
| `volumes` | `${APP_ROOT_PATH}/data` → `/app/data` rw, `${APP_ROOT_PATH}/tls` → `/app/tls` **ro**, `${APP_ROOT_PATH}/logs` → `/app/logs` rw | The jar lives in the data mount; `/app/logs` must match `FILE_LOGGING_BASE_DIRECTORY` in `core-env/debugging.env`; `/app/tls` matches the store paths in `core-env/network.env` and is mounted read-only so TLS material can never be written from inside the container (SSL/mTLS are still off in this preset). |
| `ports` | `${APP_NET_PORT}:${CONTAINER_PORT}` (8080:8080) | infra-plane is a REST server — the embedded server binds `MAIN_MODULE_APP_PORT=8080`; the port must be published for clients and for `curl` health checks from the host. |
| `user` | `${UID}:${GID}` = `1000:1000` | Non-root runtime; the uid must own `APP_ROOT_PATH` on the host. |
| `entrypoint` | `java ${JAVA_OPTS} -jar ${APP_DATA_PATH}/${JAR_NAME}` | Thin invocation matching the template; `JAVA_OPTS` carries the dev heap (`-Xmx2g -Xms512m`). |
| `restart` / `network_mode` / `networks` | commented | `restart: unless-stopped` is deliberately left off — a dev container should stay down after `docker compose down`/host reboot until the operator starts it. `network_mode: host` is the easiest way to reach a MongoDB running on the docker host as `localhost` (see `app-env/mongodb.env`). |
