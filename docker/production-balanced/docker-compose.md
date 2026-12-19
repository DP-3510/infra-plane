# docker-compose.yml — infra-plane container

Adapted from `docker/java-21/docker-compose.yml` (the repo template) and the
quant-research-engine `production-balanced` preset layout.

| Element | Choice | Why |
|---|---|---|
| `image` | `eclipse-temurin:21-jre` | Matches the repo template (`docker/java-21`); Java 21 is the project baseline. JRE (not JDK) is sufficient — the service only runs the jar. |
| `tty` / `stdin_open` | `true` | infra-plane keeps an interactive terminal (`$` commands, progress bars); without a TTY the command loop cannot work. |
| `env_file` | all 11 `core-env/*.env` then all 4 `app-env/*.env` | Complete env surface in dependency order: core modules first (main → debugging → network → clients → vault → secrets → execution → performance → progress → root-protection → security), then the infra-plane-owned files (mongodb → collections → secrets → infra-plane). Later files may reference earlier context but env vars are flat — order is for readability. |
| `volumes` | `${APP_ROOT_PATH}/data` → `/app/data` rw, `${APP_ROOT_PATH}/tls` → `/app/tls` **ro**, `${APP_ROOT_PATH}/logs` → `/app/logs` rw | The jar lives in the data mount; `/app/logs` must match `FILE_LOGGING_BASE_DIRECTORY` in `core-env/debugging.env`; `/app/tls` matches the store paths in `core-env/network.env` and is mounted read-only so TLS material can never be written from inside the container. |
| `ports` | `${APP_NET_PORT}:${CONTAINER_PORT}` (8080:8080) | infra-plane is a REST server — unlike QRE it opens a real socket bound to `MAIN_MODULE_APP_PORT=8080`; the port must be published for clients. |
| `user` | `${UID}:${GID}` = `1000:1000` | Non-root runtime; the uid must own `APP_ROOT_PATH` on the host. |
| `entrypoint` | `java ${JAVA_OPTS} -jar ${APP_DATA_PATH}/${JAR_NAME}` | Thin invocation matching the template; `JAVA_OPTS` carries the profile heap (`-Xmx4g -Xms1g`). |
| `restart` / `network_mode` / `networks` | commented | Same optional blocks as the template — uncomment per deployment need. |
