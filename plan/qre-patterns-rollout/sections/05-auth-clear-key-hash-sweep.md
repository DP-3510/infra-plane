# Section 05 — Unchecked `Parse.toSha256(...).getData()` sweep

## 1. Problem

Every REST controller hashes the `Auth-Clear-Key` header via
`Parse.toSha256(authClearKey).getData()` **without checking `getSuccess()`** — 41 call
sites across all 5 controllers:

- `Universal_Controller.java` — 11 sites (:41,:51,:63,:73,:83,:95,:105,:116,:126,:138,:148)
- `Services_Controller.java`, `Tokens_Controller.java`, `Configs_Controller.java`,
  `ServiceReports_Controller.java` — ~30 sites combined (e.g., `Services_Controller.java:49`)

If `toSha256` ever returns an error result, `.getData()` yields null/garbage that flows into
`SecurityController` ownership checks — silent auth bypass or NPE-shaped failures. Not
claimed by any core-alignment step (grep of `plan/core-alignment/sections/` = 0 hits for
`toSha256`).

## 2. Design — one shared helper, mechanical call-site rewrite

### 2.1 New helper — `tools/AuthHashSupport.java` (name may be adjusted at impl;
alternatives `security/AuthHashSupport`)

```java
public final class AuthHashSupport {
    private AuthHashSupport() { }

    public static ProcessingResult<String> hashAuthClearKey(String authClearKey) {
        try {
            if (authClearKey == null || authClearKey.isEmpty())
                return ProcessingResult.error(LogStatus.ERROR, "Variable [authClearKey] is null or empty.");
            ProcessingResult<String> hashResult = Parse.toSha256(authClearKey);
            if (!hashResult.getSuccess())
                return ProcessingResult.error(hashResult.getLog());
            return ProcessingResult.success(LogStatus.INFO, "Auth clear key hashed successfully.", hashResult.getData());
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while hashing auth clear key.", e);
        }
    }
}
```

Rationale for a `tools/` static helper rather than a controller base class:
`Base_Controller` (`controllers/Base_Controller.java`) is itself a `@RestController`
(`/status` endpoint), NOT a base class — controllers do not extend it. A static utility is
the only non-invasive shared point. (Renaming/refactoring `Base_Controller` is out of scope.)

### 2.2 Call-site pattern (uniform, per endpoint)

```java
ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
if (!authHashResult.getSuccess())
    return ProcessingResult.error(authHashResult.getLog());

return xxxService.xxxMethod(requestMakerId, authHashResult.getData(), ...);
```

- `ProcessingResult.error(LogStatus)`/`getLog()` propagation preserves the existing
  envelope — wire-compatible (the error path previously produced a *wrong* result anyway;
  this only makes failures explicit).
- Each endpoint keeps its own return type; the two added lines precede the service call.
- Preserve existing null/empty semantics: today a null header flows into `toSha256` —
  the helper's explicit null check returns ERROR where before it likely produced
  success-with-null-hash or an exception. This is a **behavioral tightening on an
  already-broken path** — flag in review; acceptable because the old path was undefined.

## 3. Scope boundary

- Only the `Parse.toSha256(authClearKey).getData()` pattern. Other `Parse.toX` usages in
  controllers (e.g., id parsing) are checked separately during implementation — sweep only
  what is verifiably unchecked; do not expand into a general Parse audit.
- `Universal_Controller.java:24` `// TEMPORALLY NO SECURE LAYERS` comment — preserved
  as-is (deliberate-contract question is OQ-4; not this step's job to resolve).

## 4. Acceptance

- `grep -rn "toSha256" infra-plane/src/main/java/io/github/dp3510/infra_plane/controllers/` → 0 hits.
- `grep -rn "hashAuthClearKey" .../controllers/` → ~41 hits.
- `mvn -B -ntp -f infra-plane/pom.xml clean verify` green; REST smoke unchanged for valid
  keys (core-alignment s04-05/s06-03 smoke covers envelope; our change only affects the
  failure path).
