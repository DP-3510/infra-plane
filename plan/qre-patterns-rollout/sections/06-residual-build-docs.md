# Section 06 — Residual build/docs fixes absorbed from core-alignment

Two small defects remain on disk even though the corresponding core-alignment steps were
executed during the migration. core-alignment's STATUS still shows them PENDING, but the
migration commits (`dd9109f`, `bd91f23`, `35df687`, … on `dev`) already landed the bulk of
that initiative — these are **leftover gaps**, absorbed here as residual scope rather than
re-planned under core-alignment (see `01-overlap-resolution.md` §2).

## 1. `q01` — swap dead `spring-boot-starter-data-mongodb` for explicit `mongodb-driver-sync`

- **Evidence (corrected after review):** `infra-plane/pom.xml:55-58` declares
  `org.springframework.boot:spring-boot-starter-data-mongodb`. `mvn dependency:list`
  (critic-verified) shows `org.mongodb:mongodb-driver-sync` and `mongodb-driver-core`
  arrive **only** through that starter (plus unused `spring-data-mongodb`) — core's pom
  (`sdks/core/core/pom.xml:72-86`) declares zero Mongo artifacts. All repository code
  imports `com.mongodb.*`/`com.mongodb.client.*` (`MongoDBSetter.java`, all 5
  `*_RepositoryImpl`), so **deleting the starter breaks compilation**. The earlier draft's
  "driver arrives transitively via core" claim was false.
- **core-alignment intent:** its resolved decision is `mongodb-driver-sync`-only
  (`plan/core-alignment/PLAN.md:14`, `sections/02-build-migration.md:120,330`) — i.e., an
  **explicit driver dependency**, which the executed pom migration never added. This step
  completes that decision.
- **Change:** replace the `spring-boot-starter-data-mongodb` `<dependency>` block
  (pom.xml:55-58) with:

  ```xml
  <dependency>
      <groupId>org.mongodb</groupId>
      <artifactId>mongodb-driver-sync</artifactId>
  </dependency>
  ```

  No `<version>` — managed by the `spring-boot-dependencies` BOM via the 4.2.0 parent.
- **Acceptance:**
  - `grep -n "spring-boot-starter-data-mongodb\|spring-data" infra-plane/pom.xml` → 0 hits.
  - `mvn -B -ntp -f infra-plane/pom.xml dependency:tree -Dincludes=org.springframework.data` → no `spring-data-*` artifacts.
  - `mvn -B -ntp -f infra-plane/pom.xml dependency:tree -Dincludes=org.mongodb` → `mongodb-driver-sync` + `mongodb-driver-core` present.
  - `mvn -B -ntp -f infra-plane/pom.xml clean verify` green — compile proves the driver resolves.
- **Commit concern:** build hygiene — own commit, separate from code changes.

## 2. `q02` — `STYLE_GUIDE.md` repo-local correction

- **Evidence:** `STYLE_GUIDE.md` is a stale copy of core's guide:
  - ~:135-139 — "In this repository's own source tree this section is normally empty
    because **core is the project being built**" and "imports of the core library in
    downstream consumer examples … `io.github.dp3510.core.*`" — wrong project.
  - :218 — verify command `mvn -B -ntp -f core/pom.xml clean verify` — wrong module path.
  - Possible additional stale refs (doc links `docs/1.5.0/`, Boot 3.5/own-frameworks wording)
    — implementer must grep the whole file for `core/pom.xml`, `core is the project`,
    `io.github.dp3510.core`, `1.5.0`, `3.5`, `own-frameworks`, `DP-3510-frameworks`.
- **Change:** repo-local corrections only — replace project references with infra-plane
  equivalents (`infra-plane/pom.xml`, `io.github.dp3510.infra_plane`, Boot 4.2.0,
  `io.github.dp-3510` coordinates, `docs/1.5.1/`). Keep every generic style rule verbatim —
  this file is the repo canon per core-alignment `sections/01-repo-skeleton.md:200-204`.
- **Acceptance:**
  - `grep -n "core/pom.xml\|core is the project\|DP-3510-frameworks\|own-frameworks" STYLE_GUIDE.md` → 0 hits.
  - `grep -n "infra-plane/pom.xml" STYLE_GUIDE.md` → ≥1 hit in the verification section.
- **Commit concern:** docs — own commit.
