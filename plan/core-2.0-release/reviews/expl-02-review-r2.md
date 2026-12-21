# Review — expl-02 re-review r2 (focused fix verification)

- Step: expl-02 (N5, supersedes expl-01)
- Stage: review r2 (focused re-review of CHANGES_REQUESTED fixes)
- Date: 2026-12-18
- Reviewer: independent reviewer subagent
- Verdict: **APPROVED**

## Scope

Verify only the fixes for the two blocking findings from
`reviews/expl-02-review.md` plus the implementer's additional comment fixes
(`mongodb.env.example`, boot warnings in `file-logging.env.example` /
`execution-module.env.example`). All r1 verification stands.

## Evidence inspected (all produced by this reviewer)

1. **`expl/README.md:173`** — now reads "documents the **thirteen**
   `EXECUTION_MODULE_*` knobs". Independently re-counted distinct
   `EXECUTION_MODULE_*` variables parsed in core @646502d
   `builders/env/modules/ExecutionModuleBuilder.java`: exactly **13**
   (ENABLED, MAX_CONCURRENCY, MAX_WORKLOADS, MAX_PARALLEL_TASKS_PER_WORKLOAD,
   MAX_CYCLES, QUEUE_CAPACITY, SHUTDOWN_DRAIN_MS, FAILURE_POLICY,
   CANCELLATION_ENABLED, CANCELLATION_ABANDON_TIMEOUT_MS,
   ACTIVITY_WATCH_INTERVAL_MS, METRICS_ENABLED, METRICS_LOG_INTERVAL_MS).
   Matches `expl/environment/execution-module.env.example`, which documents
   the same 13 (one commented var per line, lines 18-61). FIXED.

2. **`expl/docker/java-21-template-expectations.md:18`** — now reads "the
   project's Java 21 / **Spring Boot 4.x** toolchain". Verified against
   `infra-plane/pom.xml:8-12`: parent `spring-boot-starter-parent`
   **4.2.0**. "4.x" is accurate. FIXED.

3. **`docker/java-21/infra-plane-env/mongodb.env.example`** — new comment
   block verified line-by-line against source:
   - "MONGO_DB_USE has NO default and must be set explicitly": confirmed —
     `MongoDBModule_EnvLoader.java:40` calls the no-default
     `environment.parseBoolean("MONGO_DB_USE")`; core
     `Parse.toBoolean(varName, varValue)` (Parse.java:132-134) errors on
     null/empty, so unset → `tryToLoad` fails → `processing()` sets
     `WERE_LOADED=false` and returns error → bootstrap fails.
   - "when it is false the whole MongoDB group ... is skipped": confirmed —
     loader lines 44-48 clear all dependent fields and return success early.
   - "MongoDBModule_EnvLoader still sets WERE_LOADED=true with host/port
     cleared": confirmed — `validate()` lines 100-101 returns true when
     `MONGO_DB_USE == false`; host/port were nulled by
     `clearDependentModules()` (lines 26-37).
   - "MongoDBSetter builds a ServerAddress from null coordinates and the
     MongoClient bean fails during Spring context startup": confirmed —
     `MongoDBSetter.java:46-48` calls
     `new ServerAddress(MongoDBModule.MONGO_DB_HOST, MongoDBModule.MONGO_DB_PORT)`
     with `MONGO_DB_PORT` typed `Integer` (MongoDBModule.java:11) → null
     unboxing/invalid coordinates → `@Bean` throws → context startup fails.
   Comment is now accurate. FIXED.

4. **`expl/environment/file-logging.env.example:9-14`** — added warning:
   "MONGO_DB_USE has no default and the eight MongoDB variables are
   mandatory — merge this file with minimal-mongo/mongo-auth/vault-secrets
   ... MONGO_DB_USE=false is not a supported 'no database' mode: WERE_LOADED
   stays true with cleared host/port and the MongoClient bean fails during
   Spring context startup." All claims verified against the same source
   evidence as item 3. Accurate.

5. **`expl/environment/execution-module.env.example:10-14`** — added warning:
   "documents tuning knobs only — every value is commented out and the file
   cannot boot the service by itself. Merge it with a MongoDB scenario ...
   All knobs have defaults; the commented values below are the shipped
   defaults." Verified: all 13 vars are commented out (lines 18-61);
   `ExecutionModuleBuilder` uses defaulted `parse*` overloads for every knob
   (defaults confirmed in r1). Accurate.

6. **`bash tools/docs/check-docs.sh`** — re-run by this reviewer: **EXIT 0**
   (markdownlint 93 files, 0 issues; check-links OK; mermaid 16 blocks OK;
   freshness OK).

7. **No new issues in the fix diff.** `git status` on `expl/` shows only the
   expected artifacts (`M expl/README.md` + untracked `expl/{docker,
   downstream,environment,vault}/` from this step); `docker/` shows
   `M docker/README.md` + untracked `docker/java-21/` — the
   `mongodb.env.example` change is comment-only within an already-approved
   docker-02 artifact, consistent with the fix-cycle log. No `src/` changes
   by this step. No residual "fourteen"/"Spring Boot 3.5" strings in expl/
   (grep clean).

## Findings

None blocking. Both r1 blocking findings are fixed correctly, the additional
comment corrections are accurate against source, the docs gate is green, and
no new issues were introduced.

## Non-blocking observations

- `file-logging.env.example:10` says "the eight MongoDB variables are
  mandatory" — strictly, when `MONGO_DB_USE=false` only `MONGO_DB_USE` is
  parsed and the other eight are not required (but the false mode itself
  fails at the MongoClient bean). The sentence's intent — you must merge a
  MongoDB scenario to boot — is correct and the same phrasing was accepted
  in r1 for `minimal-mongo.env.example`. Not a defect.
- The historical "all 14" wording remains in the impl-expl02 STATUS agent
  log (line ~271); r1 already noted historical logs need no fix.

## Re-review requirement

None — step is approved.
