# Re-review r2 — doc-02 + doc-03 (focused, post-fix)

- Steps: `doc-02`, `doc-03` — arguments docs (`docs/2.0.0/arguments/**`)
- Review round: re-review r2 (focused on `arguments/core/README.md` fix)
- Date: 2026-12-18
- Verdict: **APPROVED** (doc-02 and doc-03)

## Scope of this pass

Prior verdict `doc-0203-rereview.md` (CHANGES_REQUESTED) had 3 blocking findings, all in
`docs/2.0.0/arguments/core/README.md`, plus 2 non-blocking nits. This pass re-reads that file in
full and spot-verifies every claimed var name against core @`646502d` source.

## Evidence inspected

- `docs/2.0.0/arguments/core/README.md` (re-read in full, 41 lines)
- `docs/2.0.0/arguments/README.md:64` (unfixed nit — assessed below)
- Core @`646502d` (read-only root `/home/main/Projects/Repositories/own/sdks/core`):
  - `builders/env/modules/ClientsModuleBuilder.java:118-173` — re-verified parse calls
  - `builders/env/modules/RootProtectionModuleBuilder.java:60-61` — re-verified
  - `core/docs/2.0.0/arguments/root-protection/` and `.../clients/` — confirmed present
  - `core/LICENSE`, `core/pom.xml:17-23` — Apache-2.0 confirmed

## Verification of fixes

1. **ROOT_PROTECTION row added** (`core/README.md:23`): names `ROOT_PROTECTION_MODE` and
   `ROOT_PROTECTION_MAX_ACTIVE_TOKENS`, module `RootProtectionModule`, docs path
   `core/docs/2.0.0/arguments/root-protection/` — all three match
   `RootProtectionModuleBuilder.java:60-61` and the on-disk core docs group. Intro sentence
   (line 5) updated to mention "root protection". FIXED.
2. **Clients row rewritten** (`core/README.md:26`): every var name spot-checked against
   `ClientsModuleBuilder.java` — `BUILD_*_HTTP_CLIENT` covers the three `BUILD_{CUSTOM,DEFAULT,
   TRUST_EVERY_ONE}_HTTP_CLIENT` flags (:122,:131,:140); `*_HTTP_CLIENT_*` covers per-client
   `CONNECTION_TIME_OUT_MS`/`TLS_VERSION`/`FALLBACK_ENABLED` (:118-147); `TRUST_EVERY_ONE_
   HTTP_CLIENT_OVERRIDE` named explicitly (:147); `HTTP_REQUESTS_TIME_OUT_MS` (:150),
   `HTTP_RESPONSE_MAX_BODY_BYTES` (:152), `HTTP_RESPONSE_AGGREGATE_MAX_BODY_BYTES` (:154), all
   six `HTTP_REQUESTS_RETRY_*` vars (:157-169), and `HTTP_BODY_READER_POOL_SIZE` (:173). FIXED.
3. **License corrected** (`core/README.md:10`): now "Apache-2.0". FIXED.
4. **Path nit fixed** (`core/README.md:10-11`): now `../../sdks/core` relative to repo root —
   correct for `own/apps/infra-plane` → `own/sdks/core`. FIXED.

Full-family coverage re-check: all 117 `parseX` env vars in core @646502d fall under the table's
families (`MAIN_MODULE_*`, `DEBUGGING_MODULE_*`, `FILE_LOGGING_*`, `PERFORMANCE_MODULE_*`, `PERF_*`,
`EXECUTION_MODULE_*`, `ROOT_PROTECTION_*`, network SSL/keystore vars, `VAULT_*`, clients vars,
core secrets). No remaining gaps.

## Remaining finding (non-blocking)

- `docs/2.0.0/arguments/README.md:64` still reads "the `ADDITIONAL_VAULT_*` pair is required only
  when `VAULT_USE=true` and vault-backed secrets are enabled." The precise gate is
  `VAULT_USE && MONGO_DB_AUTH` (`AdditionalVaultSecrets_EnvLoader.java:44-49`). Assessment:
  **non-blocking** — the sentence is vague but not false ("vault-backed secrets" is enabled by
  `MONGO_DB_AUTH=true`), and the authoritative per-var pages in `secrets/` state the exact
  condition. Recommend an optional one-word tightening (`...and MONGO_DB_AUTH=true`) in a later
  docs pass; does not hold approval.

## Conclusion

All blocking findings from r1 are resolved and verified against core @646502d source. doc-02 and
doc-03 are **APPROVED**. No further review pass required.
