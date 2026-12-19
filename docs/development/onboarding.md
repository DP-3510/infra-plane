# Onboarding: clone, build, test, run, first contribution

This page walks a new contributor from an empty machine to a verified local
build and a first pull request against `io.github.dp-3510:infra-plane`. Every
command below is verified against this repository — the same commands CI runs
in [.github/workflows/ci.yml](../../.github/workflows/ci.yml) and
[CONTRIBUTING.md](../../CONTRIBUTING.md).

infra-plane is a **deployable Java 21 Spring Boot service** backed by MongoDB —
it has a `main` method and serves HTTP; it is not a library to embed. The Maven
project lives in the `infra-plane/` child directory of the clone root; there is
no aggregator POM, so all commands run from the clone root with `-f
infra-plane/pom.xml`.

## Prerequisites

| Requirement | Version | Enforced by |
|-------------|---------|-------------|
| JDK | Java 21 (`[21,22)` per the Maven enforcer) | `infra-plane/pom.xml` `enforce-build-requirements` |
| Maven | 3.8 or newer | `infra-plane/pom.xml` `enforce-build-requirements` |
| MongoDB | reachable instance | runtime requirement — repositories resolve collections per call (lazy probe); an unreachable MongoDB boots degraded, not refused |
| Node.js | 22 | only needed for the documentation checks below |

The core runtime dependency (`io.github.dp-3510:core:2.0.0-beta-01-SNAPSHOT`)
is resolved from the local Maven repository during development — install core
first when working across the DP-3510 workspace.

## 1. Clone

```bash
git clone https://github.com/DP-3510/infra-plane.git
cd infra-plane
```

The repository is public under the Apache License, Version 2.0. Local build
output under `infra-plane/target/` is gitignored build output — never commit
it.

## 2. Build and test

The canonical verification command — identical to the CI `verify` job:

```bash
mvn -B -ntp -f infra-plane/pom.xml clean verify
```

This compiles with `-Xlint:all -Werror`, runs the JUnit suite through Surefire,
and writes a JaCoCo coverage report to
`infra-plane/target/site/jacoco/index.html` (advisory only — no coverage
thresholds). To install the snapshot into your local Maven repository:

```bash
mvn -B -ntp -f infra-plane/pom.xml clean install
```

## 3. Test suite layout

There is a single Surefire tier — no `@Tag` groups or `excludedGroups` are
configured, so `clean verify` runs everything under
`infra-plane/src/test/java/io/github/dp3510/infra_plane/`:

| Area | Test classes |
|------|--------------|
| `builders/env/modules/` | `InfraPlanePerformanceModuleBuilderTest` — all-or-nothing `INFRA_PLANE_*` parsing |
| `execution/` | `SavedEntities{Reload,Purge}{Task,Workload}Test`, `SavedEntitiesExecutorEngineTest` (real-engine E2E incl. FAILED/CANCELLED outcomes and cross-store serialization), `SavedEntityStoreAdaptersTest`; `execution/` also holds the `Fake*` repositories/store fakes |
| `loaders/{env,remote}/` | `MongoDBModule_EnvLoaderTest`, `MongoDBSecrets_EnvLoaderTest`, `AdditionalVaultSecrets_EnvLoaderTest`, `AdditionalSecrets_LoaderTest` (stub `HttpClient`, no network) |
| `modules/` | `InfraPlanePerformanceModuleTest`, `InfraPlanePerformanceModuleSecurityTest` (`LxModuleSecInt` contract) |
| `tools/` | `AuthHashSupportTest` (SHA-256 vectors), `BatchingSupportTest` (chunk ranges), `tools/saved_entities/SavedEntitiesBoundsTest` (TTL/size eviction) |
| root | `TestInfrastructureSmokeTest` — JUnit/classpath sanity |

What the suite proves — and what it does not — is recorded row-by-row in
[../testing/guarantees-registry.md](../testing/guarantees-registry.md). Notably,
there are currently **no** controller/service/repository tests: HTTP
authorization behavior is verified by review and documented in
[../service/security-model.md](../service/security-model.md), not by automated
assertions.

## 4. Optional profiles

These profiles are **opt-in only** — they are not bound to the default
lifecycle, so plain `clean verify` never runs them:

| Profile | What it runs | Notes |
|---------|--------------|-------|
| `-Pjcstress` | JCStress concurrency stress scenarios under `src/test/.../jcstress/` (`SavedEntitiesCacheStressTest`, `InfraPlanePerformanceModuleSecurityStressTest`) via `org.openjdk.jcstress.Main` | `mvn -f infra-plane/pom.xml -Pjcstress verify`; bounded smoke: add `-Djcstress.iters=1 -Djcstress.time=50`; verdicts are reported, not gated (feat-05) |
| `-Prelease` | sources + Javadoc jars and GPG signing | maintainer-only release machinery; see [RELEASING.md](../../RELEASING.md) |

## 5. Run locally

The service needs the `MONGO_DB_*` environment family — see
[../guides/getting-started.md](../guides/getting-started.md) for the minimal
9-variable block and [../reference/configuration/](../reference/configuration/)
for every infra-plane-owned variable. Then:

```bash
java -jar infra-plane/target/infra-plane-2.0.0-beta-01-SNAPSHOT.jar
```

Smoke-test `GET /infra-plane/status` and `$ help` in the interactive terminal —
with the caveat that `/status` answers HTTP 500 under the default
`MAIN_MODULE_CORE_AUTO_START=false` (see
[../operations/known-issues.md](../operations/known-issues.md)).

## 6. Configure

Runtime configuration is environment-variable driven; there are no
`application.properties` files for service settings. The complete knob list
with real defaults is the [configuration reference](../reference/configuration/README.md)
(17 infra-plane-owned variables) plus the per-variable boot contracts under
[../2.0.0/arguments/](../2.0.0/arguments/); core-owned families are documented in
the core `docs/2.0.0/arguments/` tree.

## 7. Documentation checks

Docs are linted, link-checked, freshness-checked, and Mermaid-validated by a
**blocking** CI job. Before committing doc changes, run the same check locally:

```bash
npm ci --prefix tools/docs
bash tools/docs/check-docs.sh
```

This runs markdownlint, the internal link checker (`tools/docs/check-links.py`),
the Mermaid syntax check (`tools/docs/check-mermaid.mjs`), and the freshness
checker (`tools/docs/check-freshness.py`, which also validates the guarantees
registry's status enum). New pages must follow
[DOCUMENTATION_STANDARDS.md](../DOCUMENTATION_STANDARDS.md) and, for subsystem
pages, [templates/subsystem-page.md](../templates/subsystem-page.md) — including
the `Last verified` footer.

## 8. First contribution

1. **Work on `dev`, never `main`.** This repository is public under the Apache
   License, Version 2.0 and all changes land on `dev` first; promotion to
   `main` happens only after the GitHub CI run on `dev` is green (see
   [AGENTS.md](../../AGENTS.md)). Branch your work from `dev`.
2. **Read the style rules first.** [STYLE_GUIDE.md](../../STYLE_GUIDE.md) is
   authoritative — `ProcessingResult<T>` returns, `LogStatus` semantics,
   validator placement, import sections, naming. Summary in
   [CONTRIBUTING.md](../../CONTRIBUTING.md).
3. **Keep changes small and split by concern** — implementation, tests, and
   docs in logically separate commits; commit messages are short capitalized
   English sentences ending with a period.
4. **Add or update tests** for behavior changes; keep them deterministic and
   free of real secrets.
5. **Verify before submitting:**

   ```bash
   git diff --check
   mvn -B -ntp -f infra-plane/pom.xml clean verify
   bash tools/docs/check-docs.sh   # if you touched docs/
   ```

6. **Report issues** per [CONTRIBUTING.md](../../CONTRIBUTING.md); security
   reports go through [SECURITY.md](../../SECURITY.md), not public issues.

## Related

- [versioning.md](versioning.md) — how this documentation tree is versioned
- [maintenance.md](maintenance.md) — docs freshness process and audit cadence
- [README.md](../README.md) — documentation index and reading order
- [reference/configuration/README.md](../reference/configuration/README.md) — all 17 infra-plane-owned env knobs with real defaults
- [guides/getting-started.md](../guides/getting-started.md) — operator quickstart
- [RELEASING.md](../../RELEASING.md) — maintainer-only release process (not part of contributing)

---

**Last verified:** 2.0.0-beta-01 — 2026-12-19
