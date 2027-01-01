# Review — rb-04 (round 1)

- Step: rb-04 — Pom release machinery + version resource (core dep stays 1.5.1)
- Stage: implementation → review
- Date: 2026-12-15
- Reviewer: independent reviewer subagent
- Verdict: **APPROVED**

## Evidence inspected (all produced by reviewer, not reused)

1. `git diff infra-plane/pom.xml` — full diff read. Artifact version `2.0.0-beta-01-SNAPSHOT` (line 17); core dep still `1.5.1-beta-01-SNAPSHOT` (line 74). Metadata block (name/description/url/licenses/developers/scm/issueManagement) mirrors `sdks/core/core/pom.xml`. Build plugins ported with identical versions: enforcer 3.7.0 (`[21,22)` Java, `[3.8,)` Maven), resources 3.5.0, compiler 3.16.0 (`-Xlint:all -Werror`), surefire 3.6.1 (`useModulePath=false`), jacoco 0.8.16 (prepare-agent + report@test), central-publishing 0.12.0; release profile with source 3.4.0 / javadoc 3.12.0 (doclint none) / gpg 3.2.8 — byte-for-byte equivalent to core's blocks. `maven-jar-plugin`/`Automatic-Module-Name` correctly absent (executable Spring Boot jar — plan-sanctioned). No `distributionManagement` — correct, core has none.
2. `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS**, 27 tests, 0 failures/errors (ran by reviewer).
3. `mvn -B -ntp -f infra-plane/pom.xml -Prelease -Dgpg.skip=true clean verify` → **BUILD SUCCESS**; produced `infra-plane-2.0.0-beta-01-SNAPSHOT-sources.jar` and `-javadoc.jar` (ran by reviewer).
4. `cat infra-plane/target/classes/infra-plane-version.properties` → `infra-plane.version=2.0.0-beta-01-SNAPSHOT` — `${project.version}` filtering works, confirming the `useDefaultDelimiters` deviation is both necessary and effective.
5. `test -f infra-plane/target/site/jacoco/index.html` → exists (jacoco analyzed 71 classes).
6. `git diff --check` → clean.
7. `git diff` on all 8 touched Java files — read in full (see lint-fix analysis below).
8. `InfraPlaneVersion.java` read and compared against `sdks/core/core/.../CoreVersion.java` — identical logic: static `VERSION` loaded once from classpath properties, `"unknown"` silent fallback on missing stream / missing-or-blank key / any exception. Resource name `infra-plane-version.properties`, key `infra-plane.version` — correct adaptation. Package `tools/` matches plan touch path and infra-plane's package convention.
9. `git status --porcelain` scoped to `infra-plane/src` — only the 8 declared Java files modified + 2 declared new paths (`tools/InfraPlaneVersion.java`, `src/main/resources/`). No test files touched; other dirty files belong to parallel rb-02/rb-03 (confirmed by their review verdicts).

## Lint-fix correctness analysis (the 16 fixes, 8 files)

- `AdditionalSecrets_Loader.java`: `asText()`→`asString()` is the Jackson 3 rename; restructure computes `secretValue` null-safely before the `isNull()`/empty check. `NullNode.asString()` yields null/empty-equivalent → same error path either way. No behavior change.
- `Base_Controller.java`: removed dead `baseService` field + no-arg constructor; `Base_Service.status()` verified `static` (services/Base_Service.java:9) and `Base_Service` has no constructor side effects. Pure dead-code removal.
- `ServiceReports_Service.java` / `ServiceReports_Controller.java`: raw `ProcessingResult` → `ProcessingResult<String>`; verified against `ServiceReports_RepositoryInt` (`place`/`replaceById` return `ProcessingResult<String>`). `replaceContentOfOwnedById`/`replaceOwnedContentById` aligned to `String` payload — matches repository `removeById`-style `String` results. Compiles under `-Werror`; generics now honest.
- `Configs_RepositoryImpl.java` / `ServiceReports_RepositoryImpl.java`: `Document.get("content", Map.class)` → `Document.class`. `org.bson.Document implements Map<String,Object>` and the Mongo driver materializes nested documents as `Document`, so the cast target is equivalent; also removes the unchecked-warning + now-unused `java.util.Map` import. Safe.
- `Services_RepositoryImpl.java`: `new ArrayList()` → `new ArrayList<String>()` (raw-type fix, identical runtime); appended into `Document` either way.
- `Tokens_RepositoryImpl.java`: `this.COLLECTION` → `COLLECTION` on a `static` field — identical semantics, removes static-via-instance warning.
- `@SuppressWarnings("this-escape")` on 4 repository constructors: legitimate — `ModuleManager.addModule(..., this)` in a constructor is the pre-existing intentional Spring-wiring pattern; suppression is the minimal correct fix, not a behavior change.

No behavior change sneaked in; all 16 fixes are minimal and lint-driven.

## Findings

None blocking. Non-blocking observations:

- `useDefaultDelimiters=true` addition to the resources-plugin block deviates from core's pom text, but it is required (spring-boot-starter-parent 4.2.0 sets `useDefaultDelimiters=false` + `@` delimiter, which would break `${project.version}` filtering) and is correctly logged in the deviation log. Verified empirically via the filtered output above.
- `InfraPlaneVersion` lives in `tools/` rather than mirroring core's `core.core` package — this matches the plan's declared touch path and infra-plane conventions; acceptable.

## Re-review required?

No. Step accepted.
