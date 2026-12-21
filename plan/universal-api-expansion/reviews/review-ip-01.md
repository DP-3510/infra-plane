# Review — ip-01 (UNIVERSAL_SCAN_PAGE_SIZE perf knob)

- Step: ip-01 — Add UNIVERSAL_SCAN_PAGE_SIZE perf knob
- Stage: implementation
- Review round: 1
- Date: 2026-12-21
- Verdict: **APPROVED**

## Evidence inspected

Files (repo `/home/main/Projects/Repositories/own/apps/infra-plane`, branch
`main-dev`, uncommitted):

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/InfraPlanePerformanceModule.java`
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/builders/env/modules/InfraPlanePerformanceModuleBuilder.java`
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/commands/status/InfraPlanePerformanceStatsCommand.java`
- `git diff` of all three files (stat: +50/−11 across the step's files; `AGENTS.md`
  dirty state is pre-existing and out of scope).

Commands run by reviewer (not reused from implementer):

- `mvn -B -ntp -f infra-plane/pom.xml clean compile -DskipTests` → **BUILD SUCCESS**
  (95 source files, Java 21; clean forced recompile, not "up to date").
- Acceptance command `mvn -B -ntp -f infra-plane/pom.xml -DskipTests compile` →
  BUILD SUCCESS.

Plan inputs: PLAN.md §10 step ip-01, sections/api-and-security.md §10, STATUS.md.

## Acceptance criteria check

1. **Full ctor matrix preserved and extended — PASS.** Verified in
   `InfraPlanePerformanceModule.java`:
   - `()` (lines 52–65): defaults incl. `UNIVERSAL_SCAN_PAGE_SIZE = 1000`,
     `ARE_SET = false` — unchanged semantics.
   - `(long, int, int)` (lines 67–73): delegates to the 5-arg form with scan
     default `1000`, policy `null` — signature preserved.
   - `(long, int, int, int universalScanPageSize)` NEW (lines 75–82): delegates
     to 5-arg, policy `null`.
   - `(long, int, int, LxSecurityPolicyInt)` EXISTING policy overload (lines
     88–95): preserved, delegates with scan default `1000` — the overload used
     by `InfraPlanePerformanceModuleSecurityTest`.
   - `(long, int, int, int, LxSecurityPolicyInt)` NEW single full ctor (lines
     99–116): all fields assigned, `ARE_SET = true`, null policy →
     `OpenSecurityPolicyModule` — matches §10 exactly.
   - `ARE_SET` semantics preserved: only the no-arg ctor yields `false`.
2. **`getUniversalScanPageSize()` — PASS** (line 129); field is
   `public final int` (line 43), consistent with sibling knobs.
3. **Builder — PASS** (`InfraPlanePerformanceModuleBuilder.java`):
   `environment.parseInt("INFRA_PLANE_UNIVERSAL_SCAN_PAGE_SIZE", 1000)` added to
   the all-or-nothing parse chain (line 45); its `getSuccess()` is part of the
   combined `if` (lines 47–51); `<= 0` range check fails the whole build
   returning `null` → `build()` returns `LogStatus.ERROR` (lines 63–66, 82–83).
   Built module uses the new 4-arg ctor with the parsed value (lines 68–72).
4. **Stats command row — PASS** (`InfraPlanePerformanceStatsCommand.java:34`):
   `outputRows.put("UNIVERSAL_SCAN_PAGE_SIZE", module.getUniversalScanPageSize());`
   placed after `UNIVERSAL_BATCH_SIZE` in the `LinkedHashMap` enumeration.
5. **Compile — PASS**: `clean compile` BUILD SUCCESS, 95 files.

Style check vs `dp3510-java-style` SKILL.md: 4-space indent, import header
sections, `// SECTION` comments, `ProcessingResult` discipline, parameters one
per line — all conform; comment updates accurately describe the new knob.

## Findings

None blocking.

## Non-blocking observations

- Builder emits `LogStatus.WARNING` for the out-of-range value, consistent with
  the pre-existing `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` check (same pattern, not a
  new deviation).
- The `ARE_SET`/`resolve()` fallback path (`new InfraPlanePerformanceModule()`)
  yields scan default 1000 — matches §10 note that no repository change is
  needed.

## Another review pass required?

No — step is approved as-is.
