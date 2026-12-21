# core-resync-4 — resync to core db1d491

Branch: `dev` (public repo, dev-first; merge to `main` only after green dev CI + explicit user request).

## Delta

core `9ed22a4` → `db1d491` (origin/dev tip): docs/examples only, ZERO code changes.
- `ea8820f` added `docker/java-21/core-env/*.filled.env.example` siblings —
  fully-populated reference examples with concrete values and `*_IS_CUSTOM=true`,
  plus doc updates (`docs/guides/integration/docker-java-21.md`,
  `expl/docker/java-21-template-expectations.md`).
- `fb9c09e`, `db1d491` merges.

infra-plane `mvn clean verify` unaffected (no src/pom delta; core SNAPSHOT code identical).

## Steps

| Step | Scope | Status | Review |
|------|-------|--------|--------|
| rs4-01 | `.filled.env.example` variants for `docker/java-21/infra-plane-env/*.env.example` (9 files), concrete values, IS_CUSTOM=true, fake secrets only | DONE | APPROVED (+hash fix) |
| rs4-02 | docs: docker.md template section, template-expectations, docker/README table, core-hash citations → db1d491 | DONE | APPROVED r2 (file-logging.env hash fix routed to rs4-01) |
| verify | gates: check-docs.sh OK, compose config OK (no code delta — mvn verify N/A) | DONE | — |

## Addendum — docker/env-presets (user-requested)

New `docker/env-presets/` tree: README + 8 need-based presets × 9 compose env files
(minimal, mongo-auth, vault, full, secured, debugging, performance, execution;
observability skipped as redundant). All values verified against core/infra-plane
builders by implementer + independent reviewer. Reviewer APPROVED after cp-command
fix; 72 env files confirmed on disk. Awaiting commit.
