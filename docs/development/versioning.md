# Documentation versioning

How the `docs/` tree is versioned, who keeps pages fresh, and what happens to
pages that fall behind. This page codifies the rules stated in
[DOCUMENTATION_STANDARDS.md](../DOCUMENTATION_STANDARDS.md) and recorded in
[MIGRATION_MAP.md](../MIGRATION_MAP.md); where they disagree, those two files
win and this page must be corrected.

## Two kinds of trees

| Tree | Meaning | Editable? |
|------|---------|-----------|
| Top-level `docs/{architecture,api,service,guides,operations,testing,reference,development,templates}/` | **Evergreen** — describes the current development line (`2.0.0-beta-01-SNAPSHOT` today) | Yes — this is where documentation evolves |
| `docs/2.0.0/` | **Version-scoped** tree for the 2.0.0 release line (renamed from `docs/1.5.1/`) | Yes while the line is unreleased — reconciled against landed code at each docs-parity step; exempt from `Last verified` enforcement |

Evergreen pages carry a `**Last verified:** <version> — <YYYY-MM-DD>` footer.
Update the marker only when the page's claims were actually re-verified against
source; it is the freshness signal reviewers and the maintenance process rely
on. `docs/2.0.0/` pages are exempt from footer requirements — the freshness
lint treats `docs/\d*/` as frozen — but a footer they do carry must still
parse.

## Adoption history

The evergreen tree was adopted under the core-2.0-release docs-parity
initiative (plan `core-2.0-release`, sections 04): `docs/1.5.1/` was renamed to
`docs/2.0.0/` as the version-scoped snapshot role, and the purpose-based
evergreen directories were populated page-by-page (docs-06 through docs-11,
plus the docs-10b reconciliation). [MIGRATION_MAP.md](../MIGRATION_MAP.md)
records the per-page mapping and is a transitional artifact — it is deleted
when the migration completes and inbound links are repointed.

Unlike a frozen archive, `docs/2.0.0/` still tracks the **unreleased** 2.0.0
line: its pages are reconciled against landed code (interface renames, module
names, commands, endpoints, security model, execution-engine paths) rather
than frozen at a release cut. At the next release cut the evergreen tree
becomes the documentation source for that line and the version-scoped snapshot
is reconciled against it.

## Stale pages and ownership

- A page is **stale** when its `Last verified` marker predates behavior changes
  it describes, or when source it cites no longer exists. Behavior-changing
  steps are responsible for updating the pages they affect in the same change —
  documentation drift is a defect, not a follow-up.
- When a page is superseded by a migration or rewrite, the old page is
  **removed** and inbound links are repointed — no "deprecated" stubs inside
  `docs/`.
- Freshness cadence, review ownership, and the quarterly audit process are
  owned by the docs maintenance process — see
  [maintenance.md](maintenance.md). The `Last verified` footer plus the
  blocking doc CI (`tools/docs/check-docs.sh`) remain the objective gate.

## Related

- [DOCUMENTATION_STANDARDS.md](../DOCUMENTATION_STANDARDS.md) — binding page rules
- [MIGRATION_MAP.md](../MIGRATION_MAP.md) — per-page move map (transitional)
- [README.md](../README.md) — tree index and reading order
- [onboarding.md](onboarding.md) — contributor path that uses these rules
- [maintenance.md](maintenance.md) — freshness markers, stale-page list, audit cadence

---

**Last verified:** 2.0.0-beta-01 — 2026-12-18
