# Review — feat-01 (network-client adoption, rescoped)

- Step: feat-01 — NetworkRequestSenderModule adoption (RESCOPED per sections/03 Revision r1)
- Stage: N2 implementation review, round 1
- Date: 2026-12-18
- Reviewer: independent reviewer subagent
- Verdict: **APPROVED**

## Evidence inspected

1. `git diff` of `infra-plane/src/main/java/io/github/dp3510/infra_plane/loaders/remote/AdditionalSecrets_Loader.java` vs HEAD (old package `additional_modules/loaders/remote`). The feat-01 delta: `setClient()` private method deleted; `processing()` now calls `ModuleManager.getPreferredHttpClient()` at line 86; unused `ClientsConfigurations`/`ClientsModule` imports gone. Other hunks in the same file (VaultModule, LxSecretStoreInt, `asString()`) belong to rb-16 resync steps, not this step.
2. Old version via `git show HEAD:.../additional_modules/loaders/remote/AdditionalSecrets_Loader.java` — old `setClient()` was: `getClientsConfigurations()` null-gate → `getCustomHttpClient()` → `getDefaultHttpClient()` → `getTrustEveryOneHttpClient()`.
3. Core source `/home/main/Projects/Repositories/own/sdks/core/core/src/main/java/io/github/dp3510/core/core/ModuleManager.java:467-477` — `getPreferredHttpClient()` returns CUSTOM → DEFAULT → TRUST_EVERY_ONE, null when none built. Identical preference order to the deleted chain.
4. `VaultServerAdapterModule.fetchSecrets` (`core/tools/adapters/VaultServerAdapterModule.java:25-107`) — signature `(HttpClient, LxSecretStoreInt, String fullPathKey, String tokenKey)` unchanged in usage; loader passes the same `ADDITIONAL_VAULT_SECRET_PATH`/`ADDITIONAL_VAULT_SECRET_TOKEN` keys (diff context confirms the call line untouched). Internally routes through `NetworkRequestSenderModule.trySend` (line 83-85) and wipes secret `char[]` copies in `finally` (`Arrays.fill '\0'`, lines 101-106); `buildVaultRequest` deliberately suppresses secret-echoing exceptions (lines 122-162).
5. New test `infra-plane/src/test/java/io/github/dp3510/infra_plane/loaders/remote/AdditionalSecrets_LoaderTest.java` (373 lines, 7 tests) — read in full.
6. HttpClient inventory: `grep -rn "HttpClient\|HttpRequest" infra-plane/src` → all 38 hits confined to `AdditionalSecrets_Loader.java` + its test; zero hits elsewhere. Matches implementer claim.
7. Independent verification run: `mvn -B -ntp -f infra-plane/pom.xml clean verify` → **BUILD SUCCESS**, `Tests run: 60, Failures: 0, Errors: 0` (incl. `AdditionalSecrets_LoaderTest` 7/7). Reviewer-produced evidence.

## Acceptance criteria check (sections/03 r1 feat-01)

- `getPreferredHttpClient()` used: YES (loader line 86).
- `grep -rn "HttpClient" infra-plane/src` inventory documented, sole site: YES.
- Tests green: YES (60 tests, reviewer re-ran).
- Error paths preserved: null-client → `ProcessingResult.error` "no HTTP client is available" (lines 87-88); coordinates-missing → SECURITY error before client resolution (lines 82-84); vault/mongo-auth skip conditions unchanged.
- Secret handling: `putSecrets` stores `toCharArray()` copies into `LxSecretStoreInt`; fetched secrets are `char[]` wiped inside core `fetchSecrets`; log messages contain only key names, never values; exceptions wrapped in `ProcessingResult.error(..., e)` at method boundary. char[]-wipe discipline preserved.

## Findings

No blocking findings.

### Non-blocking observations

1. **Dropped `ClientsConfigurations` null-gate**: old `setClient()` returned null when `ModuleManager.getClientsConfigurations() == null` even if HttpClient modules were registered. `getPreferredHttpClient()` has no equivalent gate — it will return a manually-registered HttpClient even with no clients configuration. In practice `HttpClientModules` is only populated by the clients build which requires configurations, so the realistic outcome is identical (null → same ERROR path). This is also exactly what the rescoped spec mandates ("`getPreferredHttpClient()` used"), so it is per-plan, not a defect.
2. **Test coverage note**: the 7 tests cover skip conditions (3), missing coordinates, no-preferred-client, CUSTOM-over-DEFAULT/TRUST_EVERY_ONE selection (send counts 1/0/0), DEFAULT fallback, and full success path with coordinate cleanup — all via stub `HttpClient`/`HttpResponse`, zero network I/O. The TRUST_EVERY_ONE-only branch is not exercised as a sole-client success case, but selection-order logic is core's responsibility and the fallback chain is trivially covered by the DEFAULT test. Adequate for this step.
3. Test properly restores all mutated `ModuleManager` state in `@AfterEach` and resets `MongoDBModule` statics — no cross-test pollution observed (suite green).

## Conclusion

All acceptance criteria satisfied with reviewer-verified evidence. **APPROVED.** No further review pass required.
