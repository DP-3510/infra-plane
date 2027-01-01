# Review — st-21 `@ControllerAdvice` transport-error envelope normalization (round 2, fix-r1)

- Step: st-21 (implementation, fix round 1 re-review)
- Stage: implementation review, round 2
- Date: 2026-12-22
- Verdict: **APPROVED**

## Scope of this round

Round 1 (`st-21-review.md`) raised one blocking finding: handled transport
exceptions produced zero server-side log records (silent 500s regression vs
the previous container logging). Everything else was already verified
correct. This round verifies only the fix.

## Evidence inspected

- `infra-plane/src/main/java/io/github/dp3510/infra_plane/controllers/advice/TransportErrorAdvice.java` (fix diff: `emitClientRejection` + `handleUnexpected` emission calls, lines 63-66, 89-101, 107-128)
- `infra-plane/src/test/java/io/github/dp3510/infra_plane/controllers/advice/TransportErrorAdviceTest.java` (15 tests; 3 new emission tests at lines 199-233, capture interceptor at 55-86)
- `sdks/core/.../tools/debugging/ProcessingResult.java` — constructor emits via `emitLogEvent()` (line 130) unless `outputSuppressed`; `error(LogStatus, String, Throwable)` overload (line 211) routes the throwable through `ExceptionDiagnostics.build` into `stackTrace`
- `sdks/core/.../tools/debugging/LogEventPipelineModule.java` — `emit()` catches all exceptions and returns quiet `errorWithoutOutput` results (lines 100-142); emission cannot throw back into the advice
- `sdks/core/.../tools/debugging/LogOutputModule.java` — lazy `getInstance()` singleton (lines 57-69), `emitEvent` pass-through (line 208)
- Repo convention grep — discarded `ProcessingResult.error(...)` used purely as a logging call is established (`SavedServices.java:86`, `QuickEntitiesAccess.java:27,44,...`, `Main.java:35`)
- Self-run verification: `mvn -B -ntp -f infra-plane/pom.xml test -Dtest=TransportErrorAdviceTest` → **Tests run: 15, Failures: 0, Errors: 0 — BUILD SUCCESS** (3.4s). Console output visibly shows `[EXCEPTION]`/`[ERROR]` events routed through the real pipeline.

## Blocking finding resolution — verified

1. **500 path emits EXCEPTION + stack trace.** `handleUnexpected` calls
   `ProcessingResult.error(LogStatus.EXCEPTION, ex.getMessage(), ex)`
   (`TransportErrorAdvice.java:114`). The throwable overload captures the
   stack trace via `ExceptionDiagnostics.build` into the emitted
   `LogEvent.stackTrace`; the constructor's `emitLogEvent()` fires the
   event through `LogOutputModule` → interceptor → processor → router.
   Test `unexpectedExceptionEmitsExceptionLogEvent` asserts
   `LogStatus.EXCEPTION`, `success=false`, message, and non-null
   stackTrace on the captured event.
2. **4xx paths emit ERROR.** `emitClientRejection` calls
   `ProcessingResult.error(LogStatus.ERROR, message)` for both
   `handleMalformedRequest` and `handleSpringErrorResponse` — the same
   severity the envelope reports, no throwable attached (client fault,
   not a server defect). Tests `malformedRequestEmitsErrorLogEvent` and
   `springErrorResponseEmitsErrorLogEvent` assert ERROR + `success=false`
   - null stackTrace.
3. **No double-logging.** The envelope deliberately does not emit
   (`TransportErrorEnvelope` has no `ProcessingResult` dependency); the
   advice emits exactly once per handled exception. The test interceptor
   returns `successWithoutOutput` so capture does not recurse.
4. **Emission cannot break the error path.** `LogEventPipelineModule.emit`
   wraps the whole chain in try/catch and degrades to quiet
   `errorWithoutOutput` results; sink failures are caught in
   `dispatchLocked`. `LogOutputModule.getInstance()` is a lazy
   double-checked singleton safe without `ModuleManager` (confirmed round 1).
5. **No secrets in messages.** Emitted message is `ex.getMessage()` —
   identical content already sent to the client in the envelope body.
   Spring binding messages carry parameter/header NAMES, not values
   (visible in test output: "Required request header 'Auth-Clear-Key' ...
   is not present"). Stack trace is server-side only for the 500 log
   event, matching established `ProcessingResult` EXCEPTION semantics.
6. **Convention match.** Using `ProcessingResult` construction as the
   logging call (discarded return value) is the established repo idiom —
   the comment at `TransportErrorAdvice.java:109-113` documents it
   accurately.

## New issues introduced by the fix

None blocking. Non-blocking observations:

- Every rejected request now writes one ERROR line, including
  `NoResourceFoundException` 404s from scanners/bots — mild log noise,
  but it is the parity the round-1 finding requested and matches
  `ProcessingResult.error` semantics.
- The test's capture interceptor is registered on the singleton
  `LogOutputModule`; surefire runs sequentially (no parallel config in
  `infra-plane/pom.xml`), so `lastCapturedEvent()` cannot race another
  test class. Interceptor is unregistered in `@AfterEach`.
- `assertEquals(false, node.get("success").asBoolean())` (line 260) could
  be `assertFalse` for style consistency — trivial, not worth a round.

## Re-review

Not required — the single blocking finding is resolved with verified
evidence (self-run `mvn test` green, 15/15).
