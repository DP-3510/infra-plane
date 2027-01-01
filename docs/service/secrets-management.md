# Secrets Management

**Source:** `io.github.dp3510.infra_plane.loaders.env.MongoDBSecrets_EnvLoader`,
`io.github.dp3510.infra_plane.loaders.env.AdditionalVaultSecrets_EnvLoader`,
`io.github.dp3510.infra_plane.loaders.remote.AdditionalSecrets_Loader`,
`io.github.dp3510.infra_plane.setters.MongoDBSetter`,
`io.github.dp3510.infra_plane.Main`, core
`io.github.dp3510.core.interfaces.environment.LxSecretStoreInt` /
`io.github.dp3510.core.secrets.SecretManagerModule`
**Audience:** operators configuring credentials, contributors auditing secret
handling

## Purpose

infra-plane never stores credentials in `String` config fields and never logs
them. All secret material — MongoDB SCRAM credentials and the Vault
path/token coordinates — is held as `char[]` inside core's
`LxSecretStoreInt`, loaded either from environment variables or fetched from a
remote Vault server, consumed through copy-on-use accessors, and wiped after
use or after boot. This page documents the end-to-end flow; the authorization
side that consumes the resulting `authHashKey` values is in
[security-model.md](security-model.md).

## The secret store contract

`ModuleManager.getSecretManager()` returns the seeded `LxSecretStoreInt`
(implementation `core.secrets.SecretManagerModule`), which stores secrets as
`char[]` on a dedicated **non-root** `RegistryModule` (`core-secret-registry`)
that self-registers lazily via `ModuleManager.registerConsumerRegistryStore`.
Contract points (`LxSecretStoreInt.java`):

- `put(key, char[])` stores a **defensive copy**; `get(key)` returns a
  defensive copy — callers never share a mutable buffer with the store.
- `use(key, SecretAction)` hands the action a private copy that is zeroed
  after the action returns; the stored secret is kept.
- `useAndClear(key, SecretAction)` additionally removes and zeroes the stored
  secret (single-read semantics).
- `remove(key)` and `clear()` zero the stored array after successful removal;
  all fetch-or-mutate sequences are serialized on the store's `SECRET_LOCK`
  monitor.

## Secret inventory

| Secret key | Content | Loaded by | Consumed by | Wiped by |
|------------|---------|-----------|-------------|----------|
| `MONGO_DB_AUTH_DATA_BASE` | MongoDB auth database name | `MongoDBSecrets_EnvLoader` (env) **or** `AdditionalSecrets_Loader` (Vault) | `MongoDBSetter.buildMongoCredential` | `SpringRuntimeModule.clearSecrets()` post-launch, after every `$ spring-start`/`$ spring-restart`, and twice per `$ rb-modules` rebuild (around the reseed) |
| `MONGO_DB_AUTH_USER` | MongoDB SCRAM username | same | same | same |
| `MONGO_DB_AUTH_PWD` | MongoDB SCRAM password | same | same | same |
| `ADDITIONAL_VAULT_SECRET_PATH` | Vault KV path for the additional-secrets fetch | `AdditionalVaultSecrets_EnvLoader` (env `ADDITIONAL_VAULT_SECRET_PATH`) | `AdditionalSecrets_Loader` → `VaultServerAdapterModule.fetchSecrets` | self-removed by `AdditionalSecrets_Loader` after successful fetch (`AdditionalSecrets_Loader.java:106-107`) |
| `ADDITIONAL_VAULT_SECRET_TOKEN` | Vault token for the additional-secrets fetch | `AdditionalVaultSecrets_EnvLoader` (env `ADDITIONAL_VAULT_SECRET_TOKEN`) | same | same |
| `KEY_STORE_PWD` / `TRUST_STORE_PWD` | TLS keystore/truststore passwords (core network secrets) | core env/network secret loaders | `MongoDBSetter.buildMongoSSLContext`, core `SslSetterModule` | `SpringRuntimeModule.clearSecrets()`; the `MongoDBSetter` fetch copies are `Arrays.fill`-zeroed right after keystore load |
| `NTW_VAULT_SECRET_PATH` / `NTW_VAULT_SECRET_TOKEN` | core's own Vault coordinates for network secrets | core `VaultSecretsEnvLoaderModule` | core `NetworkSecretsLoaderModule` | core loader (out of infra-plane scope) |

The env-var **names** above are the contract; values are never written to
config fields — `environment.parseCharArray(...)` produces `char[]` directly
into the store.

## Source switch: env vs Vault

The switch is core's `VaultModule.VAULT_USE`, built by core's
`VaultModuleBuilder` from env vars:

| Variable | Default | Notes |
|----------|---------|-------|
| `VAULT_USE` | `false` | master switch; `false` short-circuits every Vault path below |
| `VAULT_PROTOCOL` | `https` | must be `http` or `https` (lowercased) |
| `VAULT_PORT` | `8200` | parsed via `Parse.toPort` |
| `VAULT_HOST` | required when `VAULT_USE=true` | parsed with no default; build fails without it when Vault is enabled |

Loading order is driven by `L2DataLoadController`
(`loaders/L2DataLoadController.java`):

- `loadEnvSecrets()` → `MongoDBSecrets_EnvLoader.processing()`:
  - fails if the `MongoDBModule.config()`/`wereLoaded()` snapshot reports
    the configuration group was not loaded;
  - **skipped** (success, no-op) when `VAULT_USE` is true or
    `MONGO_DB_AUTH` is not `true`;
  - otherwise parses `MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER`,
    `MONGO_DB_AUTH_PWD` via `environment.parseCharArray` — but only for keys
    not already present in the store (a Vault pre-load wins) — then validates
    all three exist.
- `loadRemoteSecrets()` → `AdditionalVaultSecrets_EnvLoader.processing()`
  then `AdditionalSecrets_Loader.processing()`:
  - **both skipped** when `VAULT_USE` is false or `MONGO_DB_AUTH` is not
    `true`;
  - the env loader parses `ADDITIONAL_VAULT_SECRET_PATH` /
    `ADDITIONAL_VAULT_SECRET_TOKEN` as `char[]` into the store — both are
    required when the loader runs;
  - the remote loader requires both coordinate keys to exist
    (`SECURITY` error otherwise), fetches
    `GET <VAULT_ADDR>/v1/<path>` with header `X-Vault-Token` through core's
    `VaultServerAdapterModule.fetchSecrets` (HTTP 200 required, response read
    at `/data/data`), extracts the three `MONGO_DB_AUTH_*` keys as strings and
    stores them as `char[]`, then **removes the two coordinate secrets** —
    the coordinates self-destruct after a successful fetch.

```mermaid
flowchart TD
    ENV["process environment"] --> SWITCH{"VaultModule.VAULT_USE ?"}
    SWITCH -->|"false"| ENVSEC["MongoDBSecrets_EnvLoader<br/>MONGO_DB_AUTH_* as char[]"]
    SWITCH -->|"true + MONGO_DB_AUTH"| COORD["AdditionalVaultSecrets_EnvLoader<br/>ADDITIONAL_VAULT_SECRET_{PATH,TOKEN} as char[]"]
    COORD --> REMOTE["AdditionalSecrets_Loader<br/>exist() check → VaultServerAdapterModule.fetchSecrets<br/>GET VAULT_ADDR/v1/&lt;path&gt; + X-Vault-Token"]
    REMOTE -->|"HTTP 200, /data/data"| PUT["secretManager.put(MONGO_DB_AUTH_*, char[])"]
    PUT --> WIPE["secretManager.remove(ADDITIONAL_VAULT_SECRET_PATH/TOKEN)<br/>coordinates self-removed"]
    ENVSEC --> STORE[("LxSecretStoreInt<br/>char[] on core-secret-registry")]
    PUT --> STORE
    STORE --> CLIENT["MongoDBSetter.mongoClient<br/>buildMongoCredential: nested use() of USER/DATA_BASE/PWD<br/>→ MongoCredential(char[] pwd)"]
    CLIENT --> BOOT["Spring context up → SpringRuntimeModule.clearSecrets()<br/>remove MONGO_DB_AUTH_* + KEY_STORE_PWD + TRUST_STORE_PWD"]
```

## Consumption and wiping

- **MongoDB auth**: `MongoDBSetter.mongoClient()` builds a
  `MongoCredential` only when `MONGO_DB_AUTH == true` **and** all three
  secrets exist; with `MONGO_DB_AUTH=true` and any of the three missing the
  bean now returns `null` with a `SECURITY`-level error (degraded mode —
  the context still launches and every mongo call fails cleanly per
  request) instead of silently building an unauthenticated client.
  `buildMongoCredential` nests `secretManager.use(...)` calls for
  `MONGO_DB_AUTH_USER` → `MONGO_DB_AUTH_DATA_BASE` → `MONGO_DB_AUTH_PWD`, so
  each action receives a private copy that is zeroed on return; the password
  reaches `MongoCredential.createCredential` as `char[]` (the username and
  database name are copied into `String` — the driver API requires it).
- **TLS stores**: `buildMongoSSLContext` fetches `TRUST_STORE_PWD` /
  `KEY_STORE_PWD` via `secretManager.get` (defensive copy) and
  `Arrays.fill`s the copy with `'\0'` in a `finally` block after the
  `KeyStore.load`.
- **Post-launch wipe**: `Main` calls `SpringRuntimeModule.clearSecrets()`
  immediately after `launchInitial(args)` succeeds — it removes
  `MONGO_DB_AUTH_DATA_BASE`, `MONGO_DB_AUTH_USER`, `MONGO_DB_AUTH_PWD`,
  `KEY_STORE_PWD`, and `TRUST_STORE_PWD` from the store. `$ spring-start`
  and `$ spring-restart` run the same wipe after every relaunch (they
  reseed the secrets first — see
  [../architecture/boot-sequence.md](../architecture/boot-sequence.md)).
  Removal zeroes the stored arrays; the
  live `MongoClient`/`MongoCredential` and SSL contexts built earlier retain
  whatever the driver/JSSE copied internally — the wipe bounds the store,
  it does not rewrite driver internals.
- **`$ rb-modules` rebuild cycle**: the infra-plane overlay
  (`InfraPlaneBuildModulesCommand` →
  `SpringRuntimeModule.rebuildConfigurationModules()`) runs a wider
  **clear → reseed → clear** sequence under the lifecycle lock: the five
  secrets are cleared first so the fill-if-absent env loaders
  (`MongoDBSecrets_EnvLoader`, core env secret loaders) pick up
  `$ env-edit`-ed values, both secret layers are then reseeded in boot
  order (core env → core remote → L2 env → L2 remote — `VAULT_USE` gating
  unchanged, so a Vault fetch still wins over env values), and the store is
  cleared again to preserve the secrets-absent steady state. A failed
  `loadEnvData` aborts **before** the first clear (store untouched); a
  reseed failure after the clear leaves a partially-empty store and the
  command error advises re-running `$ rb-modules` or `$ spring-start`.

## What is never logged

- No infra-plane code path logs a secret **value**. Every loader/setter log
  message carries only the secret **key name** (e.g. `"Secret
  [MONGO_DB_AUTH_USER] is missing."`) — verified across
  `MongoDBSecrets_EnvLoader`, `AdditionalVaultSecrets_EnvLoader`,
  `AdditionalSecrets_Loader`, `MongoDBSetter`, and `Main`.
- `LxSecretStoreInt` `ProcessingResult` payloads carry `char[]` copies only
  inside `use`/`get` actions; messages contain key names, never contents.
- Core's `VaultServerAdapterModule` deliberately suppresses throwable
  propagation when building the Vault request because `URISyntaxException` /
  `IllegalArgumentException` messages can embed the secret path/token — only
  a static message is emitted.
- `Service_Model.authHashKey` and `Token_Model.id` are annotated
  `@Sensitive` (`core.tools.security.Sensitive`, a marker only) and hold
  SHA-256 hashes, not clear credentials — see
  [security-model.md](security-model.md) and
  [../api/components/auth-hash-support.md](../api/components/auth-hash-support.md).

## Known limitations (documented, not hidden)

- **`String` intermediates exist.** `environment.parseCharArray` results are
  `char[]`, but `AdditionalSecrets_Loader.requireText`/`putSecrets`,
  `MongoDBSetter.buildMongoCredential` (`new String(user)`,
  `new String(dataBase)`), and core's `VaultServerAdapterModule.buildVaultRequest`
  all create immutable `String` copies that the JVM/GC may retain until
  collected — `char[]` discipline cannot defeat heap retention (same
  limitation class core documents for its token secrets). The code minimizes
  scope and nulls references where the API allows.
- **The `Auth-Clear-Key` request path is `String`-based by design** — see
  [../api/components/auth-hash-support.md](../api/components/auth-hash-support.md);
  the `char[]` rules apply to stored/boot-time secret material, not the
  per-request header hash.
- **`isServiceAuthorized` compares hashes in constant time** via
  `AuthHashSupport.compareAuthHashes` (`MessageDigest.isEqual` over the
  canonical SHA-256 hex bytes) — the earlier `String.equals` drift was
  fixed; the comparison contract is recorded in
  [security-model.md](security-model.md).

## Related

- [security-model.md](security-model.md) — how `authHashKey` and the
  `dataBaseList`/ownership grants are enforced.
- [data-models.md](data-models.md) — `@Sensitive` fields and collection
  namespace env vars.
- [../api/components/auth-hash-support.md](../api/components/auth-hash-support.md)
  — the SHA-256 credential-hash path.
- [../architecture/boot-sequence.md](../architecture/boot-sequence.md) —
  where `loadEnvSecrets`/`loadRemoteSecrets` run in the boot order.
- [../architecture/request-flow.md](../architecture/request-flow.md) —
  request-time credential flow.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-22
