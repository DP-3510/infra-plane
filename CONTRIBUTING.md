# Contributing

Thank you for contributing to infra-plane. This is a private DP-3510 repository.

The authoritative repository-local coding rules are in [STYLE_GUIDE.md](STYLE_GUIDE.md).
Read that guide before changing production code.

## Requirements

- Java 21
- Maven 3.8 or newer

## Build and test

Run the canonical verification command from the repository root:

```bash
mvn -B -ntp -f infra-plane/pom.xml clean verify
```
## Pull requests

- Keep commits focused on one concern.
- Fill in the pull request template, including the compatibility impact section.
- Do not include secrets, credentials, tokens, or production data in code,
  tests, fixtures, or documentation.
