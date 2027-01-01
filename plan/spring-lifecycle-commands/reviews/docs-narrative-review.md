# Review — docs-narrative (round 1)

- Step: `docs-narrative` (stage: docs)
- Initiative: `spring-lifecycle-commands`
- Date: 2026-12-19
- Reviewer verdict: **APPROVED**

## Evidence inspected

### Code ground truth (read directly)

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/Main.java` (full file,
  104 lines): `initTerminal(false)` at :42 with the non-daemon comment;
  `springBootStart` (:76-102) creates `SpringRuntimeModule`,
  `addAdditionalModule("spring-runtime", …)`, `launchInitial(args)` with the
  "no secret reseed on the boot path" comment, `clearSecrets()` only after
  launch success, and every failure → `ProcessingResult.error` +
  `ShutdownControllerModule.shutdown(1)` + `return` in `main()` (:55-59).
  No `Main.clearSecrets` method exists anymore — the stale-reference finding
  below is real.
- `modules/SpringRuntimeModule.java` (full file, 275 lines):
  `reseedSecrets()` (:192-218) calls **only** `loadEnvSecrets()`/
  `loadRemoteSecrets()` on `coreDataLoadController` then `l2DataLoadController`
  — never `loadEnvData`/`loadRemoteData`. Order verified:
  core env → core remote → L2 env → L2 remote. `start()` reseeds before
  `launch(launchArgs)` and calls `clearSecrets()` after; `launchInitial`
  (:89-110) performs neither reseed nor clear. `stop()` (:113-156) does a
  conditional graceful `context.close()`, then **unconditional**
  `removeStaleRepositoryModules()` ×4 (`Configs_/Services_/ServiceReports_/
  Tokens_RepositoryInt`), nulls context + launchArgs, WARNING when
  already-stopped. `launch` failure paths (null context :228-235, exception
  :242-250) both run `removeStaleRepositoryModules()`. `clearSecrets()`
  (:169-190) removes exactly the five keys.
- `modules/SpringBootApplicationRunner.java` (full file): `DEFAULT_PROPERTIES`
  = `server.shutdown=graceful` + `spring.lifecycle.timeout-per-shutdown-phase=30s`
  (:19-22, `public static final`), banner/startup-info off, logging muted to
  WARN inside `run()` (moved from Main per plan recommendation — all launch
  paths share it).
- `loaders/L2DataLoadController.java` (full file): `loadEnvData` populates
  `MongoDBModule` statics + perf module; `loadEnvSecrets`/`loadRemoteSecrets`
  are secrets-only (`MongoDBSecrets_EnvLoader`,
  `AdditionalVaultSecrets_EnvLoader` + `AdditionalSecrets_Loader`).
- `commands/lifecycle/Spring{Start,Stop}Command.java`: thin
  `LxNonInteractiveCommandInt` adapters over `SpringRuntimeModule.get()`.
- Core (read-only): `ModuleManager.initTerminal(boolean)`
  (`sdks/core/.../core/core/ModuleManager.java:1123-1145`) — daemon by
  default, `initTerminal(false)` documented as the keep-alive opt-in;
  `EnvironmentModule` (`sdks/core/.../core/tools/EnvironmentModule.java:28-56`)
  wraps `System.getenv()` in an **unmodifiable copy** — the "immutable env
  snapshot" claim is accurate.

### Docs diffs reviewed (all 11 assigned files)

- `docs/architecture/boot-sequence.md` — mermaid adds `SRM`/`Runner`
  participants, `initTerminal(false)` annotation, `$ spring-stop`/`$ spring-start`
  in the placeCommand line, `launchInitial` (no reseed), context captured in
  holder, two runtime-lifecycle `Note` lines (split into two Notes because
  `<br/>` inside a sequenceDiagram Note fails check-mermaid — sensible,
  gate-verified). Phases 0-3 rewritten accurately; failure table gained the
  boot-failure row and four runtime rows matching real behavior.
- `docs/architecture/README.md`, `docs/architecture/module-orientation.md` —
  descriptions, package rows, `ModuleManager` accessor table (`removeModule`,
  additional-modules row, `Main.clearSecrets`→`SpringRuntimeModule.clearSecrets`)
  all match landed code.
- `docs/2.0.0/getting-started.md` — feature bullet, startup-order sentence,
  `$ help` enumeration, wipe attribution. Frozen `docs/2.0.0/` tree carries no
  `Last verified` footers anywhere (verified by grep) — consistent.
- `docs/guides/getting-started.md`, `docs/guides/configuration.md`,
  `docs/operations/known-issues.md` — boot order, command surface, and the
  secrets-only-reseed carve-out all accurate (see finding analysis below).
- `docker/README.md`, `docker/{development,production-balanced,
  production-memory-bound}/README.md` — one-to-three-line operator notes,
  accurate and minimal.

### Commands run by this reviewer

- `bash tools/docs/check-docs.sh` → **exit 0** (markdownlint 0 issues / 148
  files; check-links OK; check-mermaid OK, 16 blocks; check-freshness OK).
  This also resolves the boot-sequence.md mermaid parse error that
  docs-registry's evidence log flagged as pending this step.
- `git status`/`git diff --name-only` — working tree contains the initiative's
  uncommitted code + docs-registry + docs-narrative changes together;
  `plan/` is gitignored (`.gitignore:50`). The 11 docs-narrative files show
  only step-scoped edits; other modified docs files belong to docs-registry's
  declared touches.
- Footers: all six evergreen touched pages carry
  `**Last verified:** 2.0.0-beta-01 — 2026-12-19`.

## Acceptance criteria check

1. `check-docs.sh` passes — **verified by reviewer, exit 0**. ✔
2. `mvn clean verify` still passes — reused implementer evidence
   (`Tests run: 147, Failures: 0, Errors: 0`, BUILD SUCCESS); docs-only step,
   no code touched by this step, and the tests reviewer independently ran the
   same command green. Acceptable reuse. ✔
3. No claims about unlanded behavior — every load-bearing claim traced to
   code (see below). Footers correct. ✔

## Subtle-claim verification (the carve-out)

`docs/guides/configuration.md` + `docs/operations/known-issues.md` claim:
`$ spring-start` reseeds **secrets only**, never `loadEnvData`/`loadRemoteData`,
so `MongoDBModule` statics / collection names / `INFRA_PLANE_*` / core
`NetworkModule` settings cannot change via restart, while Vault-fetched secret
values CAN. Verified against `SpringRuntimeModule.reseedSecrets()`
(:192-218 — secrets loaders only, both layers) and `L2DataLoadController`
(secrets methods touch only the secret store). `EnvironmentModule` is an
unmodifiable copy of `System.getenv()` — env-sourced secrets are identical on
every restart; remote loaders re-fetch Vault. The carve-out is **correct**.

## Findings

### Blocking

None.

### Non-blocking / follow-up for orchestrator

1. **Stale `Main.clearSecrets` references exist in docs outside both docs
   steps' touch domains** (implementer flagged; verified by this reviewer —
   `Main.clearSecrets` no longer exists; wipe is now
   `SpringRuntimeModule.clearSecrets`, and `Main.java:85-94` line refs are
   stale too):
   - `docs/service/secrets-management.md` (:46, :51, :107, :123)
   - `docs/2.0.0/arguments/secrets/{MONGO_DB_AUTH_DATA_BASE,MONGO_DB_AUTH_USER,
     MONGO_DB_AUTH_PWD,ADDITIONAL_VAULT_SECRET_TOKEN,
     ADDITIONAL_VAULT_SECRET_PATH}.md`
   - `docs/2.0.0/arguments/core/README.md:52`
   - `docs/2.0.0/known-issues.md:39`
   - `docs/reference/configuration/README.md:41,137`
   - `docs/testing/guarantees-registry.md:67,111` — **note:** this file IS in
     docs-registry's touch domain and still carries `Main.clearSecrets` refs;
     docs-registry is IMPLEMENTED but not yet reviewed — its reviewer should
     catch this.
   Recommend a follow-up docs-sweep step or folding into publication cleanup.
2. `docs/architecture/boot-sequence.md` failure table has no row for a
   `clearSecrets()` failure at boot (Main treats it as fatal → `shutdown(1)`);
   pre-existing granularity, cosmetic only.
3. `docs/guides/getting-started.md` says `$ spring-start` relaunches "on the
   same port" — accurate because `NetworkModule.APP_PORT` is a bootstrap-time
   static; no env override exists. Fine as written.

## Another review pass required?

No — docs-only step, gate green, all claims verified against landed code.
