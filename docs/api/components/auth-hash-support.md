# AuthHashSupport — credential hashing

`io.github.dp3510.infra_plane.tools.AuthHashSupport` is a `final` utility class
(private constructor) with three `public static` methods around SHA-256:
`hashAuthClearKey` turns the clear-text `Auth-Clear-Key` header into the
`authHashKey` the service layer verifies; `compareAuthHashes` performs the
**constant-time** (`MessageDigest.isEqual`) comparison used by
`SecurityController.isServiceAuthorized`; and `hashHeaderValue` is a generic
header-value hashing helper. All hashing delegates to core's
`io.github.dp3510.core.tools.Parse.toSha256`.

**Source:** `tools/AuthHashSupport.java`, core `tools/Parse.java`
(`toSha256(String)` at `Parse.java:285`, core `1f940de`)
**Audience:** contributors, SDK integrators

## Method inventory

| Method | Signature | Input validation | `ProcessingResult` payload | Failure modes |
|--------|-----------|------------------|----------------------------|---------------|
| `hashAuthClearKey` | `(String authClearKey)` | `null`/empty → `error(ERROR, "Variable [authClearKey] is null or empty.")` | `ProcessingResult<String>` — lowercase hex SHA-256 of the UTF-8 bytes | `error` propagates the `Parse.toSha256` result on hash failure; `EXCEPTION` on any throwable |
| `hashHeaderValue` | `(String value, String variableName)` | `null`/empty `value` → `error(ERROR, "Variable [<variableName>] is null or empty.")` | `ProcessingResult<String>` — same SHA-256 hex | identical |
| `compareAuthHashes` | `(String storedHash, String requestHash)` | `null`/empty either side → `error(SECURITY)` | `ProcessingResult<Boolean>` — `MessageDigest.isEqual` over the UTF-8 bytes of both canonical lowercase hex strings (constant time) | `EXCEPTION` on throwable |

**`hashHeaderValue` status:** **unused by main code** since the token-id
transport normalization (decision D5) — the `Id` header of
`GET /infra-plane/tokens/approve-access-to-end-point` now travels raw (token
documents are stored under their raw `_id`), so nothing calls this helper.
It is retained as a public utility covered by `AuthHashSupportTest`;
`variableName` is used solely for log messages and does not affect the hash.

## Where it is called

Every secured controller hashes `Auth-Clear-Key` exactly once per request via
`hashAuthClearKey` before invoking its `@Service` — grep-verified call sites:
`Services_Controller` (5), `Configs_Controller` (7), `ServiceReports_Controller`
(8), `Tokens_Controller` (6), `Universal_Controller` (21). `Base_Controller`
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
  verifies it through `compareAuthHashes` — constant-time
  `MessageDigest.isEqual`, not `String.equals` — see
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

**Last verified:** 2.0.0-beta-01 — 2026-12-22
