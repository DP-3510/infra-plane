# Config-module pattern research (agent 4799fc6b, 2026-12-19)

## Module inventory — only TWO real config modules
- MongoDBModule (modules/MongoDBModule.java:7-26): public static fields +
  WERE_LOADED; populated by MongoDBModule_EnvLoader (env DATA) — NOT a
  LxBuildableInt builder. Secrets via MongoDBSecrets_EnvLoader (env) /
  AdditionalSecrets_Loader (Vault). NO stats command.
- InfraPlanePerformanceModule: instance POJO + ARE_SET, builder
  InfraPlanePerformanceModuleBuilder (LxBuildableInt) registered in
  BuilderRegistry under "infra-plane-performance"; typed module via
  ModuleManager.addModule; rebuilt by L2DataLoadController.loadEnvData.
  NEVER rebuilt by $ rb-modules.
- Others: EndPointModule (constants), SpringRuntimeModule (additional
  module "spring-runtime"), SpringBootApplicationRunner/Int.

## $ rb-modules mechanics (core)
- BuildModulesCommand → ModuleBuilderControllerModule iterates TWO FIXED
  key lists: BASIC (debugging, file-logging, main, performance,
  performance-tuning, execution, root-protection, security, progress) +
  ADDITIONAL (vault, network, clients). Does NOT touch app modules.
- Re-reads env (env-edit overlays apply); does NOT re-run secret loaders.
- BuilderRegistry.getBuilderKeys() exposes all keys incl. app builders;
  ModuleBuilderControllerModule preserves foreign-class entries.
- No extension point — needs app-side rebuild command (replaceCommand
  overlay like $ help) iterating BuilderRegistry non-core keys + app
  env-data/secret loaders.

## L2DataLoadController (monolithic, loaders/L2DataLoadController.java)
- loadEnvData: MongoDBModule_EnvLoader → MongoDBModule statics; then
  InfraPlanePerformanceModuleBuilder → typed module.
- loadEnvSecrets: MongoDBSecrets_EnvLoader → MONGO_DB_AUTH_*; SKIPS when
  VAULT_USE on or MONGO_DB_AUTH off; FILL-IF-ABSENT semantics (!exist check)
  — env-edit changes do NOT overwrite existing secrets on rebuild.
- loadRemoteSecrets: AdditionalVaultSecrets_EnvLoader (coords
  ADDITIONAL_VAULT_SECRET_*) → AdditionalSecrets_Loader (Vault fetch,
  requires VAULT_USE + MONGO_DB_AUTH, getPreferredHttpClient, removes
  coords after use).
- loadRemoteData: no-op.

## Core secret flow (DataLoadControllerModule)
- loadEnvSecrets → NetworkSecretsEnvLoaderModule (KEY_STORE_PWD,
  TRUST_STORE_PWD); skips when VAULT_USE or SSL off.
- loadRemoteSecrets → VaultSecretsEnvLoaderModule (NTW_VAULT_SECRET_*) →
  NetworkSecretsLoaderModule (multi-client fallback).

## VAULT_USE gating convention (consistent)
- env secret loaders SKIP when VaultModule.VAULT_USE=true
- remote loaders SKIP when VAULT_USE=false
- coords self-remove after successful fetch

## Existing stats commands
- NO infra-plane stats commands at all. 18 registrations: help, ls-*/rl-*/
  pg-* ×5, spring-stop, spring-start.
- Core: $ sec-stats (counts+keys only), $ vlt-stats, $ cli-stats, $ mod-stats,
  $ exe-stats/$ exe-status, $ prf-stats.

## Confirmed gap states
- 4 repos eager getData() → null COLLECTION (Tokens static).
- Universal_RepositoryImpl = correct lazy pattern (adopt).
- $ spring-restart, $ mongo-status absent.
- rl-*/pg-* NO guard for WERE_LOADED/isRunning/repo availability.
- mongoClient null bean → context launch fails.
