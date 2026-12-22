# Review — st-21 `@ControllerAdvice` transport-error envelope normalization

- Step: st-21 (implementation)
- Stage: implementation review, round 1
- Date: 2026-12-22
- Verdict: **CHANGES_REQUESTED**

## Evidence inspected

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/controllers/advice/TransportErrorEnvelope.java` (new)
- `infra-plane/src/main/java/io/github/dp3510/infra_plane/controllers/advice/TransportErrorAdvice.java` (new)
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/controllers/advice/TransportErrorAdviceTest.java` (new, 12 tests)
- Spec: `plan/infra-audit-hardening/sections/step-decomposition.md` `### Step st-21`; `sections/remediation-design.md` §A4 + decision D7
- `ProcessingResult` (`sdks/core/.../ProcessingResult.java`) getter/field set and `emitLogEvent()`
- `Universal_Controller.binaryErrorResponse` (lines ~398-414) precedent
- Spring Framework 7.1.0 jars (`spring-web`, `spring-webmvc`, `spring-beans` from `~/.m2`) — `javap` hierarchy checks
- `Main.java` `@ComponentScan(basePackages = {"io.github.dp3510.infra_plane", ...})` — advice package is scanned
- `git status`/`git diff` — step touches only the new `controllers/advice` package + its test (plus unrelated wave files owned by other steps)
- Wave-gate `mvn clean verify` GREEN per orchestrator (not re-run; read-only review)

## Verified correct

1. **Envelope property set matches `ProcessingResult` serialization** — getters `getSuccess/getLogStatus/getCreatedAt/getMessage/getLog/getStackTrace/getData` produce exactly `success/logStatus/createdAt/message/log/stackTrace/data`; `ProcessingResult`'s extra fields (`dataOutput`, `outputSuppressed`) have no getters and are not serialized. Test `envelopeSerializesWithProcessingResultPropertySet` pins the set with the real Jackson 3 mapper. Plain final class, no record — per spec.
2. **Spring 7.1 exception hierarchy verified by `javap`** — every type in `handleSpringErrorResponse` implements `ErrorResponse` (via `ServletRequestBindingException`, `HttpMediaTypeException`, `ErrorResponseException`, or directly), so the `(ErrorResponse) ex` cast cannot `ClassCastException`. `HttpMessageNotReadableException` and `MethodArgumentTypeMismatchException` do NOT implement `ErrorResponse` in Framework 7.1 (verified: no `getStatusCode`, plain `NestedRuntimeException`/`TypeMismatchException` chains), so grouping them under the pinned-400 handler is correct, not redundant.
3. **No business-exception shadowing** — zero `throw new` / custom exception types in app sources; auth denials are `ProcessingResult` SECURITY results inside the HTTP-200 contract, not exceptions. The `Exception` catch-all cannot swallow a `ProcessingResult`-carrying or security-denial path.
4. **Status choices sane** — binding/conversion → 400; `ErrorResponse` family keeps declared status (415/405/404/422…); unexpected → 500 EXCEPTION with stack trace. No `LogStatus`→HTTP mapping — D7 envelope-only honored.
5. **Security posture** — stack trace in the 500 body is identical exposure to the existing `ProcessingResult` EXCEPTION serialization already returned to clients; `ex.getMessage()` content is comparable to Spring's previous default error detail. No new leak beyond the established contract.
6. **Test quality** — 12 tests cover every handler branch, status preservation, JSON content type, and serialized property set; direct handler invocation matches repo test style (no MockMvc/spring-boot-starter-test in this repo).

## Blocking findings

1. **Handled exceptions are never logged server-side — silent 500s (observability regression).**
   `TransportErrorAdvice.handleUnexpected` (and the two 4xx handlers) convert exceptions to an envelope but emit nothing to the app's log pipeline. `TransportErrorEnvelope` deliberately skips `ProcessingResult`'s `emitLogEvent()` (comment at `TransportErrorEnvelope.java:92-94`), and the advice itself performs no logging. Before this change, unexpected exceptions propagated to the servlet container and were logged by Spring Boot/Tomcat; after this change a caught `Exception` produces a client-visible stack trace but **zero server-side record** — an operator cannot diagnose a 500 from logs. This violates the repo convention that caught exceptions are surfaced as `LogStatus.EXCEPTION` "always paired with a throwable" through the log pipeline (`ProcessingResult.emitLogEvent` → `LogOutputModule.getInstance().emitEvent(...)`, which is a lazily-initialized static singleton and is safe to call without `ModuleManager`).
   **Requested change:** emit a server-side log event for handled exceptions — at minimum in `handleUnexpected` (e.g., construct `ProcessingResult.error(LogStatus.EXCEPTION, ex.getMessage(), ex)` for its emission side effect, or emit an equivalent `LogEvent` via `LogOutputModule`), and preferably for the 4xx paths too for parity with `ProcessingResult.error` semantics. Add/adjust a test asserting the emission (or document why client-input 4xx are exempt). If the implementer judges `LogOutputModule` unsafe on the transport path, that judgment must be recorded in the deviation log with evidence.

## Non-blocking observations

- `ErrorResponse` implementors that do NOT extend `ErrorResponseException` and are absent from the handler list — e.g. `MethodArgumentNotValidException`, `BindException` — would fall through to the catch-all and return 500 instead of their declared 4xx. Unreachable today (no `@Valid`/`@Validated` on any controller — verified by grep); worth a comment or follow-up if bean validation is ever introduced.
- `HttpStatus.resolve(...)` fallback maps any unresolvable/custom status code to 400; passing the `HttpStatusCode` through to `ResponseEntity.status(...)` directly would preserve exotic statuses. Edge case only.
- The catch-all also normalizes Spring-internal exceptions not in the ErrorResponse list (e.g. async timeouts, `HttpMessageNotWritableException`) to a 500 envelope — acceptable and arguably more consistent than the previous Whitelabel.
- Advice is stateless, correctly uses constructor-free `@RestControllerAdvice`, and is picked up by the existing `@ComponentScan` of `io.github.dp3510.infra_plane`.

## Re-review

Required after the logging fix lands (round 2 should be short — verify emission path + test).
