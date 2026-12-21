# Verification — spring-lifecycle-commands

## Automated (CI-parity commands)

Run from repo root `/home/main/Projects/Repositories/own/apps/infra-plane`:

```bash
# Full verify: compile + unit tests + jacoco — identical to CI verify job
# (.github/workflows/ci.yml:68)
mvn -B -ntp -f ./infra-plane/pom.xml clean verify

# Documentation gate — identical to CI docs job (.github/workflows/ci.yml:102)
bash tools/docs/check-docs.sh
```

Compile-only fast loop during implementation:

```bash
mvn -B -ntp -f ./infra-plane/pom.xml -q compile
mvn -B -ntp -f ./infra-plane/pom.xml -q test-compile
```

Optional jcstress (opt-in profile, `-Pjcstress`, `infra-plane/pom.xml:119`):

```bash
mvn -B -ntp -f ./infra-plane/pom.xml -Pjcstress verify
```

Only needed if the open question on a jcstress scenario for
`SpringRuntimeModule` is approved; existing scenarios live under
`src/test/java/io/github/dp3510/infra_plane/jcstress/`.

## Unit test coverage required (step `tests`)

Test files under `infra-plane/src/test/java/io/github/dp3510/infra_plane/`:

- `modules/SpringRuntimeModuleTest.java`
- `commands/lifecycle/` command tests (same or separate file per repo layout;
  existing tests are flat per-package, e.g. `loaders/env/*Test.java`).

Test infrastructure available (verified):

- `ModuleManager.resetForTests()` — clean module/secret state per test
  (`MongoDBSecrets_EnvLoaderTest.java:28-34`).
- `EnvironmentModule.of(Map<String,String>)` — fake `LxEnvironmentInt`.
- `LxDataLoadControllerInt` is a core interface — hand-roll TWO recording
  fakes (one standing in for core `DataLoadControllerModule`, one for
  `L2DataLoadController`) returning `ProcessingResult.success(...)`; assert
  call ORDER: core `loadEnvSecrets` → core `loadRemoteSecrets` → L2
  `loadEnvSecrets` → L2 `loadRemoteSecrets`, all before `runner.run`.
- `SpringBootApplicationRunner.DEFAULT_PROPERTIES` (package-private static
  `Map`) — assert it contains `server.shutdown=graceful` and
  `spring.lifecycle.timeout-per-shutdown-phase=30s` (cheap regression guard,
  completeness critic finding 4).
- `SpringApplicationRunnerInt` fake returns a real lightweight
  `org.springframework.context.annotation.AnnotationConfigApplicationContext`
  (no web server, no component scan) — gives working `isActive()`/`close()`.
- For "already registered repository module" assertions: register a fake via
  `ModuleManager.addModule(Configs_RepositoryInt.class, proxyOrFake)` before
  `stop()`, assert `ModuleManager.getModule(Configs_RepositoryInt.class) ==
  null` after (use `java.lang.reflect.Proxy` or a minimal fake impl — no
  Mockito in repo).

Required cases:

1. `stop()` on never-started holder → WARNING-ish result, context stays null,
   no exception.
2. `stop()` on active fake context → `isActive()` false afterwards; the four
   repository typed modules removed; `isRunning()` false.
3. `stop()` twice → second is benign (WARNING), no double-close error.
4. `start()` when running → rejection, runner NOT invoked again, no secret
   reload calls.
5. `start()` happy path → BOTH data-load controllers invoked in boot order
   (core env → core remote → L2 env → L2 remote) BEFORE runner.run (recording
   fakes); secrets cleared after (assert
   `ModuleManager.getSecretManager().exist(key)` false for the five keys
   after seeding them in setup); context stored.
6. `start()` secret-reload failure (each of the four load steps) → runner
   NOT invoked, state stays STOPPED.
7. `launchInitial(args)` → runner invoked, NO secret reload calls on either
   controller, context + args stored.
8. Runner throwing/returning failure → ERROR result, `applicationContext`
   stays null, retry possible — AND `removeStaleRepositoryModules()` ran:
   pre-register fake repository modules before the failed run, assert they
   are gone afterwards (critic finding 2). A subsequent successful `start()`
   must see fresh registrations, not putIfAbsent rejections.
8b. `stop()` on already-stopped holder → still runs the idempotent
   `removeModule`×4 cleanup (heals failed-start residue), returns
   WARNING-level result, no exception.
9. Concurrency: N threads race `start()`/`stop()` → all transitions
   serialized; assert exactly one close per active context and final state
   consistent (precedent: `SavedEntitiesCacheConcurrencyTest`).
10. Commands: `SpringStopCommand`/`SpringStartCommand` with no
    `"spring-runtime"` additional module → ERROR log, no exception escapes
    `processing()`.
11. `clearSecrets()` removes exactly the five keys and tolerates absent
    secret manager entries.

Edge inputs: null `args` to `launchInitial` (store as-is; `app.run(null)` is
legal but document), empty args.

## Manual / exploratory verification (operator runbook)

Prereqs: service built (`mvn -B -ntp -f ./infra-plane/pom.xml clean package`
or run via existing launcher), MongoDB + secrets env configured per
`expl/environment/*.env.example`, terminal access.

1. Boot service → confirm `<=== L2 ADDITIONAL-INFRA-PLANE STARTED ===>` and
   Spring port listening (auto-start preserved).
2. `$ help` → "Spring lifecycle" group lists `$ spring-stop` /
   `$ spring-start`.
3. Baseline: `$ ls-services` works; HTTP endpoint responds.
4. `$ spring-stop` → observe graceful drain logs; port refuses new
   connections (curl fails); `$ ls-services`, `$ rl-services`(DB-backed
   commands will error on dead MongoClient? — NOTE: after stop, repository
   modules are REMOVED, so `$ rl-*`/`$ pg-*` should report module-missing
   errors cleanly rather than routing to dead client — verify behavior and
   document), `$ ls-*` still work; **JVM stays alive** (process does not exit —
   the initTerminal(false) proof).
5. `$ spring-start` → secrets reseeded silently, new context up; port serves
   again; `$ rl-services` succeeds (fresh repository re-registered).
6. Repeat stop→start cycle once to prove repeatability.
7. `$ spring-stop` twice → second reports already-stopped WARNING.
8. `$ spring-start` while running → already-running WARNING.
9. Optional stress: fire concurrent HTTP request during `$ spring-stop` →
   in-flight completes, new refused.

Record outcomes in `STATUS.md` verification evidence log.

## Docs gate

`bash tools/docs/check-docs.sh` must pass; touched pages carry accurate
`**Last verified:** 2.0.0-beta-01 — <YYYY-MM-DD>` footers — the
`<version> — ` prefix is REQUIRED by `tools/docs/check-freshness.py` rule 1
(existing pages use e.g. `2.0.0-beta-01 — 2026-12-18`) — per
`docs/DOCUMENTATION_STANDARDS.md`. Docs/2.0.0 frozen-tree pages: footer
optional but must stay valid if present.
