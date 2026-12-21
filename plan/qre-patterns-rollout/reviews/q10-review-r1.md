# Review — q10-perf-docs (round 1)

- Step: q10-perf-docs (stage: docs)
- Date: 2026-12-13
- Verdict: **APPROVED**

## Evidence inspected

- `plan/qre-patterns-rollout/PLAN.md` step q10 (lines 373–386) — acceptance criteria; §11 verification plan.
- `plan/qre-patterns-rollout/sections/03-performance-config-module.md` §3 knob table (defaults 600000/10000/1000, `-1` escape, `<=0` rejection, all-or-nothing build) and §5 non-fatal wiring.
- `plan/qre-patterns-rollout/sections/04-saved-entities-bounds.md` §2.1/§2.2 — TTL + size-bound semantics.
- `plan/qre-patterns-rollout/STATUS.md` — implementer report (lines ~164–180).
- Created artifacts (full reads): `docs/1.5.1/arguments/README.md`, `docs/1.5.1/arguments/infra-plane/INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS.md`, `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE.md`, `INFRA_PLANE_UNIVERSAL_BATCH_SIZE.md`; pre-existing `docs/README.md`.
- Implementation sources verified against docs: `additional_modules/configs/builders/env/InfraPlanePerformanceConfigurationsBuilder.java` (parseLong/parseInt defaults, `universalBatchSize <= 0` → WARNING + `null` → all defaults), `InfraPlanePerformanceConfigurations.java` (defaults 600000L/10000/1000, `resolve()` WARNING+defaults fallback), `tools/saved_entities/SavedServices.java` (cached `volatile` holder, `tryToClear` on contains/get/add/update, `enforceSizeBound` oldest-first by `lastActivity`, `maxSize < 0` disables), `repositories/implementations/Universal_RepositoryImpl.java` (`getUniversalBatchSize()` + `BatchingSupport.chunkRanges` at 5 call sites: lines ~85, 148, 226, 296, 358), `additional_modules/AdditionalDataLoadController_Impl.java:45-55` (non-fatal registration of `infra-plane-performance-config`).
- `expl/environment/infra-plane-performance.env.example` — all three vars present with correct defaults.
- `git status --short` — q10 footprint is `?? docs/1.5.1/` only; other untracked/modified paths belong to parallel steps (q03/q05/q06/q07), not q10.
- Reviewer-run greps: `grep -rln "INFRA_PLANE_UNIVERSAL_BATCH_SIZE" docs/` → 2 hits (README index + var page). `git grep -l ... docs/` → 0 hits because `docs/1.5.1/` is untracked pre-commit — same caveat as q03's env example; implementer noted it in STATUS. On-disk content satisfies the acceptance intent.

## Acceptance criteria check

1. **One page per var under `arguments/infra-plane/` documenting env name, type, default (600000/10000/1000), effect, and example** — PASS. All three pages carry Name/Type/Category/Required when/Default/Purpose/Example/Used by/Stored in/Notes; defaults match `InfraPlanePerformanceConfigurations` no-arg ctor and builder parse defaults exactly.
2. **`docs/1.5.1/arguments/README.md` exists, lists the three vars under an infra-plane group, MUST NOT fabricate sibling groups** — PASS. Index has a single "Infra-plane performance configuration" table; blockquote explicitly defers MongoDB/collections/Vault/terminal-daemon families to core-alignment scope.
3. **`git grep -l "INFRA_PLANE_UNIVERSAL_BATCH_SIZE" docs/` → ≥1 hit** — PASS with caveat: filesystem grep gives 2 hits; `git grep` returns nothing solely because the tree is untracked until the first commit (all step outputs share this pre-commit state; publication step will make them tracked).

## Accuracy spot-checks (beyond literal acceptance)

- All-or-nothing semantics: README + each page's Notes correctly state any parse failure or out-of-range value fails the whole `infra-plane-performance-config` build → all knobs default, non-fatal boot. Matches builder (`tryToBuild` returns `null` on any failed `getSuccess()` or `universalBatchSize <= 0`) and `AdditionalDataLoadController_Impl` fallback to `new InfraPlanePerformanceConfigurations()`.
- `SAVED_ENTITIES_MAX_SIZE`: doc correctly states `>= 0` enables oldest-first `lastActivity` eviction and `-1` is the unlimited escape — matches spec §3 and `SavedServices.enforceSizeBound`.
- `INFRA_PLANE_UNIVERSAL_BATCH_SIZE`: doc correctly states `>= 1` required, `<= 0` rejected failing the whole build — matches builder lines 54–57.
- `SAVED_ENTITIES_IDLE_TTL_MS`: doc correctly states ms TTL, default preserves `60_000 * 10`, eviction on access paths via cached `resolve()` — matches `tryToClear` call sites and the `private static volatile` cached holder.
- "Used by" tables name real classes/methods (`InfraPlanePerformanceConfigurationsBuilder.tryToBuild`, `Saved*` classes, `Universal_RepositoryImpl`); `expl/environment/infra-plane-performance.env.example` reference verified to exist.

## Findings

None blocking.

## Non-blocking observations

- `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE.md` says "`-1` disables the size bound entirely"; the implementation actually disables the bound for **any** `maxSize < 0` (`SavedServices.java:48` `if (maxSize < 0) return;`, same in the other three `Saved*` classes). The doc is not wrong (`-1` does disable it, and `>= 0` enables it, matching the spec's "`-1` escape hatch" wording), but an operator setting `-2` would also get unlimited. Optional precision tweak for a future docs pass; not required by acceptance.
- The batch-size page describes "fetch/insert/update/delete batches" generically; the implementation chunks 5 many-ops (two find-by-ids paths, insertMany, replaceMany-style update, deleteMany). Generic wording is accurate; enumerating the five ops would be a nice-to-have, not required.
- `git grep` acceptance cannot pass literally until files are committed; inherent to the uncommitted-steps workflow, already flagged by the implementer. Publication step resolves it.

## Review pass required after fixes?

No — no fixes requested.
