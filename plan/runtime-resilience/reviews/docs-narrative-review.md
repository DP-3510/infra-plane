# Review — docs-narrative (runtime-resilience, FINAL step)

- Step: `docs-narrative` (stage: docs)
- Review round: 1
- Date: 2026-12-19
- Verdict: **APPROVED**

## Evidence inspected

Reviewer-produced:

- `bash tools/docs/check-docs.sh` run independently → **docs checks: OK**
  (markdownlint 0 issues / 148 files, check-links OK 0 violations,
  check-mermaid OK 16 blocks, check-freshness OK 0 warnings).
- `git diff` of README.md, docs/architecture/*, docs/guides/*,
  docs/2.0.0/*, docs/operations/platform-support.md,
  docs/development/onboarding.md, docker/**, expl/**, CHANGELOG.md.
- Spot-verified registry-owned pages the narrative links to:
  `docs/operations/known-issues.md` (read in full).

Code cross-checked against landed implementation:

- `commands/status/MongoStatusCommand.java` (full read) — SKIPPED/UNKNOWN/
  EXISTS/MISSING gating.
- `setters/MongoDBSetter.java` (`mongoClient()` null-degradation paths,
  `MongoCollectionFactory.getCollection`/`collectionExistenceCheck`).
- `modules/SpringRuntimeModule.java` (`restart()`, `performStart/performStop`,
  `rebuildConfigurationModules`, `reseedSecrets`, `clearSecrets`,
  `refreshDataLoadControllersIfNeeded`).
- `commands/modules/InfraPlaneBuildModulesCommand.java` (full read —
  `$ spring-restart` advisory gated on `isRunning()`).
- `setters/L1CommandSetter.java` — counted registrations: 20 `placeCommand`
  + 2 `replaceCommand` = 22, matching the docs claim.
- `modules/MongoDBModule.java` — statics are plain `public static`,
  non-`volatile` (claim verified).
- `execution/SavedEntitiesExecutor.java:90-98` — rl-* guard is
  spring-running + `MONGO_DB_USE && WERE_LOADED` (USE=true-client-failed
  residual claim verified).
- `loaders/env/MongoDBSecrets_EnvLoader.java` (fill-if-absent via
  `exist()` guards) vs `loaders/remote/AdditionalSecrets_Loader.java`
  (unconditional `put`) + `reseedSecrets()` order (env then remote) →
  "Vault wins on reseed for Vault-managed keys" verified TRUE.
- `Main.java:93` — `SpringRuntimeModule.clearSecrets()` invoked post-launch
  (expl/vault claim verified; no `Main.clearSecrets` refs remain).
- `repositories/implementations/Configs_RepositoryImpl.java` — FACTORY
  stored, per-call `collection()` resolution (spot-checked; pattern
  matches Universal_RepositoryImpl idiom).

## Findings

No blocking findings.

### Acceptance criteria check

1. **Boot-sequence/rebuild/lifecycle narratives** — all required topics
   present and accurate: `$ rb-modules` overlay sequence (core delegation →
   env refresh → loadEnvData → clear→reseed→clear → perf-cache invalidation)
   with the `$ spring-restart` advisory only when `isRunning()`
   (InfraPlaneBuildModulesCommand.java:70-71); `$ spring-restart` atomic
   transition + degrade-to-start on stopped holder + honest stopped state on
   relaunch failure (SpringRuntimeModule.java:115-147, boot-sequence.md
   failure table); degraded mongo mode (mongoClient()→null, factory wraps
   null client via ObjectProvider, context launches); rl-* precondition incl.
   `MONGO_DB_USE=false` and the USE=true-client-failed residual;
   lazy per-call resolution with the live `collectionExistenceCheck` probe
   cost per call (MongoDBSetter.java:256); non-volatile `MongoDBModule`
   statics caveat. All TRUE per code.
2. **No planned-but-unlanded behavior** — every documented command exists
   and is registered (`$ spring-restart`, `$ mongo-status`, `$ iperf-stats`,
   `$ rb-modules` overlay); no claims about unlanded features found.
3. **Stale-claim sweep** — all flagged fixes verified TRUE:
   - platform-support (both copies): "unreachable mongo fails startup" →
     per-call probe + degraded mode — correct per `mongoClient()` null path.
   - collections argument pages ×5 + INFRASTRUCTURE_DATA_BASE_NAME:
     "constructor getCollection" → per-call lazy — correct.
   - `clearSecrets` refs → `SpringRuntimeModule` (incl. Main invocation,
     spring-restart/rb-modules coverage) — correct.
   - docker mongodb.env/.md + java-21 env examples + file-logging.env.example:
     "bean fails at startup" → degraded mode — correct.
   - expl/vault-expectations: `Main.clearSecrets()` →
     `SpringRuntimeModule.clearSecrets()` — correct.
   - collections.env/README provisioning claims → per-call probe — correct.
   - MONGO_DB_AUTH/USE/secrets pages: auth-secrets-missing now SECURITY +
     degraded (no unauthenticated client) — matches MongoDBSetter.java:78-83.
4. **Footers/format** — touched evergreen pages carry
   `**Last verified:** 2.0.0-beta-01 — 2026-12-19`; `docs/2.0.0/**` exempt per
   convention; check-freshness reports 0 warnings.
5. **Diff scope** — docs/markdown/env-comment files plus this step's
   STATUS.md row; code/test changes in the working tree belong to the
   earlier approved implementation steps (uncommitted initiative state),
   not to this step.

### Non-blocking observations

- README's limitations list says the items are "tracked in
  docs/operations/known-issues.md"; the page covers statics non-volatility,
  bean-bound-at-creation, the rl-* residual, and degraded mode, but does not
  literally mention "process-env changes still need a container recreate"
  (a true general statement — `EnvironmentModule` wraps a fixed
  `System.getenv()` snapshot per configuration.md). Acceptable; the link
  targets the limitations page as a family.
- `docs/2.0.0/components/README.md` says the factory is "injected into all
  five repository constructors" — accurate (4 saved repos +
  Universal_RepositoryImpl) and registry-owned/approved.

## Re-review required?

No. Step is docs-only, gate is green, and every spot-checked claim matches
the landed code.
