# License migration map — GPLv2 → Apache License 2.0 (infra-plane)

## 1. Mandate and scope

Map exactly what core's relicensing (commit `109e20b`, "Migrated project to Apache
License 2.0") changed, inventory every GPL/license reference in infra-plane's working
tree (dev branch, uncommitted changes present), and produce the recommended change
list. Research roots: `/home/main/Projects/Repositories/own/apps/infra-plane`
(target), `/home/main/Projects/Repositories/own/sdks/core` (read-only template).

## 2. Confirmed facts

### 2a. Core's Apache-2.0 end state (template for infra-plane)

NOTE: `git show 109e20b` could not be executed by the researcher (no shell tool).
The template below is reconstructed from core's current working tree on `dev`, which
post-dates the relicensing commit. Verified later by orchestrator.

| File | Evidence |
|------|----------|
| `core/LICENSE` | Full Apache License 2.0 text (`core/LICENSE:2` "Apache License / Version 2.0, January 2004") |
| `core/NOTICE` | `core/NOTICE:1-6` — `DP-3510 Core` / `Copyright 2026 Dmytro Pylypenko` / `This product includes software developed by Dmytro Pylypenko.` / `Licensed under the Apache License, Version 2.0.` |
| `core/core/pom.xml:17-23` | `<licenses><license><name>Apache License, Version 2.0</name><url>https://www.apache.org/licenses/LICENSE-2.0.txt</url><distribution>repo</distribution></license></licenses>` |
| `core/README.md:99` | License referenced only in footer link list: `[Security policy](SECURITY.md) · [License](LICENSE) (Apache-2.0)` — no dedicated `## License` section, no badges anywhere |
| `core/AGENTS.md:3` | `This repository (DP-3510/core) is PUBLIC under the Apache License, Version 2.0.` |
| `core/docs/development/onboarding.md:28` | `The repository is public under the Apache License, Version 2.0.` |
| `core/docs/development/onboarding.md:130-132` | `This repository is public under the Apache License, Version 2.0 and all changes land on dev first...` |
| `core/CHANGELOG.md:196` | Under `## [2.0.0-beta-01]` → `### Changed`: `- Relicensed from GPLv2 to the Apache License, Version 2.0.` |
| `core/CHANGELOG.md:678` | Older entry (1.4.5 `### Changed`): `Copyright and developer metadata use the full author name Dmytro Pylypenko.` |
| `core/RELEASING.md:143-144` | Generic only: `required POM metadata: ... license ...`; `LICENSE/NOTICE inclusion expectations verified` — no license-name text |
| `core/CONTRIBUTING.md`, `SECURITY.md`, `.github/**`, `japicmp-baseline.sh`, `ci.yml` | Zero license/copyright/GPL mentions |
| Source `.java` files | No per-file license headers anywhere (sampled `CoreVersion.java:1` starts directly with `package`) |

Copyright attribution pattern in core: `Copyright 2026 Dmytro Pylypenko` (NOTICE:2,
README history) — full name, year 2026, no `[yyyy] [name]` placeholders.

### 2b. infra-plane GPL/license reference inventory (working tree)

| File:line | Content | Action needed |
|-----------|---------|---------------|
| `LICENSE` (entire file, GPLv2 text) | Full GPLv2 | Replace wholesale with Apache-2.0 text (copy `core/LICENSE`) |
| `NOTICE:1-4` | `DP-3510 infra-plane` / `Copyright 2026 Dmytro Pylypenko` / `This product includes software developed by Dmytro Pylypenko.` | Append line `Licensed under the Apache License, Version 2.0.` to match core's NOTICE shape |
| `infra-plane/pom.xml:24-30` | `<licenses>` block with `<name>GNU General Public License, version 2</name>` (line 26), `<url>https://www.gnu.org/licenses/old-licenses/gpl-2.0.html</url>` (line 27) | Swap name/url to `Apache License, Version 2.0` / `https://www.apache.org/licenses/LICENSE-2.0.txt`, keep `<distribution>repo</distribution>` |
| `README.md:123-127` | `## License` section: `Copyright 2026 Dmytro Pylypenko.` (125) + `Licensed under the [GNU General Public License, version 2](LICENSE).` (127) | Update line 127 to Apache-2.0 link text; keep copyright line |
| `AGENTS.md:3` | `This repository (DP-3510/infra-plane) is PUBLIC under GPLv2.` | Change to `... is PUBLIC under the Apache License, Version 2.0.` (mirrors `core/AGENTS.md:3`) |
| `docs/2.0.0/arguments/core/README.md:10` | ``(`DP-3510/core`, GPLv2)`` — describes the SIBLING core repo's license | Update to `Apache License, Version 2.0` (already stale: core is Apache now) |
| `CHANGELOG.md` | No license/GPL mention anywhere | ADD under `## [2.0.0-beta-01]` → `### Changed`: `- Relicensed from GPLv2 to the Apache License, Version 2.0.` |
| `RELEASING.md:154-155` | Generic `license` metadata / `LICENSE/NOTICE inclusion` checklist | No change needed (license-agnostic wording) |
| `CONTRIBUTING.md`, `SECURITY.md`, `STYLE_GUIDE.md`, `CODE_OF_CONDUCT.md` | No license mentions | No change |
| `.github/**` (ci.yml, ISSUE_TEMPLATE/*, PULL_REQUEST_TEMPLATE.md, dependabot.yml) | No license mentions | No change |
| `docker/README.md`, `expl/**`, `docs/**` (all other pages), `.gitignore` | No license mentions; `.gitignore:44` ignores `plan/` | No change |
| All `.java` sources under `infra-plane/src` | Zero license headers (sampled `Main.java:1` starts with `package`) | No change — matches core's no-header convention |

### 2c. Core CHANGELOG placement detail

Core's relicense line sits in the `2.0.0-beta-01` release's `### Changed` section
(`core/CHANGELOG.md:196`), first bullet — the same section ordering infra-plane's
`CHANGELOG.md` already uses (`## [2.0.0-beta-01] - Unreleased`, line 6).

## 3. Recommended change list (implementation implications)

1. `LICENSE` — replace entire GPLv2 text with verbatim Apache-2.0 text copied from `core/LICENSE`.
2. `NOTICE` — append `Licensed under the Apache License, Version 2.0.` after line 4 (match core's shape).
3. `infra-plane/pom.xml:26-27` — `<name>Apache License, Version 2.0</name>`, `<url>https://www.apache.org/licenses/LICENSE-2.0.txt</url>`.
4. `README.md:127` — `Licensed under the [Apache License, Version 2.0](LICENSE).`
5. `AGENTS.md:3` — `PUBLIC under the Apache License, Version 2.0.`
6. `docs/2.0.0/arguments/core/README.md:10` — ``(`DP-3510/core`, Apache License 2.0)`` (fixes an already-stale claim).
7. `CHANGELOG.md` — add `- Relicensed from GPLv2 to the Apache License, Version 2.0.` under `## [2.0.0-beta-01]` `### Changed`.
8. Nothing else: no source headers to add (DP-3510 convention is headerless sources), no `.github`, docker, expl, or docs-gate changes needed. Verify the docs gate still passes.

## 4. Contradictions, risks, open questions

- **No third-party GPL conflict found**: no GPL-licensed third-party code vendored in infra-plane; all sources are original DP-3510 code (sole author Dmytro Pylypenko per NOTICE/pom developers block), so relicensing is legally clean.
- **`docs/2.0.0/arguments/core/README.md:10` was already wrong** before this migration (core relicensed first); fix it in the same commit.
- **Artifact/JAR**: RELEASING.md requires LICENSE/NOTICE inside distributed artifacts — after replacement, verify the Spring Boot fat JAR picks up the new LICENSE.
- **README shape divergence**: core README has no `## License` section (footer link only); infra-plane has one. Recommend keeping infra-plane's section with updated text rather than restructuring to match core.

## 5. Sources inspected

- infra-plane: `LICENSE`, `NOTICE`, `README.md`, `AGENTS.md`, `CHANGELOG.md`, `CONTRIBUTING.md`, `SECURITY.md`, `RELEASING.md`, `STYLE_GUIDE.md`, `.gitignore`, `infra-plane/pom.xml`, `docs/2.0.0/arguments/core/README.md`, `docker/README.md`, `expl/`, `.github/`, all `infra-plane/src` (sampled `Main.java`); repo-wide greps for `GPL|GNU|General Public|licen[sc]e|copyright|apache`.
- core: `LICENSE`, `NOTICE`, `core/pom.xml`, `README.md`, `AGENTS.md`, `CHANGELOG.md`, `CONTRIBUTING.md`, `SECURITY.md`, `RELEASING.md`, `docs/development/onboarding.md`, `.github/`, `core/japicmp-baseline.sh`, `ci.yml`, sampled sources.
