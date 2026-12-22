# Review — st-27 (round 1)

- Step: st-27 — Config-consistency audit artifacts + STATUS finalization
- Stage: docs
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected (all independently re-verified by reviewer)

Artifact: `plan/infra-audit-hardening/research/config-consistency-audit.md`.
Spec: `sections/step-decomposition.md` `### Step st-27` (lines 663–676).
STATUS.md step table (lines 125–166) and implementation log (line 341).

### 1. Census completeness — independently re-derived

- Grepped all quoted env-var literals in `infra-plane/src/main/**/*.java`:
  exactly the 30 censused vars appear — 16 `INFRA_PLANE_*`, `MONGO_DB_USE`,
  `MONGO_DB_HOST`, `MONGO_DB_PORT`, `MONGO_DB_AUTH`, 5 collection/db names
  (`INFRASTRUCTURE_DATA_BASE_NAME`, `SERVICES_/CONFIGS_/SERVICES_REPORTS_/
  TOKENS_COLLECTION_NAME`), 3 `MONGO_DB_AUTH_*` secrets, 2
  `ADDITIONAL_VAULT_*`. `CLIENT_AVAILABLE` and `PERFORMANCE_CACHES` are
  stats-output row labels, not env vars — correctly excluded.
- Census of `environment.parse*`/`environment.get` call sites in main
  sources: 26 parse calls + 4 `environment.get` per-call reads = 30,
  matching the audit's per-call accounting exactly. No `System.getenv`
  in main sources (only `InfraPlaneVersion` reads a properties file).
- Parse-site line numbers spot-verified verbatim:
  `InfraPlanePerformanceModuleBuilder.java:42–65` (12 builder knobs,
  defaults 600000/10000/1000/1000/536870912/300000/4096/1000/10000/1000/64/1024
  all match the matrix), `SecurityController.java:141` (ADMIN_DATABASES)
  and `:84` (MANAGEMENT_WRITERS via `MANAGEMENT_WRITERS_ENV_KEY:52`),
  `Universal_RepositoryImpl.java:1172`/`:1185` (SCAN_INDEX_POLICY/_FIELDS
  via keys at :100–101), `MongoDBModule_EnvLoader.java:37/51/52/55–59/62`,
  `MongoDBSecrets_EnvLoader.java:34/43/52`,
  `AdditionalVaultSecrets_EnvLoader.java:30/31`,
  `AdditionalSecrets_Loader.java` (remote):63–65.

### 2. Matrix accuracy — 5 vars verified end-to-end

- `INFRA_PLANE_UNIVERSAL_BATCH_SIZE`: parse builder:46 ✓; stats row
  `InfraPlanePerformanceStatsCommand.java:44` ✓; docs page
  `docs/2.0.0/arguments/infra-plane/INFRA_PLANE_UNIVERSAL_BATCH_SIZE.md` ✓;
  expl `expl/environment/infra-plane-performance.env.example` ✓;
  presets: present in all 9 `docker/env-presets/*/infra-plane.env`
  (grep-counted) and all 3 `docker/*/app-env/infra-plane.env` (16 vars each) ✓.
- `INFRA_PLANE_ADMIN_DATABASES` / `MANAGEMENT_WRITERS` /
  `SCAN_INDEX_POLICY` / `SCAN_INDEX_FIELDS`: per-call `environment.get`
  sites verified; stats `PER_CALL_ENV_KEYS` at
  `InfraPlanePerformanceStatsCommand.java:23–26` ✓; docs pages exist ✓;
  expl `infra-plane-admin.env.example` carries all 4 ✓.
- `MONGO_DB_USE/HOST/PORT/AUTH` + 5 collection names: parse sites in
  `MongoDBModule_EnvLoader` verified; docs pages under
  `arguments/mongodb/` (4) and `arguments/collections/` (5) all exist ✓;
  expl coverage via `minimal-mongo`/`mongo-auth`/`vault-secrets` env
  examples ✓.
- Stats surface confirmed: 12 knob rows + 4 per-call rows + `TLS_ENABLED`
  (`InfraPlanePerformanceStatsCommand.java:39–64`).
- Reload path confirmed: `L2DataLoadController.loadEnvData()` (:37) →
  `upsertPerformanceModule` (:130); `loadEnvSecrets()` (:78);
  `InfraPlaneBuildModulesCommand.invalidatePerformanceCaches` (:87).
- Conditional secret presets verified by counting uncommented
  assignments: `MONGO_DB_AUTH_*` set in exactly 6/9 presets
  (debugging, execution, full, mongo-auth, performance, secured);
  dev-trust-all/minimal/vault carry comments only — matches the audit's
  "6/9 — conditional" claim. `ADDITIONAL_VAULT_SECRET_*` in 2/9
  (dev-trust-all, vault) ✓.

### 3. G1 finding — verified real

`docker/java-21/infra-plane-env/infra-plane.env.example` and
`infra-plane.filled.env.example` each contain only 6 `INFRA_PLANE_*` vars
(ADMIN_DATABASES, BINARY_MAX_BYTES, IDLE_TTL_MS, MAX_SIZE,
UNIVERSAL_BATCH_SIZE, SCAN_PAGE_SIZE). The 10 missing vars are exactly
those the audit lists (7 st-07 builder knobs + MANAGEMENT_WRITERS,
SCAN_INDEX_POLICY, SCAN_INDEX_FIELDS). All optional with safe defaults —
"functionally valid but preset-incomplete" characterization is accurate.
Disposition recorded as OPEN/flagged, which is correct for a
plan/-only-touch step.

### 4. STATUS.md step table

All rows present: st-01…st-36 plus amendments st-15a, st-15b, st-17b,
st-18b, st-24b — every row carries a `reviews/*` verdict path that exists
on disk (verified against `reviews/` listing; re-review rounds correctly
point at `-r2` files for st-14/st-21/st-32). st-20 = DECLINED (D4/D8),
st-28 = PENDING gated. No step missing a verdict path except st-27
(this review) and st-28 (correctly unreviewed).

### 5. Deferred knobs / residuals

G3 records Mongo pool knobs deferred per P7, `INFRA_PLANE_AUTH_LOCKOUT_*`
correctly absent (st-20 declined), bulk-write ordering code-fixed (st-09).
G4 carries the known non-blocking residuals (st-11 un-wiped char[],
hashHeaderValue retained-unused, tokens `_id` HASH note). Complete.

### 6. Docs gate

Reviewer ran `bash tools/docs/check-docs.sh` end-to-end: **GREEN** —
markdownlint 415 files/0 issues, links OK, mermaid 16 blocks OK,
freshness OK.

## Findings

None blocking.

### Non-blocking observations

1. The audit's verification section cites "414 files/0 issues"; the
   reviewer run reports 415 files (one new markdown file since — almost
   certainly this audit artifact itself). Gate is green; cosmetic only.
2. The implementer report states the orchestrator "dispatched a fix" for
   G1; the artifact and STATUS record G1 as OPEN/flagged with no fix step
   row yet. The artifact's obligation (record the gap accurately) is met;
   orchestrator should confirm the G1 fix step/acceptance decision is
   actually queued before st-28 publication.
3. G2 (SERVER_TOMCAT_*/SERVER_MAX_* relaxed-binding overrides without an
   arguments page) is a reasonable accepted disposition — Boot/core
   surface, documented in-code and test-pinned; consistent with the
   audit's scope boundary.

## Acceptance criteria check

- Audit artifact lists every env var with parse site + doc + expl +
  preset coverage matrix — **met** (verified, not just claimed).
- `check-docs.sh` green — **met** (reviewer-run).
- STATUS step table fully populated — **met**.

## Recommendation

Approve. Next action: orchestrator records G1 disposition (fix step or
explicit user acceptance) before/alongside the gated st-28 publication.
