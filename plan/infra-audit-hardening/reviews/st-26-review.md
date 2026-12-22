# st-26 review — Documentation updates (docs gate)

- Step: st-26 (stage: docs)
- Review round: 1
- Date: 2026-12-22
- Reviewer: independent reviewer subagent
- Verdict: **APPROVED** (round 2 — see addendum below; round-1 verdict was CHANGES_REQUESTED)

## Evidence inspected

- Step spec: `plan/infra-audit-hardening/sections/step-decomposition.md` `### Step st-26`.
- Implementer report: `STATUS.md` st-26 IMPLEMENTED entry (incl. disclosed GATE-POLICY DEVIATION).
- Diff scope: `docs/**`, `expl/**`, `docker/**` env/md files, `CHANGELOG.md`, `.markdownlint-cli2.jsonc`, `Universal_Controller.java` comment — matches declared touches plus the disclosed `.markdownlint-cli2.jsonc` + untracked `plan/infra-audit-hardening/**` `--fix` normalization (outside named touches; disclosed in STATUS, plan trees are orchestration state — acceptable, see findings).
- Commands I ran myself:
  - `bash tools/docs/check-docs.sh` → **GREEN** (markdownlint 413 files / 0 issues; check-links OK; check-mermaid 16 blocks OK; check-freshness OK, 41 exemptions).
  - HEAD-state lint reproduction: copied `plan/` to `/tmp/planhead`, ran `markdownlint-cli2 --config <HEAD .markdownlint-cli2.jsonc>` → **475 issues in 71 files** (e.g. MD040/MD022/MD032/MD004 across core-2.0-release, universal-api-expansion, runtime-resilience, etc.). Confirms implementer's "check-docs.sh was red at HEAD on plan/**" claim (their "~600" is the same order; 473 of the 475 are in pre-existing tracked trees, only 2 in the new untracked tree).
  - markdownlint config-discovery probe: `markdownlint-cli2` applies the nearest `.markdownlint-cli2.jsonc` per file tree even when `--config` is passed — verified in `/tmp/mtest`. This means naive `--config HEAD` runs inside the repo silently pick up the new `plan/**` override; the `/tmp` copy method above is the correct HEAD simulation.
  - Scope probe: a test file with a bare fence under `docs/` still fails MD040 → the override does **not** weaken docs/expl/docker linting.
  - `plan/infra-audit-hardening/**` `--fix` corruption spot-check: `[a-z]\*[a-z]` and `\*[a-z]+ ` greps show only legitimate emphasis/wildcard naming (`Saved*.delete`, `*other*`, `**bold**`); no `*`-join corruption found in this tree.
- Source spot-verification of doc claims:
  - `SecurityController.isServiceInManagementWriters` (`security/SecurityController.java:74-95`): exact `entry.trim().equals(id)`, code comment explicitly "no wildcard", fail-closed on unset/empty/exception — docs `security-model.md` and `security-controller.md` describe this **correctly**.
  - `Universal_RepositoryImpl.scanIndexCreationSkipReason` (`:1160-1200`): `auto`/`allowlist`/`never`, unset→allowlist, unknown→fail-closed, env==null→auto — matches `INFRA_PLANE_SCAN_INDEX_POLICY.md` and `infra-plane-admin.env.example`.
  - `Universal_Controller.java:137` `countByTimeRange` exists; `endpoints.md:260` + `rest-api.example.http` §15 document it accurately.
  - `OwnedListPage` pagination (`limit`/`cursor`) matches `endpoints.md:179,197`.
  - Token transport: raw `Id` header, not hashed — matches `Tokens_Controller.java:106` and `endpoints.md:216`.
  - st-18b `authHashKey` redaction landed (`Universal_Service.java:663+`); `hashHeaderValue` documented retained-but-unused (`AuthHashSupport.java:36`, `auth-hash-support.md:24`).
  - st-20 (lockout/transport-auth) correctly **absent** from docs — no `LOCKOUT`/lockout claims found.
  - `// TEMPORALLY NO SECURE LAYERS` removed from controller; remaining doc references all phrased as removed.
  - Env coverage matrix: sampled `INFRA_PLANE_SCAN_INDEX_FIELDS`, `INFRA_PLANE_SAVED_ENTITIES_SWEEP_INTERVAL_MS`, `INFRA_PLANE_UNIVERSAL_MAX_IDS_PER_REQUEST`, `INFRA_PLANE_COLLECTION_CACHE_TTL_MS` — each has exactly one argument page + expl example + entries in all 9 `env-presets/*/infra-plane.env` + dev/prod `app-env` files (16 `INFRA_PLANE_*` refs each; performance preset 17).
  - `Last verified: 2.0.0-beta-01 — 2026-12-22` footers present on touched evergreen docs; freshness gate green.
  - "18 variables"→28 updates present (`reference/configuration/README.md:9`, `reference/README.md:10`).

## Findings

### Blocking

1. **`INFRA_PLANE_MANAGEMENT_WRITERS` documented with a `*` wildcard that does not exist in landed code — 5 locations.** Landed code (`SecurityController.java:88`) does exact `entry.trim().equals(id)` only; the in-code comment (:74) and the step's own `docs/service/security-model.md` ("no wildcard", "no 'allow all' value") and `docs/api/components/security-controller.md` ("no wildcard") all state this correctly. But the following claim `*` = allow-all, which is false — a `*` entry matches only a service literally named `*`, so the documented "open" configuration actually denies every management write:
   - `docs/2.0.0/arguments/infra-plane/INFRA_PLANE_MANAGEMENT_WRITERS.md:43` — example `export INFRA_PLANE_MANAGEMENT_WRITERS="*"` commented "open writes to every authenticated service (use with care)"; and `:62` Notes — "`*` is the explicit wildcard."
   - `docs/2.0.0/arguments/README.md:112` — "`*` = all".
   - `docs/reference/configuration/README.md:142` — "`*` = all".
   - `expl/environment/infra-plane-admin.env.example:20-21` — `"*" allows every authenticated service` (note: the `"*"` wildcard claim at `:8` is for `INFRA_PLANE_ADMIN_DATABASES`, which **does** have a real `"*"` branch at `SecurityController.java:149` — that one is correct and must stay).
   - `CHANGELOG.md` Security section (~line 232) — "comma-separated service ids, `*` = all".

   This violates the acceptance criterion "docs describe ACTUAL landed code" / "no doc claims planned-but-unlanded behavior", and it is security-relevant: an operator following the docs would believe `*` opens management writes (it silently denies everything) or, worse, believe a `*` entry is a deliberate allow-all. Fix: remove/correct the `*` claims in all 5 locations to state exact service-id match only, fail-closed (mirror `security-model.md` wording). No code change needed — docs must follow code.

### Non-blocking observations

1. `.markdownlint-cli2.jsonc` rationale comment says "markdownlint is disabled **entirely** for plan/**" — only 14 rules are disabled (MD004/012/022/024/025/026/031/032/033/036/037/040/049/050/056); rules like MD009/MD010/MD018 still apply. Comment should say "style rules … disabled" for accuracy. Trivial.
2. Same comment claims "check-links/check-mermaid/check-freshness still cover plan/" — links and mermaid do (they scan all listed md files); check-freshness targets evergreen `docs/` pages and plan was never in its scope anyway. Harmless overstatement.
3. `st-26` `touches` did not list `.markdownlint-cli2.jsonc` or `plan/**`; the implementer edited the untracked `plan/infra-audit-hardening/**` tree via `markdownlint-cli2 --fix` and added the config override. Both are disclosed in STATUS as a gate-policy deviation; the config change was necessary to satisfy the "check-docs.sh green" acceptance criterion and plan trees are working orchestration state. Recorded for planner/orchestrator disposition — not a defect in the artifact itself.

## Ruling on the `.markdownlint-cli2.jsonc` `plan/**` override (explicit)

**Verdict: the override is the right fix; ACCEPTED.** Evidence:

- HEAD redness independently reproduced: 475 markdownlint issues across 71 files under the HEAD config (only 2 in the new tree; 473 in pre-existing tracked trees committed by 834d445). The implementer's "~600" claim is accurate in magnitude.
- Scope is correct: `filter: ["plan/**"]`, `combine: "merge"` — only the listed style rules are relaxed for plan files; base config and all other areas untouched. Verified empirically that `docs/` still fails lint on violations.
- Alternatives are worse: (a) fixing ~475 violations in tracked `STATUS.md`/review/research logs that agents append to continuously would regress on the next append — the gate would be red again immediately; (b) untracking/ignoring `plan/` contradicts the deliberate decision in commit `834d445` ("track plan/ initiative trees per repo-organization standard") and the protocol's durable-plan-tree requirement; (c) leaving the gate red fails the step's own acceptance criterion.
- plan/ is working orchestration state, not published documentation — exempting *style* lint while keeping link/mermaid checks is proportionate. Recommend only tightening the "disabled entirely" wording (finding 2).

## Verification evidence produced by this reviewer

- `bash tools/docs/check-docs.sh` → green (all four stages).
- HEAD-config markdownlint over copied plan tree → 475 issues / 71 files.
- markdownlint config-discovery + scope probes in `/tmp` (documented above).
- Source cross-checks listed under "Evidence inspected".

## Required before approval

Fix finding 1 (the `*` wildcard misdocumentation in all 5 locations). Finding 2 wording is recommended but not blocking.

## Re-review

A focused re-review of the corrected locations is required after the fix (diff-scoped; no need to re-run the full gate — reviewer will re-run `check-docs.sh` cheaply).

---

## Round 2 — fix-r1 re-review (2026-12-22)

**Verdict: APPROVED.**

### Evidence inspected (round 2)

- Blocking finding 1 re-verified across the full surface: broad grep for `MANAGEMENT_WRITERS` within 120 chars of `wildcard|allow.?all|"*"|* =|every (authenticated|service)` over `docs/`, `expl/`, `docker/`, `CHANGELOG.md` → **zero matches**. Every remaining `*` adjacent to `MANAGEMENT_WRITERS` is `**bold**` markdown, not a wildcard claim.
- Corrected wording now matches landed code exactly:
  - `docs/2.0.0/arguments/infra-plane/INFRA_PLANE_MANAGEMENT_WRITERS.md` — example now `ops-admin,ops-bootstrap` with "there is NO wildcard or allow-all value"; Notes state "`*` is not special-cased and matches nothing" (matches `SecurityController.java:74-95`).
  - `docs/2.0.0/arguments/README.md:112` — "exact match, no wildcard".
  - `docs/reference/configuration/README.md:142` — "exact match, no wildcard".
  - `expl/environment/infra-plane-admin.env.example:19-26` — "matching is exact and case-sensitive — there is NO wildcard or allow-all value ("*" matches nothing)".
  - `CHANGELOG.md:231-235` — "exact match — no wildcard".
  - Bonus fixes confirmed: all 9 `docker/env-presets/*/infra-plane.env` comment blocks, `docker/{development,production-balanced,production-memory-bound}/app-env/infra-plane.env` comments, and the three `infra-plane.md` companion tables now read "exact match — no wildcard; unset denies every management write (fail-closed)".
- `INFRA_PLANE_ADMIN_DATABASES` `"*"` wildcard claims **preserved and still accurate** — real `"*".equals(trimmed)` branch exists at `SecurityController.java:149`; env example :8 and `INFRA_PLANE_ADMIN_DATABASES.md:61` untouched.
- `.markdownlint-cli2.jsonc` comment nit resolved accurately: now says "the style rules observed to conflict with plan/** working documents are disabled for that tree only (all other markdownlint rules still apply there)" and correctly scopes check-freshness to docs/ evergreen pages.
- `bash tools/docs/check-docs.sh` re-run by reviewer → **GREEN** (markdownlint 414 files / 0 issues; check-links OK; check-mermaid 16 blocks OK; check-freshness OK).

### Round-1 non-blocking observations

- Finding 2 (comment overstatement): **resolved** in fix-r1.
- Finding 3 (freshness phrasing): **resolved** in fix-r1.
- Finding 4 (touches omission for `.markdownlint-cli2.jsonc`/plan `--fix` edits): remains a disclosed deviation for planner/orchestrator disposition; the artifacts themselves are correct — stands as a process note only, does not block.

### Conclusion

All acceptance criteria satisfied: docs describe actual landed code (wildcard defect eliminated everywhere), env-var coverage matrix holds, `check-docs.sh` green, `Last verified` footers accurate, no unlanded behavior documented (st-20 absent), style rules intact outside `plan/**`. **APPROVED.**
