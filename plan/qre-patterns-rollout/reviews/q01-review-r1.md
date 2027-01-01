# Review — q01-build-dep-swap (round r1)

- step: q01-build-dep-swap
- stage: implementation
- review round: r1
- date: 2026-12-13
- verdict: **APPROVED**

## Evidence inspected

- Diff: `git diff infra-plane/pom.xml` — single hunk replacing the
  `org.springframework.boot:spring-boot-starter-data-mongodb` dependency block
  with `org.mongodb:mongodb-driver-sync`, **no `<version>`** (BOM-managed via
  `spring-boot-starter-parent` 4.2.0). Exactly the declared change; no extra pom
  edits.
- `grep -n "spring-boot-starter-data-mongodb\|spring-data" infra-plane/pom.xml`
  → 0 hits (grep exit 1), re-run by reviewer.
- `mvn -B -ntp -f infra-plane/pom.xml dependency:tree -Dincludes=org.springframework.data`
  → BUILD SUCCESS, zero artifact rows (re-run by reviewer).
- `mvn -B -ntp -f infra-plane/pom.xml dependency:tree -Dincludes=org.mongodb`
  → `mongodb-driver-sync:5.13.0`, `mongodb-driver-core:5.13.0`, `bson:5.13.0`,
  `bson-record-codec:5.13.0` — all `compile`/`runtime` scope, re-run by reviewer.
- Source audit (reviewer): `grep -rn "org.springframework.data\|springframework.boot.autoconfigure.mongo"`
  in `infra-plane/src/main/java` → 0 hits; `grep -rln "com.mongodb"` → 6 files
  (repository impls + `MongoDBSetter`-adjacent code) — all resolve against
  driver-sync.
- `mvn -B -ntp -q -f infra-plane/pom.xml compile` → exit 0 (re-run by reviewer;
  implementer's full `clean verify` BUILD SUCCESS at 66 sources is consistent —
  jar packaging unchanged, "No tests to run" is q07 scope).
- Scope: `git status` shows only `M infra-plane/pom.xml` for this step;
  `M STYLE_GUIDE.md` belongs to q02, `?? plan/` is plan artifacts.

## Findings

None blocking.

## Non-blocking observations

- `bson-record-codec` arrives at `runtime` scope via driver-core — normal
  transitive behavior, no action.
- `spring-boot-starter-web` (unchanged) still provides the `org.springframework.web.bind.annotation`
  imports used by controllers — no Spring Data/WebMongo dependency remains.

## Follow-up

No further review pass required for this step.
