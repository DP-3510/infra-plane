# Review — docs-registry (round 1)

- Step: `docs-registry` (stage: docs)
- Review round: 1
- Date: 2026-12-19
- Verdict: **APPROVED**

## Evidence inspected

Diffs of the seven in-scope files (`git diff`), verified line-by-line against
landed code:

- `infra-plane/.../setters/L1CommandSetter.java` — five setter groups
  (`setMainCommands`, `setEntitiesListCommands`, `setEntitiesReloadCommands`,
  `setEntitiesPurgeCommands`, `setSpringCommands` at :195-214); registrations =
  1 `replaceCommand("$ help")` + 15 entity `placeCommand` + 2 spring
  `placeCommand` = **18 registrations / 17 placeCommand** — matches docs.
- `infra-plane/.../commands/main/L1HelpCommand.java:44-45` — verbatim
  descriptions `"gracefully stops the embedded spring application context."`
  and `"relaunches the embedded spring application context."` under group
  `"Spring lifecycle"` (:51); docs cite `:22-51` — accurate span.
- `infra-plane/.../modules/SpringRuntimeModule.java` — `lifecycleLock` +
  `volatile` context (:28-30); `start()` WARNING on already-running, reseed →
  `launch` → `clearSecrets` (:60-88); `launchInitial` no-reseed (:90-113);
  `stop()` unconditional `removeStaleRepositoryModules()` + WARNING on
  already-stopped (:115-160); `DEFAULT_PROPERTIES` pin confirmed in
  `SpringBootApplicationRunner.java:19-22` (`graceful` / `30s`).
- `infra-plane/.../Main.java:42` — `ModuleManager.initTerminal(false)`;
  `launchInitial` result checked at :89-94.

Docs artifacts reviewed: `docs/operations/terminal.md`,
`docs/reference/conventions/command-naming.md`,
`docs/service/saved-entities.md`, `docs/testing/guarantees-registry.md`,
`docs/2.0.0/components/README.md`, `docs/operations/README.md`,
`CHANGELOG.md`.

Commands run by reviewer:

- `bash tools/docs/check-docs.sh` → **exit 0** (markdownlint 0 issues / 148
  files; check-links OK; check-mermaid OK 16 blocks; check-freshness OK,
  50 files / 28 exemptions). The earlier boot-sequence mermaid failure is
  resolved — docs-narrative has since landed.
- `grep`/`git diff` inspections as listed above. No build run needed — docs-only
  step; code was already verified by prior step reviews.

## Acceptance criteria check

- `bash tools/docs/check-docs.sh` passes — **verified by reviewer, exit 0**.
- `command-naming.md` I2 amended deliberately for `spring-` (recorded as a
  design exception to `<verb>-<entity>`); I3/I6/I7 counts corrected to 15
  entity commands / 17 `placeCommand` / 18 registrations; registry table has a
  `### Spring lifecycle (spring-)` section — **all present and accurate**.
- `guarantees-registry.md` gains two rows with valid Status vocabulary per the
  page's own table (`covered`, `documented-limitation`); the pre-existing
  terminal-registry row updated 16→18 and its "No command tests exist" claim
  correctly narrowed to saved-entity commands; Known-coverage-gaps bullet
  updated to 18-registration phrasing — **accurate**.
- `terminal.md` count (18 registrations, five groups), new Spring lifecycle
  subsection with verbatim help text, quick-reference line, and
  `initTerminal(false)` narrative — **accurate**.
- `saved-entities.md` re-scoped to "15 saved-entity commands" with a pointer to
  the two unrelated spring commands — **accurate**.
- Footers: all five touched evergreen `docs/*.md` pages end
  `**Last verified:** 2.0.0-beta-01 — 2026-12-19`. `docs/2.0.0/components/README.md`
  is version-scoped (exempt from freshness per `check-freshness.py` —
  confirmed by the green run); CHANGELOG carries no footer by convention —
  **OK**.
- CHANGELOG `[2.0.0-beta-01] - Unreleased`: `### Added` entry for
  `$ spring-stop`/`$ spring-start` and `### Changed` entry for
  `initTerminal(false)` non-daemon terminal — both accurate against code
  (graceful drain via pinned defaults, both-layer secret reseed, stale-module
  cleanup, serialized lock, JVM keep-alive rationale).

## Findings

None blocking.

## Non-blocking observations

- `docs/operations/terminal.md`'s Spring lifecycle table drops the trailing
  periods from the verbatim help descriptions — consistent with every other
  table on that page (which also omits periods); `command-naming.md`'s
  registry table keeps them verbatim. Acceptable.
- `docs-narrative` previously flagged stale `Main.clearSecrets` references in
  `docs/service/secrets-management.md`, `docs/2.0.0/arguments/**`,
  `docs/2.0.0/known-issues.md`, `docs/reference/configuration/README.md` —
  outside this step's touch domain; orchestrator may want a follow-up sweep.

## Re-review required?

No — no changes requested.
