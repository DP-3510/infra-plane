# infra-plane

`io.github.dp-3510:infra-plane:1.5.1-beta-01-SNAPSHOT` is Central data plane: Spring Boot service with MongoDB storage and HTTP API for market data, reports, and owned entities..

Java packages live under `io.github.dp3510.infra_plane.*`. The current artifact line is `1.5.1-beta-01-SNAPSHOT` (internal snapshot; not a published release).

## Build and test

```bash
mvn -B -ntp -f infra-plane/pom.xml clean verify
```

Install the snapshot locally for downstream consumers:

```bash
mvn -B -ntp -f infra-plane/pom.xml clean install
```

## Layout

- `infra-plane/` — Maven module with sources, tests, and build configuration.
- `docs/` — versioned documentation.
- `expl/` — runnable examples and environment templates.
- `docker/` — repository-local docker notes (shared images live in `docker-images`).
- `.github/` — issue templates, pull request template, and CI.

## Documentation

- [Documentation index](docs/README.md)
- [Examples](expl/README.md)
- [Security policy](SECURITY.md)
- [Contributing](CONTRIBUTING.md)
- [Changelog](CHANGELOG.md)
