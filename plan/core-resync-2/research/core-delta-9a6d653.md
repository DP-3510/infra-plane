# core 6ad3f52 → 9a6d653 delta for infra-plane (researcher 20a8cc15)

## Verdict: NO breaking changes. infra-plane compiles + 110 tests pass vs core@9a6d653 (orchestrator-verified).

## New modules — BASIC, auto-built via CoreBootstrapModule Phase-1; zero registration needed
- SecurityModule (LxConfigurableInt): SECURITY_TOKEN_SECRET_LENGTH_CHARS=32 (>=16), SECURITY_TOKEN_ID_GENERATION_ATTEMPTS=16 (>=1). Consumers: TokenSecretModule.resolveDefaultSecretLengthChars, TokenManagerModule.resolveTokenIdGenerationAttempts.
- ProgressModule: 8 TERMINAL_PROGRESS_* vars — DEFAULT_WIDTH=80, MIN_WIDTH=13, MIN_LINE_WIDTH=71, MAX_LINE_WIDTH=120, NAME_MAX_LENGTH=24, DESCRIPTION_MAX_LENGTH=48, BLINK_PERIOD_MS=500, MAX_VISIBLE_ROWS=8. Defaults == old hardcoded constants → progress bars visually identical.
- Both in BASIC_MODULE_KEYS (ModuleBuilderControllerModule:48-49,55-65,353-354).

## Byte-size parsing (b485f6c)
- Parse.toBytes(name,value[,default]) + LxEnvironmentInt.parseBytes — KB/MB/GB decimal-1000 suffixes, decimal mantissa, HALF_UP. Core rewired HTTP_RESPONSE_*_BODY_BYTES + PERF_*_WARNING_BYTES to it.
- infra-plane has NO byte-sized env var → adoption = API-available only; do NOT migrate INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE (entry count).

## infra-plane touchpoints (verified)
- LxEnvironmentInt consumers all via ModuleManager.getEnvironment() — additions BC-safe.
- Parse usage: only Parse.toSha256 — unaffected.
- Token infra: docs/service/module-security.md:119 already says TokenManagerModule.registerTokenType NOT NEEDED — SECURITY_TOKEN_* tunes core token manager only; infra-plane uses own Tokens_Service.

## Env-var master count: 127 → 137 (Phase-1 83→93 = +2 security +8 progress)

## ADOPT actions
1. Code: NONE required (auto-built). Verify mvn verify green (done).
2. Env examples: add SECURITY_TOKEN_* + TERMINAL_PROGRESS_* to expl/environment + docker/java-21/infra-plane-env; add KB/MB/GB suffix notes to HTTP_RESPONSE_*_BODY_BYTES (vault env files) and PERF_*_WARNING_BYTES (perf env file).
3. Docs: args/core README pointer rows (security→core/docs/2.0.0/arguments/security/, progress→.../progress/); counts 127→137, 83→93; getting-started Phase-1 module list +security+progress; module-security.md:119 clarify SECURITY_TOKEN_* scope.
4. Parse.toBytes/parseBytes: note as available API; no migration.

## Stale-count files
- docs/reference/configuration/README.md (127→137, 83→93)
- docs/guides/configuration.md (same)
- docs/reference/README.md (127→137)
- docs/2.0.0/arguments/core/README.md (add rows)
- docs/guides/getting-started.md:70 Phase-1 module list
- expl/README.md counts if present
