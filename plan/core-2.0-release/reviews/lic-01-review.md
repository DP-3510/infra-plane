# Review — lic-01 (Apache License 2.0 relicensing)

- Step: `lic-01` — Apache-2.0 relicensing (N3 wave)
- Stage: implementation review, round 1
- Date: 2026-12-18
- Reviewer: independent reviewer (subagent)

## Verdict: APPROVED

## Evidence inspected (produced by this reviewer unless noted)

1. `diff -q LICENSE /home/main/Projects/Repositories/own/sdks/core/LICENSE` → exit 0, byte-identical Apache-2.0 text. `git diff LICENSE` confirms wholesale GPLv2→Apache replacement.
2. `NOTICE` (untracked new file, expected — pub-01 owns commits) diffed against `core/NOTICE` → only line 1 differs (`DP-3510 infra-plane` vs `DP-3510 Core`); `Licensed under the Apache License, Version 2.0.` present at line 5. Matches core shape per spec.
3. `infra-plane/pom.xml` `<licenses>` block (current file lines ~20-26): `<name>Apache License, Version 2.0</name>`, `<url>https://www.apache.org/licenses/LICENSE-2.0.txt</url>`, `<distribution>repo</distribution>` — correct per `research/license-migration-map.md` §3 row for pom.xml.
   - Note on check #3 ("git diff shows ONLY the licenses hunk"): `git diff infra-plane/pom.xml` vs HEAD contains additional hunks (version bump, name/description/url, developers/scm/issueManagement, reporting encoding, core dep version, resources filtering, enforcer/resources/compiler/surefire/jacoco/central-publishing plugins, release profile). These map exactly to already-APPROVED steps rb-04 (Maven release machinery) and rb-05 (core 2.0 dep bump) sharing the same working tree — they are not lic-01 edits. HEAD pom had no `<licenses>` block at all, so the net lic-01 delta is the added Apache block; no GPL license text remains in the pom. No evidence of lic-01 scope creep.
4. `README.md:127` → `Licensed under the [Apache License, Version 2.0](LICENSE).` under `## License` (line 123); copyright line `Copyright 2026 Dmytro Pylypenko.` retained at :125. Correct placement per spec.
5. `AGENTS.md:3` → `This repository (DP-3510/infra-plane) is PUBLIC under the Apache License, Version 2.0.` (file is untracked new content; mirrors `core/AGENTS.md:3` wording).
6. `CHANGELOG.md` → under `## [2.0.0-beta-01] - Unreleased` → `### Changed`: `- Relicensed from GPLv2 to the Apache License, Version 2.0.` (CHANGELOG.md:75). Exact wording matches core's relicense line per spec.
7. GPL grep (reviewer-run): `git grep -niE "GPL|GNU General Public|gpl-2\.0" -- . ":(exclude)plan"` → single hit `CHANGELOG.md:75` (the historical relicense entry — required by spec). `tools/docs/package-lock.json` is untracked third-party dep metadata, out of scope as noted in the assignment.
8. `mvn -B -ntp -f infra-plane/pom.xml validate` → BUILD SUCCESS (enforcer rules passed, 0.556s) — reviewer-run.
9. `docs/2.0.0/arguments/core/README.md:10` → ``(`DP-3510/core`, Apache-2.0)`` — Apache fix present (landed earlier via doc-02/doc-03 re-review per Revision r1 reassignment); lic-01 correctly did not touch it.

## Findings

Blocking: none.

Non-blocking observations:

- The corrected acceptance criterion "`mvn clean verify` green" is not yet evidenced for the post-relicense tree; implementer deferred full verify to the dedicated `verify-02` step (full verify + boot smoke), and `STATUS.md` evidence log records this deferral. `mvn validate` is green and rb-16b's earlier `clean verify` (53 tests, BUILD SUCCESS) predates only the license-file changes, which cannot affect compilation. Acceptable; verify-02 remains the gate.
- `NOTICE` and `AGENTS.md` are untracked (`??`) — expected; `plan/` is never committed and pub-01 owns local commits on `dev`.
- Implementer report says pom licenses were "swapped"; HEAD pom never had a licenses block, so the accurate description is "added". Cosmetic reporting inaccuracy only — final state is correct.

## Follow-up

No re-review required for lic-01. `verify-02` should confirm `mvn clean verify` green on the final tree.
