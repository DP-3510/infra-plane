# AuthHashSupport — credential hashing

`io.github.dp3510.infra_plane.tools.AuthHashSupport` is a `final` utility class
(private constructor) with two `public static` methods that turn clear-text
credential material arriving in HTTP headers into the SHA-256 hex
`authHashKey`/`id` values the service layer compares against stored hashes.
Both delegate to core's `io.github.dp3510.core.tools.Parse.toSha256`.

**Source:** `tools/AuthHashSupport.java`, core `tools/Parse.java`
(`toSha256(String)` at `Parse.java:285`, core `9a6d653`)
**Audience:** contributors, SDK integrators

## Method inventory

| Method | Signature | Input validation | `ProcessingResult` payload | Failure modes |
|--------|-----------|------------------|----------------------------|---------------|
| `hashAuthClearKey` | `(String authClearKey)` | `null`/empty → `error(ERROR, "Variable [authClearKey] is null or empty.")` | `ProcessingResult<String>` — lowercase hex SHA-256 of the UTF-8 bytes | `error` propagates the `Parse.toSha256` result on hash failure; `EXCEPTION` on any throwable |
| `hashHeaderValue` | `(String value, String variableName)` | `null`/empty `value` → `error(ERROR, "Variable [<variableName>] is null or empty.")` | `ProcessingResult<String>` — same SHA-256 hex | identical |

`hashHeaderValue` exists for non-credential header values that must be hashed
before use — currently only the `Id` header of
`GET /infra-plane/tokens/approve-access-to-end-point`
(`Tokens_Controller.java:112`). `variableName` is used solely for log
messages; it does not affect the hash.

## Where it is called

Every secured controller hashes `Auth-Clear-Key` exactly once per request via
`hashAuthClearKey` before invoking its `@Service` — grep-verified call sites:
`Services_Controller` (5), `Configs_Controller` (7), `ServiceReports_Controller`
(8), `Tokens_Controller` (6), `Universal_Controller` (10). `Base_Controller`
(`GET /infra-plane/status`) does not hash anything — it is unauthenticated.
On hash failure the controller returns
`ProcessingResult.error(authHashResult.getLog())` immediately; the service
layer is never reached.

## Hash semantics

- Algorithm: SHA-256 over the header value's UTF-8 bytes, rendered as
  **lowercase** hex with zero-padding (`Integer.toHexString(0xff & b)` +
  leading `'0'` when needed) — core `Parse.toSha256(String)`.
- The `String` overload is used, **not** the `char[]` overload. The clear key
  therefore exists as an immutable Java `String` for the duration of the
  request on both the controller and (transitively) nowhere else — the hashed
  `authHashKey` is what flows into services and `SecurityController`. The
  `char[]` secret-hygiene rules of the ecosystem apply to vault/secret-store
  material, not to this request-header path; the deep treatment is owned by
  the [secrets management](../../service/secrets-management.md) and
  [security model](../../service/security-model.md) pages.
- The stored counterpart is `Service_Model.authHashKey`, populated when the
  service document is written (see
  [data models](../../service/data-models.md)). `isServiceAuthorized`
  compares the two with `String.equals` — see
  [security-controller.md](security-controller.md).

## Error contract for callers

```java
ProcessingResult<String> authHashResult = AuthHashSupport.hashAuthClearKey(authClearKey);
if (!authHashResult.getSuccess())
    return ProcessingResult.error(authHashResult.getLog());
// authHashResult.getData() == lowercase hex SHA-256
```

This is the universal preamble of every secured controller handler; the
returned `ProcessingResult` carries the original `LogStatus` (`ERROR` for
empty input, `EXCEPTION` for hashing failure) so transport-visible behavior
stays consistent across endpoints.

## Related

- [security-controller.md](security-controller.md) — where `authHashKey` is
  verified.
- [endpoints.md](../interfaces/endpoints.md) — header contract
  (`Request-Maker-Id`, `Auth-Clear-Key`, `Id`).
- [Request flow](../../architecture/request-flow.md) — the shared
  controller → hash → service path.

---

**Last verified:** 2.0.0-beta-01 — 2026-12-18
