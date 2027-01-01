# Changelog

All notable changes to this project are documented here. The format is based on
Keep a Changelog, and the project uses semantic versioning once published.

## [2.0.0-beta-01] - Unreleased

### Breaking

- Version bumped to `2.0.0-beta-01-SNAPSHOT`; the `1.5.x` line is superseded and no
  backward compatibility is provided.
- Core dependency bumped from `io.github.dp-3510:core:1.5.1-beta-01-SNAPSHOT` to
  `io.github.dp-3510:core:2.0.0-beta-01-SNAPSHOT`. The core 2.0 API removed
  deprecated classes instead of keeping them, so this service does not run on the
  core 1.5.x line.
- Core `configs` concept renamed to `modules` end to end: `core.configs.*` became
  `core.modules.*Module`, composition-root classes moved to `core.core`,
  `SecretManager` became the `LxSecretStoreInt` contract, data-load controller
  methods return `ProcessingResult<Boolean>`, and the rebuild command is
  `$ rb-modules` (was `$ rb-config`). Thirteen core-owned environment variables
  gained module prefixes or were renamed (for example `APP_NAME` →
  `MAIN_MODULE_APP_NAME`, `APP_PORT` → `MAIN_MODULE_APP_PORT`, `CORE_AUTO_START` →
  `MAIN_MODULE_CORE_AUTO_START`, `IS_APP_ACTIVE` → `MAIN_MODULE_IS_APP_ACTIVE`,
  `INFO_OUT_PUT` → `DEBUGGING_MODULE_INFO_OUT_PUT`); see the core
  [migration guide](https://github.com/DP-3510/core/blob/main/docs/2.0.0/migration.md)
  for the full table.
- File logging now uses a two-level session tree
  `<base>/<app-session>/current-run → yyyy.MM.dd-NN` for every application. The
  previous flat log layout is no longer produced; external log shippers keyed on
  the old layout must be updated.
- infra-plane's own `*Configurations` classes were renamed to `*Module`
  (`MongoDBModule`, `InfraPlanePerformanceModule`, `EndPointModule`), the
  `additional_modules/` package tree was dissolved into SDK-style top-level
  packages (`main/`, `modules/`, `builders/env/modules/`, `loaders/`, `setters/`,
  `commands/`), and the typo `MongoDBConfgurations` is gone.
- **BREAKING REST CHANGE:** all five `GET .../fetch-all` endpoints were removed
  as unbounded reads. The removed routes are:
  `GET /infra-plane/services/fetch-all`,
  `GET /infra-plane/configs/fetch-all`,
  `GET /infra-plane/tokens/fetch-all`,
  `GET /infra-plane/service-reports/fetch-all`, and
  `GET /infra-plane/universal/fetch-all`. These routes now return 404. The full
  vertical surface was deleted with them: controller `fetchAll` methods,
  service `fetchAll` methods, repository-interface declarations, repository
  implementations, and the `*_FETCH_ALL_END_POINT` constants in infra-plane and
  in `infra-plane-integration-sdk`. Replacement reads depend on the surface:
  `/services` and `/tokens` keep only `fetch-by-id`; `/configs` and
  `/service-reports` keep `fetch-by-id` plus the scoped `fetch-owned-by-id` and
  `/fetch-owned-list` reads; `/universal` keeps `fetch-by-id` and adds batch
  reads through `fetch-many-by-id` (POST). There is no general batch-read
  replacement for the removed `fetch-all` routes on `/services`, `/configs`,
  `/tokens`, or `/service-reports`.

### Added

- Core resynced to `db1d491`: the 12 core env module builders each gained a
  `<PREFIX>_IS_CUSTOM` flag (default `true`) — setting one to `false` makes that
  module ignore every custom env var of its family and build with pure defaults.
  Core's documented env surface grew from 137 to 149 variables.
- Core resynced to `5eb98ff`: `MAIN_MODULE_*` gained
  `MAIN_MODULE_FAILSAFE_MODE` (bootstrap-failure terminal keep-alive;
  suppresses `status != 0` shutdowns while the bootstrap window is open) and
  `MAIN_MODULE_NEVER_TERMINATE_MODE` (suppresses every `status != 0` shutdown
  for the process lifetime); the new cross-module
  `CORE_DEFAULT_PRESET_FALLBACK` recovers a failed core module build with the
  builder's `LxBuildableInt.buildDefaultPreset()` factory default. Core's
  documented env surface grew from 149 to 152 variables, and core
  `FileLoggingModule` now owns the `.log` suffix — `FILE_LOGGING_*_FILE_NAME`
  values are normalized automatically.
- Core resynced to `1f940de`: the `TRUST_EVERY_ONE_HTTP_CLIENT` is now an
  OkHttp-backed client that genuinely bypasses both chain-of-trust and HTTPS
  SAN/hostname verification (the previous JDK client only bypassed chain
  validation); the SEC-001 double opt-in
  (`BUILD_TRUST_EVERY_ONE_HTTP_CLIENT` + `TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE`)
  is unchanged and the client still must never be enabled in production. Core's
  survivable modes gained the non-daemon `jvm-liveness-sentinel` thread —
  engaged at bootstrap when `MAIN_MODULE_FAILSAFE_MODE` or
  `MAIN_MODULE_NEVER_TERMINATE_MODE` is set — and
  `MAIN_MODULE_NEVER_TERMINATE_MODE` additionally engages the non-daemon
  terminal keep-alive during core bootstrap, while
  `MAIN_MODULE_FAILSAFE_MODE` suppresses `status != 0` shutdowns only until a
  normal terminal session is established. Core's documented env surface is
  unchanged at 152 variables; no infra-plane code changes.
- Filled env example variants: `docker/java-21/infra-plane-env/` gained a
  `*.filled.env.example` sibling per template — every documented variable set
  to a concrete custom value (`*_IS_CUSTOM=true` for core module families),
  mirroring the `core-env/*.filled.env.example` convention landed in core.
  Filled files are reference examples; real secret values must never be
  committed.
- Adoption of the core 2.0 operational surface through the shared bootstrap:
  `$ env`, `$ env-var`, `$ env-edit`, `$ rb-modules`, `$ log-sessions`,
  `$ log-audit`, `$ exe-stats`, `$ exe-status`, `$ prf-stats`, and `$ gc` commands;
  `PERF_*` performance tuning variables; session-tree file logging; and the
  `BuilderRegistry`/`ModuleFactoryRegistry` registration mechanism for
  infra-plane's environment builders.
- Maven release machinery mirroring the core repository: enforcer rules,
  `-Xlint:all -Werror` compilation, pinned plugin versions, JaCoCo coverage,
  Central Publishing metadata, a `release` profile producing sources and Javadoc
  artifacts, and a filtered `infra-plane-version.properties` so the pom and
  runtime versions cannot drift.
- Documentation under `docs/2.0.0/` covering arguments, usage (REST contract,
  migration, platform support), components, and the version-scoped guides.
- Repository documentation and community files aligned with the DP-3510 core
  layout (README, CONTRIBUTING, SECURITY, RELEASING, STYLE_GUIDE, issue and PR
  templates, CI workflow).
- `$ spring-stop` and `$ spring-start` terminal commands for runtime control of
  the embedded Spring Boot web layer: `$ spring-stop` gracefully drains
  in-flight HTTP requests and refuses new ones
  (`server.shutdown=graceful` + `spring.lifecycle.timeout-per-shutdown-phase`,
  a 30s code default with no env var), closes the application context, and
  removes the stale typed repository modules; `$ spring-start` reseeds secrets
  on both the core and L2 layers in boot order and relaunches the context.
  Core, the terminal, and all other commands keep working while Spring is
  down, and Spring still auto-starts at boot — the commands are runtime
  control only. Lifecycle transitions are serialized on a single lock in the
  new `spring-runtime` holder module (`SpringRuntimeModule`).
- `$ spring-restart` terminal command for an atomic graceful stop+start under
  the same lifecycle lock: the original launch arguments are preserved, the
  data-load controllers are refreshed first when `$ env-edit` replaced the
  environment, secrets are reseeded in boot order, and a stopped holder
  degrades to a plain start.
- `$ mongo-status` terminal command reporting `MongoDBModule` statics
  (flags and names only, never secret values), `CLIENT_AVAILABLE`/
  `CONNECTION` probe rows, and per-collection `EXISTS`/`MISSING`/`UNKNOWN`/
  `SKIPPED` status — a down client never reads as "collections absent".
- `$ iperf-stats` terminal command reporting `InfraPlanePerformanceModule`
  registration, `ARE_SET`, and the `INFRA_PLANE_*` tuning knobs.
- `$ rb-modules` now covers infra-plane configuration modules: the command is
  overlaid by `InfraPlaneBuildModulesCommand`, which runs the core rebuild
  first and then reloads the L2 env data (`MongoDBModule` statics +
  `InfraPlanePerformanceModule`), cycles secrets clear → reseed → clear so
  env-edited values take effect while the secrets-absent steady state is
  preserved, and invalidates every cached performance-config consumer.
  `INFRA_PLANE_*`/`MONGO_DB_*` values are runtime-rebuildable; a running
  context gets a `$ spring-restart` advisory for changed mongo coordinates.
- Runtime resilience hardening: all four saved-entity repositories resolve
  their MongoDB collection per call through `MongoCollectionFactory`
  (self-healing, no cached `MongoCollection`; `Tokens_RepositoryImpl`'s
  static collection removed); `MongoDBSetter.mongoClient()` degrades to a
  null bean with loud errors instead of failing the context or silently
  connecting unauthenticated; `SavedEntitiesExecutor.reload()` refuses while
  Spring is stopped or mongo is effectively unavailable instead of wiping
  the RAM caches; `$ env-edit` is honored by lifecycle commands through
  env-identity refresh of the data-load controllers.
- Universal GridFS binary artifact endpoints (public REST surface — see
  `docs/api/interfaces/endpoints.md` for the pinned contract):
  `POST /infra-plane/universal/place-binary` (streamed
  `application/octet-stream` upload, optional `contentType`/`sha256`/
  `metadata`/`overwrite` params), `GET /infra-plane/universal/fetch-binary`
  (the one GET exception to the all-POST convention — 200 streams
  `application/octet-stream`, every failure returns a non-2xx JSON
  `ProcessingResult` envelope; no `Range` support in v1),
  `POST .../fetch-binary-metadata`, `POST .../exist-binary-by-id`, and
  `POST .../remove-binary`. Caller-facing artifact ids live in GridFS
  `metadata.artifactId` behind a unique index ensured at bucket setup
  (`<collectionName>_fs` bucket per logical collection); uploads/downloads
  stream through `GridFSUploadStream`/`GridFSDownloadStream` (O(chunk) RAM,
  no payload buffering). Reuses the READ/WRITE/DELETE per-collection ACL.
  New env knob `INFRA_PLANE_BINARY_MAX_BYTES` (default 536870912 = 512 MiB)
  caps `place-binary` uploads server-side, enforced on the declared
  `Content-Length` and while streaming.
- Universal `create-collection` endpoint (public REST surface — see
  `docs/api/interfaces/endpoints.md`):
  `POST /infra-plane/universal/create-collection?dataBaseName&collectionName`
  provisions the physical MongoDB namespace idempotently (`NamespaceExists`
  is success) with an optional `{"indexes":[...]}` body
  (`keys`/`name`/`unique`/`sparse`/`expireAfterSeconds` per entry). Because
  the target collection does not exist yet, the per-collection ACL cannot
  apply — the endpoint is gated by `SecurityController.
  hasPermittionToCreateCollection`: service authorization **plus** the new
  `INFRA_PLANE_ADMIN_DATABASES` env allowlist (comma-separated `*` /
  `dbName` / `dbName.collectionName` entries; unset denies — fail closed).
  Read per request, so `$ env-edit`/`$ rb-modules` refreshes are honored
  without restart; documented in
  `docs/2.0.0/arguments/infra-plane/INFRA_PLANE_ADMIN_DATABASES.md`.
- Universal atomic-write endpoints (public REST surface — see
  `docs/api/interfaces/endpoints.md`):
  `POST /infra-plane/universal/upsert-by-id` runs
  `replaceOne({_id}, body, {upsert: true})` — whole-document
  replace-or-insert in a single round trip — and
  `POST /infra-plane/universal/increment-field` runs an atomic
  `findOneAndUpdate({_id}, {$inc}, {upsert: true, returnDocument: AFTER})`
  returning the new field value as `Long` (body
  `{"id","field","delta"}`; `field` is a validated BSON path, `delta`
  must be integral). Both reuse the READ/WRITE/DELETE per-collection ACL
  (`WRITE`) and fix the exist→place/replace double calls and
  read-modify-write counter races of the two-call patterns.

- Infra-audit-hardening wave (`plan/infra-audit-hardening`, st-01..st-26):
  bounded caches and request-cardinality caps across the universal surface —
  `MongoCollectionFactory` namespace-existence cache is now TTL/size bounded
  (`INFRA_PLANE_COLLECTION_CACHE_TTL_MS`/`_MAX_SIZE`, positive results only),
  `Saved*` stores amortize eviction sweeps
  (`INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS`), universal id/document
  request bodies are capped
  (`INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST`/
  `INFRA_PLANE_UNIVERSAL_MAX_DOCUMENTS_PER_REQUEST`, checked after the
  permission gate, before the repository), `create-collection` index specs
  are capped (`INFRA_PLANE_CREATE_COLLECTION_MAX_INDEXES`), and the
  ensured-scan-index marker/warning sets are bounded
  (`INFRA_PLANE_SCAN_INDEX_CACHE_MAX_SIZE`).
- `POST /infra-plane/universal/count-by-time-range` endpoint: `countDocuments`
  over the same validated `[fromInclusive, toExclusive)` range as the
  time-range scans, sharing the same `ensureScanIndex` path; `limit`/`cursor`
  are paging-only fields and do not narrow the count.
- `GET /infra-plane/configs/fetch-owned-list` and
  `GET /infra-plane/service-reports/fetch-owned-list` accept optional
  `limit`/`cursor` query params returning an `OwnedListPage`
  (`{"items","nextCursor","hasMore"}`) envelope; calling with neither param
  preserves the legacy bare-`List` response.
- `GET /infra-plane/tokens/approve-access-to-end-point` now transports the
  raw clear token id in the `Id` header (decision D5) — token documents are
  stored under their raw `_id`, so `AuthHashSupport.hashHeaderValue` is no
  longer called by production code (retained as a tested public utility).
- Transport-error envelope: binding/transport failures that never reach a
  controller are rendered by `TransportErrorAdvice` in the standard
  `ProcessingResult` shape (`status`, `message`, `stackTrace`, `data`) at the
  transport-appropriate HTTP status instead of escaping as bare servlet
  errors.
- `Service_Model.sanitizedCopy()` strips `authHashKey` from REST-visible
  service payloads; the universal `Document`-returning endpoints
  (`fetch-by-id`, `fetch-many-by-id`, `fetch-docs-by-time-range`) sanitize
  the same field when the target namespace is the configured services
  collection (st-18/st-18b).

### Security

- Credential comparison is now constant-time: `AuthHashSupport.compareAuthHashes`
  uses `MessageDigest.isEqual` over the canonical lowercase-hex UTF-8 bytes
  instead of `String.equals`.
- `INFRA_PLANE_MANAGEMENT_WRITERS` — new fail-closed, per-request allowlist
  (comma-separated service ids, exact match — no wildcard) gating the management
  `place`/`replace-by-id`/`remove-by-id` writes on the four fixed collections
  (`services`, `configs`, `service-reports`, `tokens`); unset denies every
  management write regardless of the caller's collection WRITE grant.
- `INFRA_PLANE_SCAN_INDEX_POLICY` (`auto`/`allowlist`/`never`, unset =
  `allowlist`) + `INFRA_PLANE_SCAN_INDEX_FIELDS` (verbatim `timeField`
  whitelist, dotted paths supported) gate the lazy scan-index `createIndex`
  ensure; skipped ensures still return success and run the scan unindexed
  with a bounded one-time warning per `(db, collection, timeField)`.
- `MongoDBModule` configuration is now published as a single atomic
  `MongoDBModuleState` snapshot (`config()`/`state()`/`wereLoaded()`); the
  legacy public static fields were removed — readers can never observe a
  torn mix of old and new values during a `$ rb-modules` rebuild.
- Deny-not-crash hardening: null/malformed cached models in the ownership
  checks and `ValidateAction` collection matching now deny (SECURITY/false)
  instead of throwing `NullPointerException`.
- Universal single-`place` is now a single atomic `insertOne` — the
  existence pre-check is gone and duplicate-key outcomes map to an honest
  WARNING; `placeMany` ordered-bulk all-duplicate-key failures report the
  committed prefix count.

### Changed

- Relicensed from GPLv2 to the Apache License, Version 2.0.
- The terminal thread is now initialized non-daemon
  (`ModuleManager.initTerminal(false)` in `Main`) so the JVM stays alive after
  the embedded Tomcat threads exit on `$ spring-stop`; previously every core
  thread was daemon and closing the web layer would have terminated the
  process.
