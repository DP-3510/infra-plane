# Changelog

All notable changes to this project are documented here. The format is based on
Keep a Changelog, and this is a private product line: versions are internal
snapshots until a release decision is made.

## [Unreleased]

### Added

- Repository documentation and community files aligned with the DP-3510 core
  layout (README, CONTRIBUTING, SECURITY, RELEASING, STYLE_GUIDE, issue and PR
  templates, CI workflow).

### Removed

- **BREAKING REST CHANGE:** all five `GET .../fetch-all` endpoints were removed
  as unbounded reads. The removed routes are:
  `GET /infra-plane/services/fetch-all`,
  `GET /infra-plane/configs/fetch-all`,
  `GET /infra-plane/tokens/fetch-all`,
  `GET /infra-plane/service-reports/fetch-all`, and
  `GET /infra-plane/universal/fetch-all`. These routes now return 404. The full
  vertical surface was deleted with them: controller `fetchAll` methods,
  service `fetchAll` methods, repository-interface declarations, repository
  implementations, and the `*_FETCH_ALL_END_POINT` constants in infra-plane and
  in `infra-plane-integration-sdk`. Clients must migrate to per-id
  (`fetch-by-id` / `fetch-many-by-id`) or scoped (`fetch-owned-*`) reads.
