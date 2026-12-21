# verification — runbook

Verification strategy for `core-latest-sync`. Commands discovered from
`.github/workflows/ci.yml`, `infra-plane/pom.xml`, and resync-5 precedent —
not assumed.

## Baseline gate (step `baseline-verify`)

```bash
# 1. Core at the sync target (read-only evidence root — fetch refs only,
#    do NOT check out; the worktree stays where it is)
cd /home/main/Projects/Repositories/own/sdks/core
git fetch origin
git rev-parse origin/main        # expect 1f940de... (merge of dev c8ff009)
git rev-parse HEAD               # record worktree commit (currently c8ff009)
# trees must be identical so the worktree build == origin/main content:
git diff --stat c8ff009 origin/main   # expect EMPTY output; if non-empty, STOP
mvn -B -ntp -f ./core/pom.xml clean install -DskipTests

# 2. Infra-plane baseline
cd /home/main/Projects/Repositories/own/apps/infra-plane
git status -sb                   # expect clean tree on dev
mvn -B -ntp -f ./infra-plane/pom.xml clean verify
# record: BUILD result + test count (resync-5 saw 128; later initiatives
# added tests — brief cites ~217; record the real number in STATUS.md)

# 3. OkHttp transitively bundled? (also check resolved versions — the
#    spring-boot-starter-parent 4.2.0 BOM may manage kotlin-stdlib/okio)
unzip -l infra-plane/target/*.jar | grep -iE "okhttp|okio|kotlin" | head
mvn -B -ntp -f ./infra-plane/pom.xml dependency:tree | grep -iE "okhttp|okio|kotlin-stdlib"

# 4. Env surface unchanged — count per-variable pages (152), not lines:
find /home/main/Projects/Repositories/own/sdks/core/docs/reference/configuration/variables \
  -mindepth 2 -name '*.md' ! -name 'README.md' | wc -l   # expect 152
grep -n "152 variables" /home/main/Projects/Repositories/own/sdks/core/docs/reference/configuration/README.md  # line-10 declaration
```

GO/NO-GO: baseline red, missing okhttp, or env count != 152 → STOP,
escalate to orchestrator/user before any edit step.

## Preset greps (step `preset-env-sync` acceptance)

```bash
cd /home/main/Projects/Repositories/own/apps/infra-plane
# survivable vars present everywhere MAIN_MODULE_* is carried
grep -rln "MAIN_MODULE_NEVER_TERMINATE_MODE" docker/ expl/ | wc -l
grep -rln "CORE_DEFAULT_PRESET_FALLBACK" docker/ expl/ | wc -l
# no stale core-sha citations of "current core"
grep -rn "db1d491\|5eb98ff" docker/ expl/
# trust-all stays double-opted-in ONLY in dev-trust-all
grep -rn "TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE=true" docker/ expl/
# compose validity
docker compose -f docker/development/docker-compose.yml config -q
docker compose -f docker/production-balanced/docker-compose.yml config -q
docker compose -f docker/production-memory-bound/docker-compose.yml config -q
ls docker/java-21/docker-compose.yml   # exists — check is unconditional
docker compose -f docker/java-21/docker-compose.yml config -q
# NOTE: java-21 compose env_file entries are `required: false`, so config -q
# validates compose syntax/interpolation only, not env-file contents —
# that is the intended depth; env files are covered by the greps above.
git diff --check
```

## Docs greps (step `docs-sync` acceptance)

```bash
cd /home/main/Projects/Repositories/own/apps/infra-plane
grep -rn "152" docs/reference/configuration/README.md docs/guides/configuration.md
bash tools/docs/check-docs.sh   # exit 0 required
grep -rn "jvm-liveness-sentinel\|liveness sentinel" docs/   # new content present
grep -rni "hostname\|SAN" docs/ | grep -i "trust\|tls"      # trust-all nuance present
grep -rn "5eb98ff\|db1d491" docs/ CHANGELOG.md              # only historical hits
```

## Final gate (step `final-verify`)

```bash
cd /home/main/Projects/Repositories/own/apps/infra-plane
mvn -B -ntp -f ./infra-plane/pom.xml clean verify   # BUILD SUCCESS, 0 failures
bash tools/docs/check-docs.sh                        # exit 0
# + the preset greps/compose commands above re-run on the final tree
```

## Optional manual smoke (needs live MongoDB — record or defer)

- Boot the `dev-trust-all` env-preset compose stack; confirm the app reaches
  ready state and (if Vault is reachable) the remote-secret fetch path
  exercises `getPreferredHttpClient()` → trust-all fallback without TLS
  hostname errors. Previously the JDK client still enforced hostname
  verification, so a hostname-mismatched dev Vault cert would have failed —
  the new OkHttp client should now succeed. This is the only place the
  behavioral delta is user-visible.
- With `MAIN_MODULE_NEVER_TERMINATE_MODE=true`, confirm a
  `jvm-liveness-sentinel` thread in `jstack`/thread dump and that
  `shutdown(1)` calls are suppressed (WARNING log) while the terminal stays
  responsive.
