# Documentation Standards

Binding conventions for every page under `docs/`. The per-subsystem page skeleton
lives in [templates/subsystem-page.md](templates/subsystem-page.md); this file
defines the rules around it.

## Hard rules

1. **No invented behavior.** Every claim — defaults, env var names, command
   names, state transitions, error semantics — is verified against source before
   it is written. Unverifiable items are listed as open questions, never guessed.
2. **Real config defaults only.** Any documented default is copied from the
   parsing site: infra-plane's own builders and loaders under
   `infra-plane/src/main/java/io/github/dp3510/infra_plane/builders/env/**`
   and `loaders/env/**`, and core's `modules/*Module.java` /
   `builders/env/*` (and `builders/clients/`, `builders/loaders/` where the var
   is parsed there) for core-owned variables. Cite the source class in the page.
3. **`ProcessingResult` / error behavior is documented where relevant.** Pages
   for modules, controllers, services, or commands that return
   `io.github.dp3510.core.tools.debugging.ProcessingResult` state the success / error /
   `LogStatus` semantics (`INFO`, `MESSAGE`, `WARNING`, `ERROR`, `SECURITY`,
   `EXCEPTION`, `CORE`) and what each outcome means for the caller.
4. **Every subsystem page links to its source package** (e.g.
   `io.github.dp3510.infra_plane.services`,
   `io.github.dp3510.infra_plane.repositories.interfaces`) and, where the
   surface is public, to the API page under `api/`.
5. **Markdown is canonical.** No HTML, no Javadoc-in-markdown duplication of
   source contracts — link to the interface page or the Javadoc instead.
6. **Mermaid for diagrams.** Architecture, lifecycle, request-flow, module,
   network, and operations diagrams are Mermaid blocks embedded in the relevant
   page; every diagram is verified against the real wiring (`L2AppStarterImpl`
   boot order, Spring controller/service/repository wiring,
   `SecurityController` authorization chain, `ModuleManager` registries).

## Page metadata

Every page starts with an H1 title and ends with a footer line:

```markdown
**Last verified:** 2.0.0-beta-01 — 2026-12-18
```

- `Last verified` names the doc line the page was checked against plus the date.
  Update it only when the page's claims were re-verified against source.
- Pages that describe behavior introduced in a specific version keep a
  `Since:` note next to the claim.

## Voice and format

- American English, second person for guides ("you"), third person for
  reference pages.
- Tables for enumerations (env vars, commands, statuses, endpoints); short
  paragraphs for rationale. Code blocks are `java`, `bash`, or `text` as
  appropriate and must be copy-paste runnable where the page claims they are.
- Relative links only inside `docs/`; links out of `docs/` go up with `../`
  (e.g. `../README.md`, `../../RELEASING.md`).
- One canonical owner per fact: index pages link to the owner page instead of
  restating rules.

## Versioning

- Evergreen pages (top-level `architecture/ api/ guides/ operations/
  reference/ testing/ development/`) describe the **current** development line
  and carry the `Last verified` marker.
- `docs/2.0.0/` is the **version-scoped tree** for the 2.0.0 release line:
  pages there document that line's getting-started, migration, arguments,
  known-issues, and platform-support surface. It is exempt from the
  `Last verified` footer rule (the freshness gate treats `docs/\d*/` as
  version-scoped) and is not edited for style during the evergreen migration —
  only for content corrections on the live line.
- Evergreen pages are **authored fresh or migrated deliberately** from
  `docs/2.0.0/` — never silently duplicated; when a topic moves to an evergreen
  home, the `docs/2.0.0/` page either stays as the version-scoped record or is
  reduced to a pointer, per [MIGRATION_MAP.md](MIGRATION_MAP.md).
- When a page is superseded by a migration or rewrite, the old page is removed
  and inbound links are repointed — no "deprecated" stubs inside `docs/`.

## Validation

- The blocking doc-quality gate (`tools/docs/` — markdownlint, internal-link
  validation, Mermaid syntax validation, freshness check) is introduced by
  `tools-01`; until it lands, run a self-check before committing docs: no
  broken relative links, valid table syntax, fenced code blocks closed, footer
  present on every evergreen page.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-18
