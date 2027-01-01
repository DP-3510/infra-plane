# Gap sweep — silent-failure patterns (researcher dfb590b0, 2026-12-19)

Full report delivered by subagent; condensed evidence. Paths relative to
infra-plane/src/main/java/io/github/dp3510/infra_plane/.

## 1. Null-tolerant static resolution
- ALL 4 named repos cache `factory.getCollection(...).getData()` in ctor →
  null COLLECTION → query-time NPE. They also self-register in ModuleManager
  even when COLLECTION==null (deferred failure).
  - Configs_RepositoryImpl.java:30-32, Services_RepositoryImpl.java:32-34,
    ServiceReports_RepositoryImpl.java:30, Tokens_RepositoryImpl.java:36
    — Tokens' COLLECTION is `private static` (line 29), outlives context.
- Universal_RepositoryImpl.java:51-58 = CORRECT pattern: stores FACTORY,
  resolves per call, guards every getData() with getSuccess(). Adopt this.
- QuickEntitiesAccess fetchRequiredModule guarded; caveat: null-repo vs
  not-found collapse → misleading ACCESS DENIED (observability).
- Controllers' authHashResult.getData() all guarded. Safe.
- MongoDBSetter.getCollection logs missing collection at INFO (line 177-178)
  — should be WARNING/ERROR; success logged per-request = noise.

## 2. Static module fields — MongoDBModule
- EnvLoader well-formed (WERE_LOADED=false on failure).
- Statics never re-read on $ spring-start (secrets-only reseed) — env
  corrections between stop/start don't apply. Deliberate? open question.
- Services capture dataBaseName/collectionName from statics at bean
  construction (e.g. Tokens_Service.java:20-21) — null bake-in risk if
  statics null at construction.

## 3. Secret-dependent construction
- mongoClient() returns null when !WERE_LOADED (MongoDBSetter.java:38-41) →
  mongoCollectionFactory autowire fails → WHOLE CONTEXT FAILS. Boot-blocker.
- MONGO_DB_AUTH=true + missing secrets → silent UNAUTHENTICATED client
  (exist() checks skip credentials, no error). Lines 61-66.
- buildMongoSSLContext() null → SSL enabled with JVM default context,
  silently different trust path. Lines 51-56, 100-145.
- Trust/key store pwd missing → null password proceeds to load(). Lines
  106-108, 122-124.
- SpringRuntimeModule.clearSecrets double-logs null secret manager (cosmetic).

## 4. RAM cache vs DB divergence
- SavedEntitiesReloadTask.java:122: wipe() then refetch per id → while
  Spring stopped, repo modules removed → every refetch fails → caches end
  EMPTY, only WARNING. NOT healed by spring-start. silent-wrong-data.
- Saved* update() no-ops on absent key → newly placed entity not cached
  (eventually consistent, silent).
- enforceSizeBound logs eviction via error(WARNING) — cosmetic.

## 5. Error swallowing
- Universal_RepositoryImpl.performanceConfig() returns defaults on exception.
- SecurityController fails closed but repo-down vs denied indistinguishable.

## 6. Restart-safety leftovers
- Universal_RepositoryImpl not in ModuleManager — nothing stale reachable. OK.
- SavedEntitiesExecutor static REGISTERED_WORKLOADS identity-checked. OK.
- addModule putIfAbsent fragility: new repo types must be added to
  removeStaleRepositoryModules list — fragile coupling, needs comment/test.
- SpringRuntimeModule handles repo cleanup + secrets reseed correctly.

## 7. Observability gaps
- NO DB-status command: only help/ls-*/rl-*/pg-*/spring-stop/spring-start.
- EndPointModule has commented-out *_STATUS_ENDPOINT constants.
- Base_Controller exposes GET /infra-plane/status → static string only.
- Recommend: $ mongo-status command probing collectionExistenceCheck for
  known collections + WERE_LOADED/client state.

## Severity table (researcher's)
| Finding | Severity | spring-start heals? |
| 4 repos null COLLECTION NPE | runtime-NPE | only if collection exists at ctor |
| Tokens static COLLECTION | runtime-NPE/stale | yes on relaunch |
| mongoClient null bean | boot-blocker | no |
| auth secrets missing → unauth client | silent-wrong-data | yes if reseeded |
| SSL ctx/pwd null degrade | silent-wrong-data | partial |
| rl-* while stopped wipes caches | silent-wrong-data | NO |
| MongoDBModule statics stale | silent-wrong-data | NO |
| repo-down vs denied logs | observability | — |
| no DB status command | observability | — |
| getCollection INFO log | cosmetic | — |
