# EXPL operator guide

This directory contains concrete copy-and-adapt examples for running and
integrating `io.github.dp3510:infra-plane:2.0.0-beta-01-SNAPSHOT`. Unlike core,
infra-plane **is** a deployable application: an embedded Spring Boot service
that exposes a REST API under `/infra-plane` and persists state in MongoDB.
The examples show how an operator configures, secures, logs, containerizes, and
smoke-tests that service. They are not a second production implementation.

Use this README as the operator index for the directory. It explains every
example artifact, the safe way to copy it, and the artifact categories that
deliberately do not exist for infra-plane. This README itself is only a guide:
do not copy it as an environment file, Vault payload, HTTP request file, or
deployment configuration.

## Safety and secret hygiene

1. Every committed example value is a placeholder, reserved example name, or
   safe documented default. No real secret is intentionally stored in this
   directory.
2. Never commit real Vault tokens, MongoDB passwords, keystore passwords,
   truststore passwords, private keys, certificates containing private
   material, operator hosts, operator-local paths, or operator-created
   `.env`/`*.env` files.
3. Copy an `*.env.example` file before editing it. Edit only the
   operator-created copy. The copy is local deployment configuration and must
   remain outside publication content.
4. infra-plane reads process environment variables through core's
   `EnvironmentModule`; it does not load `.env` files itself. A process
   manager, container runtime, or deployment template must supply the values
   as real environment variables.
5. `vault.example.invalid` is a reserved example host, not a real Vault
   server. `REPLACE_ME` and angle-bracket values are placeholders, not usable
   credentials or paths.
6. The trust-all HTTP client is insecure and opt-in only. Core requires a
   double opt-in: `BUILD_TRUST_EVERY_ONE_HTTP_CLIENT=true` plus
   `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE=true` (SEC-001). Since core
   `1f940de` it bypasses BOTH certificate-chain validation AND HTTPS
   hostname/SAN verification — it accepts any certificate from any hostname.
   Prefer the default secure JDK client or a protected secret deployment
   mechanism; do not use the trust-all fallback in production.
7. The current artifact is a development snapshot. Until an approved release
   exists, build and install the stack locally instead of assuming that Maven
   Central can resolve it.

## Artifact categories intentionally not present

infra-plane is a service, not a library, so several artifact categories are
deliberately absent:

- **Remote-config example:** not present. infra-plane loads configuration from
  environment variables and Vault secrets only; it defines no remote-config
  document contract. No fake remote-config JSON is provided.
- **Remote-report upload example:** not present. `service-reports` are domain
  entities stored in MongoDB and exposed through the REST API; they are
  documented in [../docs/api/interfaces/endpoints.md](../docs/api/interfaces/endpoints.md)
  and [../docs/service/data-models.md](../docs/service/data-models.md), not as
  expl artifacts.
- **Databases beyond MongoDB:** not present. MongoDB is the only persistence
  backend; there are no examples for other databases or collection-layout
  tooling beyond the `MONGO_DB_*`/collection-name variables.
- **`expl/consumer-maven/`:** intentionally absent (SKIP). infra-plane is the
  server, not a library JAR — there is no consumer-maven proof to run from
  this repository. The Maven-consumption proof for the stack lives in the
  **infra-plane-integration-sdk** repository, which owns the client builders
  and consumer examples; see
  [../docs/guides/integration/sdk-consumer.md](../docs/guides/integration/sdk-consumer.md).
- **Module-registry examples:** not applicable. Core's expl shows how a
  consuming application registers core modules; infra-plane performs that
  registration itself inside `Main`/`L2AppStarterImpl`, so there is no
  consumer-side registry example to provide.

Do not invent artifacts for those categories when using these examples.

## Canonical layout

```text
expl/
├── README.md
├── docker/
│   └── java-21-template-expectations.md
├── downstream/
│   ├── integration-expectations.md
│   └── rest-api.example.http
├── environment/
│   ├── execution-module.env.example
│   ├── file-logging.env.example
│   ├── infra-plane-admin.env.example
│   ├── infra-plane-performance.env.example
│   ├── minimal-mongo.env.example
│   ├── mongo-auth.env.example
│   └── vault-secrets.env.example
└── vault/
    ├── network-secret.example.json
    └── vault-expectations.md
```

## Environment examples

The files in [environment/](environment/) are alternative starting points, not
files that infra-plane reads by itself. Choose one scenario, or merge several
intentionally after checking every variable against the argument reference at
[../docs/2.0.0/arguments/README.md](../docs/2.0.0/arguments/README.md) (infra-plane-owned
variables) and
[../docs/2.0.0/arguments/core/README.md](../docs/2.0.0/arguments/core/README.md)
(core variables). The generic copy shape is:

```bash
cp expl/environment/minimal-mongo.env.example <deployment-dir>/infra-plane.env
```

Replace `<deployment-dir>` with the operator's private deployment directory,
edit only the copy, and then supply those variables through the selected
runtime mechanism (process environment, container env file, or deployment
template). When Docker Compose is used, prefer the copy workflow documented in
[docker/java-21-template-expectations.md](docker/java-21-template-expectations.md)
and the [Docker guide](../docs/guides/integration/docker.md).

### `environment/minimal-mongo.env.example`

[This file](environment/minimal-mongo.env.example) is the minimal working
scenario: `MONGO_DB_USE=true` against an unauthenticated MongoDB, all eight
MongoDB variables set, `MONGO_DB_AUTH=false`, and
`MAIN_MODULE_CORE_AUTO_START=true` so the network module exists and the REST
API binds `MAIN_MODULE_APP_PORT`.

Copy/adapt it for a development or smoke-test deployment. Adapt at least
`MONGO_DB_HOST`, `MAIN_MODULE_APP_NAME`, and the collection names. Note that
the eight `MONGO_DB_*`/collection variables are parsed all-or-nothing when
`MONGO_DB_USE=true` — a partial set fails bootstrap.

### `environment/mongo-auth.env.example`

[This file](environment/mongo-auth.env.example) extends the minimal scenario
with `MONGO_DB_AUTH=true` and the three env-supplied credentials
`MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER`, `MONGO_DB_AUTH_PWD` (read as
`char[]`, wiped from `SecretManager` after startup). `VAULT_USE` stays at its
`false` default, so `MongoDBSecrets_EnvLoader` takes the environment path.

Copy/adapt it for an authenticated MongoDB when Vault is not in use. Replace
the `REPLACE_ME_*` placeholders only in the private copy and never commit the
result. For production, prefer `vault-secrets.env.example`.

### `environment/vault-secrets.env.example`

[This file](environment/vault-secrets.env.example) is the Vault-backed
credential scenario: `VAULT_USE=true`, `MONGO_DB_AUTH=true`, and the
`ADDITIONAL_VAULT_SECRET_PATH`/`ADDITIONAL_VAULT_SECRET_TOKEN` coordinates
that make `AdditionalSecrets_Loader` fetch `MONGO_DB_AUTH_*` from Vault KV v2.
`MAIN_MODULE_CORE_AUTO_START=true` is mandatory here — `VaultModule` and the
HTTP clients are Phase-2 modules. The file also documents the outbound HTTP
request-policy knobs the Vault fetch runs under (`HTTP_REQUESTS_*` retry
family, `HTTP_RESPONSE_*_BODY_BYTES` caps, `HTTP_BODY_READER_*` pool
backpressure), all commented at their shipped defaults.
`SSL_ENABLED=false` is intentional and
`NTW_VAULT_SECRET_*` is absent because those variables belong to the
server-TLS secret path only.

Copy/adapt it for a production-shaped deployment. Replace the reserved Vault
host, the KV-v2 path (must contain the `/data/` segment), and the `REPLACE_ME`
token only in the private copy. Read
[vault-expectations.md](vault/vault-expectations.md) first.

### `environment/file-logging.env.example`

[This file](environment/file-logging.env.example) is the focused file-logging
example: `FILE_LOGGING_ENABLED=true` below `./logs`, mode `ALL_IN_ONE`, and
the core-event, terminal-capture, and execution-task-log toggles spelled out
(`FILE_LOGGING_CORE_EVENT_*`, `FILE_LOGGING_TERMINAL_*`,
`FILE_LOGGING_TASK_*`), plus the Phase-1 `SECURITY_TOKEN_*` and
`TERMINAL_PROGRESS_*` core knobs at their shipped defaults. It keeps
`MAIN_MODULE_CORE_AUTO_START=false`, so it is
a Phase-1-only scenario — the REST API then listens on Spring's default port
and `/infra-plane/status` is unavailable; merge it with a MongoDB scenario
file for a fully working deployment.

Copy/adapt it only after choosing a writable base directory owned by one
application instance. Adapt `FILE_LOGGING_BASE_DIRECTORY`, `FILE_LOGGING_MODE`,
the file names, and the per-status output toggles.

### `environment/execution-module.env.example`

[This file](environment/execution-module.env.example) documents the sixteen
`EXECUTION_MODULE_*` variables of core's execution engine — fifteen tuning
knobs plus the `EXECUTION_MODULE_IS_CUSTOM` opt-out flag — the engine behind the
`$ rl-*`/`$ pg-*` saved-entities terminal commands. Every knob is commented
with its shipped default; the file is a reference template, not a required
configuration. The execution module is Phase-1, so these variables apply with
or without `MAIN_MODULE_CORE_AUTO_START`.

### `environment/infra-plane-performance.env.example`

[This file](environment/infra-plane-performance.env.example) documents the
four infra-plane-owned tuning knobs
(`INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS`,
`INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE`, `INFRA_PLANE_UNIVERSAL_BATCH_SIZE`,
`INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE`).
All are optional with defaults; non-secret numeric values only.

### `environment/infra-plane-admin.env.example`

[This file](environment/infra-plane-admin.env.example) documents the
`INFRA_PLANE_ADMIN_DATABASES` allowlist that gates
`POST /infra-plane/universal/create-collection`. It is optional but the
endpoint fails closed when unset; entries are `*`, `dbName`, or
`dbName.collectionName`. Unlike the performance knobs it is read per request
from the environment module — not part of the all-or-nothing builder group.

## Vault artifacts

### `vault/network-secret.example.json`

[This file](vault/network-secret.example.json) shows the exact Vault KV-v2
response shape consumed at `/data/data` for the **MongoDB auth** secret
document: the nested data object must contain non-empty string values for
`MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER`, and `MONGO_DB_AUTH_PWD`.

It models a Vault response; it is not itself a `vault kv put` write payload.
Copy/adapt it only as a shape reference for a private Vault fixture, test
double, or operator runbook. Keep the three key names unchanged, replace
placeholder values only in private systems, and never commit the real
secret-bearing JSON.

### `vault/vault-expectations.md`

[This file](vault/vault-expectations.md) explains when Vault is used for
infra-plane (`VAULT_USE=true` **and** `MONGO_DB_AUTH=true`), the explicit host
requirement, protocol/port expectations, the `X-Vault-Token` header, the
`/data/data` extraction contract, HTTP-client selection order, the insecure
trust-all fallback warning, the `NTW_VAULT_SECRET_*` scope boundary, and the
secret lifecycle (coordinates removed after fetch, `char[]` wipe after
startup).

Read it before adapting `environment/vault-secrets.env.example`. It does not
need to be copied into a deployment.

## Docker artifact

### `docker/java-21-template-expectations.md`

[This file](docker/java-21-template-expectations.md) records the expectations
for the `docker/java-21/` template: infra-plane is the deployable app (fat JAR
via Spring Boot repackage), the compose template must preserve TTY for the
interactive terminal, env files mirror the variable families above, each
`infra-plane-env/*.env.example` template has a `*.filled.env.example` sibling
with concrete custom values for reference, and real
images live in the separate `docker-images` repository.

Use it together with the real template under `docker/java-21/` (delivered by
the docker step) and the [Docker guide](../docs/guides/integration/docker.md).

## Downstream integration artifacts

### `downstream/integration-expectations.md`

[This file](downstream/integration-expectations.md) is the integration
contract for callers of the infra-plane REST API: transport and port rules,
the `Request-Maker-Id`/`Auth-Clear-Key` header contract, the
`ProcessingResult`-as-body envelope, bootstrap prerequisites, and the explicit
boundary that **the infra-plane-integration-sdk repository owns the Maven
consumer examples** — this directory documents the server side only.

### `downstream/rest-api.example.http`

[This file](downstream/rest-api.example.http) is a copy-adaptable `.http`
request collection (VS Code REST Client format) covering
`GET /infra-plane/status`, secured collection reads, an owned-list call, and a
universal-namespace probe. Replace `{{baseUrl}}`, `{{requestMakerId}}`, and
`{{authClearKey}}` placeholders; curl equivalents are in
[integration-expectations.md](downstream/integration-expectations.md).

## Suggested operator workflow

1. Read the [getting-started guide](../docs/guides/getting-started.md), the
   [configuration guide](../docs/guides/configuration.md), and the
   [REST endpoint reference](../docs/api/interfaces/endpoints.md) before
   choosing variables or calling the API.
2. Choose one environment scenario from `expl/environment/` and copy it into
   private deployment configuration.
3. Validate every variable against the
   [arguments reference](../docs/2.0.0/arguments/README.md). Supply real
   secrets only through the approved protected mechanism.
4. If Vault is used, compare the private Vault deployment with
   [vault-expectations.md](vault/vault-expectations.md) and the KV-v2 shape in
   [network-secret.example.json](vault/network-secret.example.json).
5. If Docker is used, adapt the template according to
   [java-21-template-expectations.md](docker/java-21-template-expectations.md)
   and the [Docker guide](../docs/guides/integration/docker.md).
6. Smoke-test the running service with `GET /infra-plane/status` and the
   request examples in [downstream/](downstream/).
7. Check platform constraints in the
   [platform-support guide](../docs/2.0.0/platform-support.md), especially
   terminal raw mode, file-logging filenames, filesystem permissions, and
   container TTY behavior.
8. Before any release decision, read [../RELEASING.md](../RELEASING.md). The
   examples do not authorize or perform publication.

## Related documentation

- [infra-plane documentation index](../docs/README.md)
- [Arguments reference](../docs/2.0.0/arguments/README.md)
- [REST endpoint reference](../docs/api/interfaces/endpoints.md)
- [SDK consumer guide](../docs/guides/integration/sdk-consumer.md)
- [Docker guide](../docs/guides/integration/docker.md)
