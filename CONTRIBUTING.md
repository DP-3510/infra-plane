# Contributing

Thank you for contributing to infra-plane. This repository is a Java 21 Spring Boot
service with a nested Maven project in `infra-plane/`.

The authoritative repository-local coding rules are in [STYLE_GUIDE.md](STYLE_GUIDE.md).
Read that guide before changing production code; pull requests should not depend on
tooling unavailable to other contributors or machine-specific configuration to be
understandable or reproducible.

## Requirements

- Java 21
- Maven 3.8 or newer
- A MongoDB instance for running the service locally

## Build and test

Run the canonical verification command from the repository root:

```bash
mvn -B -ntp -f infra-plane/pom.xml clean verify
```

The build enforces `-Xlint:all -Werror`, runs JUnit tests, and produces a JaCoCo
coverage report at `infra-plane/target/site/jacoco/index.html`.

For a local snapshot installation, use:

```bash
mvn -B -ntp -f infra-plane/pom.xml clean install
```

## Coding style

The full rules and examples are in [STYLE_GUIDE.md](STYLE_GUIDE.md). The most important
expectations are:

1. Operational production methods return `ProcessingResult<T>` and callers check
   `getSuccess()` before using `getData()`.
2. Operational failures are reported through `ProcessingResult` instead of being
   thrown across module boundaries. Use the established `LogStatus` values and clear
   English messages ending with a period.
3. Public operational methods validate input through validator methods that log the
   concrete failure; the caller then returns a higher-level failure such as
   `"Wrong input args."`.
4. Formatting uses four spaces, LF line endings, same-line opening braces,
   `catch`/`else` on a new line, one parameter per line in multi-line signatures, and
   no wildcard imports in new code.
5. Import sections remain ordered as `// java`, `// mvn` or `// spring`, `// core`,
   `// sdk`, and `// own`, even when empty. Core and SDK packages belong under `// core`
   and `// sdk`; infra-plane's own packages belong under `// own`.
6. Class sections follow the fixed hierarchy `// VARIABLES` -> `// CONSTRUCTORS` ->
   `// GETTERS & SETTERS` -> `// VALIDATORS` -> functional sections. Validators are
   placed immediately after getters/setters and before all other functions.
7. Use `// WRITE` only for genuine CRUD write-operation sections in a
   read/write/delete structure. Use `// IMPL` for general implementation or operational
   sections, including non-CRUD I/O such as HTTP, terminal, queue, or orchestration
   behavior.
8. Follow the established naming conventions and preserve existing public identifiers
   exactly, including historical misspellings, unless a deliberate API-breaking change
   has been approved and documented.
9. Do not introduce restricted production idioms listed in the style guide, including
   Javadoc comments, Lombok, records, `var`, streams, lambdas, unnecessary `Optional`,
   broad enhanced-for conversion, or checked `throws` across operational boundaries.
10. Tests may use normal JUnit idioms, assertions, lifecycle annotations, and `throws`
    declarations, but they keep the ordered import-section headers.

## Branching and commits

This repository follows the DP-3510 dev-first workflow: changes are made on the `dev`
branch first, never directly on `main`. Pull requests target `dev`; promotion to
`main` happens only after the CI run on `dev` is green.

Commit messages are short capitalized English sentences ending with a period (for
example, `Added Request body validator.`). Do not use type prefixes such as `feat:`,
`fix:`, or `docs:`.

## Tests and documentation

- Add or update tests for behavior changes.
- Keep tests deterministic and independent of external infrastructure; do not require
  a live MongoDB instance in unit tests.
- Use dummy or placeholder values for credential-shaped inputs; never use real
  secrets.
- Update documentation when behavior, configuration, commands, REST endpoints, public
  APIs, or compatibility expectations change.
- Keep usage examples neutral and repository-local. Do not use machine-specific paths
  or environment-specific service names as examples.

## Secrets and local files

Never commit or print secrets, tokens, passwords, private keys, secret-bearing
objects, real runtime environment files, or environment-specific local files. Use
placeholders in documentation and tests. Generated build output under
`infra-plane/target/` is local build output, not contribution content.

## Release process

Release publication is a maintainer-only manual process and is outside normal
contributor pull requests. See [RELEASING.md](RELEASING.md). Do not add real
credentials, signing keys, upload tokens, or unapproved release automation to the
repository.

## Change scope and commits

Keep changes small and logically separated. Implementation, integration or
refactoring, tests, and documentation should not be mixed unnecessarily. Do not sweep
unrelated cleanup, generated files, local operational notes, or machine-specific files
into a contribution.

## Before submitting

1. Run `mvn -B -ntp -f infra-plane/pom.xml clean verify` from the repository root.
2. Run `git diff --check` and correct whitespace errors.
3. Confirm the style-guide requirements above.
4. Confirm documentation still matches behavior.
5. Confirm no secrets, real environment files, machine-specific paths, or
   environment-specific local files are included.

## Reporting issues

Include the infra-plane version, Java version, operating system, MongoDB version when
relevant, relevant configuration keys (never secret values), expected behavior, actual
behavior, and a minimal reproduction. For security-sensitive reports, use the process
in [SECURITY.md](SECURITY.md) instead of opening a public issue with sensitive details.
