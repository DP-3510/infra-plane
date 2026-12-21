# critic-recheck — core-latest-sync round-2 targeted re-check

- Lens: targeted re-check of round-1 fixes (ecosystem + completeness verdicts)
- Plan version reviewed: post-revision state, 2026-12-20 (PLAN.md,
  sections/{verification,preset-env-sync,docs-sync,core-delta-impact}.md,
  STATUS.md revision log)
- Verdict: **CHANGES_REQUESTED**

## Round-1 findings — verification results

### critic-ecosystem F1 (wrong core docs path) — FIXED

`sections/verification.md:33-35` now reads
`/home/main/Projects/Repositories/own/sdks/core/docs/reference/configuration/variables`
— verified the directory exists (`ls` shows `variables/` with per-category
subdirs) and the count command returns **152** (ran read-only:
`find .../variables -mindepth 2 -name '*.md' ! -name 'README.md' | wc -l` → 152).
Core `docs/reference/configuration/README.md:10` still declares "152
variables" — the grep check is valid.

### critic-ecosystem F2 (origin/main expectation) — FIXED

`verification.md:14` expects `1f940de...` ("merge of dev c8ff009");
`git rev-parse origin/main` = `1f940dea439d493ce1db88318cf2b3355d51a2e0`,
HEAD/worktree = `c8ff00990ff78133ddaf0809430fff3c1da6be43` — matches. The
empty-diff gate `git diff --stat c8ff009 origin/main` (verification.md:17) is
documented with STOP-on-nonempty semantics.

### critic-ecosystem F3 (filled.env.example whitelist) — FIXED

`sections/preset-env-sync.md:85-94` carries an explicit WHITELIST NOTE:
`main.filled.env.example:35` and `vault.filled.env.example:45-47` are
feature examples that MUST stay uncommented; the "no uncommented trust-all
outside dev-trust-all" rule does not apply to `*.filled.env.example`. Verified
against the actual files: `main.filled.env.example:35` has uncommented
`MAIN_MODULE_NEVER_TERMINATE_MODE=true` ("Shown enabled here as the feature
example"), `vault.filled.env.example:47` has uncommented
`TRUST_EVERY_ONE_HTTP_CLIENT_OVERRIDE=true`. PLAN.md:271-275 acceptance and
hard rules (preset-env-sync.md:120-124) carry the same exemption consistently.

### critic-completeness F1 (sentinel-stale JVM keep-alive carriers) — FIXED

`sections/docs-sync.md:44-72` adds the dedicated "what keeps the JVM alive"
section. Every cited carrier was spot-verified against the actual docs:

- `docs/operations/terminal.md:19,161` — both absolute keep-alive claims present.
- `docs/guides/getting-started.md:118-119` — "non-daemon terminal thread —
  keeps the JVM alive after `$ spring-stop`" present.
- `docs/2.0.0/components/README.md:24` — "keeps the JVM alive after
  `$ spring-stop`" present.
- `docs/testing/guarantees-registry.md:90` — graceful-drain/JVM keep-alive
  row names only `initTerminal(false)`; flagged for sentinel extension.
- `docs/architecture/boot-sequence.md:78-81,156-158` — "every other core
  thread is a daemon" and "the non-daemon terminal thread … keeps the JVM
  alive" claims confirmed at those lines.

The grep sweep `grep -rniE "non-daemon|keeps the JVM|daemon thread" docs/`
is required in both docs-sync.md hard rules (:124-127) and PLAN.md
acceptance (:300). Verify-only entries added: `migration.md:44`,
`secrets-management.md:52`, `arguments/README.md:62` — all three line
citations verified accurate.

### critic-completeness F2 (broken env-count command) — FIXED

`grep -c ""` line-count replaced by the per-variable page count
(`find ... -mindepth 2 -name '*.md' ! -name 'README.md' | wc -l`), executed
read-only → 152. Both verification.md:33-34 and PLAN.md:248 carry it.

### critic-completeness F3-F5 (minor inventory gaps) — FIXED

- Phantom env-presets hash stamp removed: preset-env-sync.md:30-33 now
  correctly states the README has NO "verified at core @hash" stamp and only
  verifies core-doc path citations.
- `docker/README.md:95` action added (preset-env-sync.md:95-97); verified
  line ~95 contains "`dev-trust-all` builds core's insecure trust-all HTTP
  client — development only, never production."
- `app-env/` (24 files, :62-65) and `expl/downstream/` (:110-114)
  verify-only entries added with line-cited evidence.
- java-21 compose hedge removed: verification.md:56-60 makes the check
  unconditional (`ls` existence + `config -q`) with the `required: false`
  env_file caveat documented.

## Additional verification items requested

- Unconditional compose check: PRESENT (verification.md:53-57 covers all 3
  deployment presets + java-21 unconditionally).
- `dependency:tree` BOM check: PRESENT (verification.md:27-30, with
  kotlin-stdlib/okio BOM-shift rationale; core-delta-impact.md:133-138
  carries the residual-risk note).
- Empty-diff gate `c8ff009..origin/main`: documented (verification.md:14-17,
  PLAN.md:244-245).

## Findings (blocking)

### R1 — PLAN.md §12 still instructs `git checkout origin/main` in the read-only core root

- Location: `PLAN.md:327-329` ("## 12. Verification plan" command block).
- Evidence: the revision made the core root explicitly read-only —
  `PLAN.md:233-235` ("The core root is READ-ONLY: `git fetch` updates refs
  only — no checkout; the worktree stays at `c8ff009`"),
  `verification.md:10-15`, `STATUS.md:99`, and STATUS.md:10 lists core as an
  "Authorized read-only root". Yet §12 still shows
  `git fetch origin && git checkout origin/main   # confirm 1f940de`.
  `grep -n checkout` confirms this is the only remaining checkout
  instruction. A fresh implementer following §12 verbatim would checkout
  `origin/main` (detached HEAD) in the core worktree — a write to a
  read-only authorized root and a direct contradiction of the baseline-verify
  step's own acceptance ("built from the `c8ff009` worktree — identical
  tree", PLAN.md:245).
- Required correction: replace the §12 core block with the fetch-only
  sequence from verification.md:11-17 (`git fetch origin`,
  `git rev-parse origin/main`, `git rev-parse HEAD`,
  `git diff --stat c8ff009 origin/main` expecting empty), or annotate that
  §12 defers to `sections/verification.md` as authoritative. One-line fix;
  no other plan content needs to change.

## Non-blocking observations

- `verification.md:29` `unzip -l infra-plane/target/*.jar | grep -iE
  "okhttp|okio|kotlin"` runs after `mvn clean verify` in the baseline —
  fine, jar exists at that point.
- All other round-1 concerns verified resolved; no new defects found in the
  revised sections beyond R1.

## Verdict rationale

All eight round-1 findings (3 ecosystem + 5 completeness) are verifiably
fixed against the actual repositories and docs. One residual inconsistency
introduced/exposed by the revision — the stale `git checkout origin/main`
in PLAN.md §12 — contradicts the plan's own read-only-core invariant and
must be corrected before approval. After that single edit, a final
spot-check (not a full round) suffices.
