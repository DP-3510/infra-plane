# Testing Documentation

How infra-plane is tested: suite layout, how to run the tests, test
conventions, and a guarantees registry recording what the test suite actually
proves (authorization denials, bounding, batching, secret hygiene, concurrency
scenarios).

| Page | Content | Status |
|------|---------|--------|
| `README.md` (this page) | Directory index | landed (docs-06) |
| [guarantees-registry.md](guarantees-registry.md) | Status-enum table of what tests guarantee, plus an honest known-coverage-gaps list | landed (docs-10b) |

Tests live under `infra-plane/src/test/` and run via
`mvn -f infra-plane/pom.xml clean verify`; the opt-in `-Pjcstress` profile
runs the JCStress scenarios (feat-05). See
[../development/onboarding.md](../development/onboarding.md) §3–§4 for the
suite layout and profiles.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-18
