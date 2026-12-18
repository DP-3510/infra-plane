# Reference — Conventions

Coding and documentation conventions for infra-plane: terminal command naming,
`ProcessingResult`/status semantics, and the style pointer for contributors.

## Pages

| Page | Content | Status |
|------|---------|--------|
| `README.md` (this page) | Directory index | landed (docs-06) |
| [command-naming.md](command-naming.md) | `$ kebab-case` command conventions, infra-plane `ls-`/`rl-`/`pg-` prefix families, and the full command registry | landed (docs-11) |
| [result-statuses.md](result-statuses.md) | `ProcessingResult` + `LogStatus` semantics as used in this repo | landed (docs-11) |
| [coding-style-pointer.md](coding-style-pointer.md) | Pointer to the DP-3510 style guide and repo conventions | landed (docs-11) |

The canonical style rules live in the repository's
[STYLE_GUIDE.md](../../../STYLE_GUIDE.md) and
[CONTRIBUTING.md](../../../CONTRIBUTING.md). Core's own command-naming and
status rules are owned by the core convention pages under
`core/docs/reference/conventions/` in the core repository.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-18
