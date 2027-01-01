# st-31 review — Pin servlet/server limits in `DEFAULT_PROPERTIES` (P6)

- Step: st-31 (implementation)
- Review round: 1
- Date: 2026-12-22
- Verdict: **APPROVED**

## Evidence inspected

- `git diff` of `infra-plane/src/main/java/io/github/dp3510/infra_plane/modules/SpringBootApplicationRunner.java` and `infra-plane/src/test/java/io/github/dp3510/infra_plane/modules/SpringRuntimeModuleTest.java` (uncommitted working-tree changes; wave-gate `mvn clean verify` GREEN per orchestrator).
- Spec: `plan/infra-audit-hardening/sections/step-decomposition.md` `### Step st-31`; design: `sections/remediation-design.md` §P6 (lines ~650-662).
- `infra-plane/pom.xml` parent `spring-boot-starter-parent` = **4.2.0** (line 10).
- Independently extracted `META-INF/spring-configuration-metadata.json` from local `~/.m2` jars `spring-boot-tomcat-4.2.0.jar` and `spring-boot-web-server-4.2.0.jar` and verified the three property names/defaults.
- `SpringBootApplicationRunner.java:59` — `app.setDefaultProperties(DEFAULT_PROPERTIES)` (default properties = lowest-precedence source; env/system props override via relaxed binding).
- `STATUS.md` implementer entry for st-31.

## Findings

No blocking findings. Acceptance criteria check:

1. **Property names/values verified against Boot 4.2.0 jars (not docs):**
   - `server.tomcat.threads.max` — Integer, defaultValue **200** (spring-boot-tomcat) ✓
   - `server.tomcat.max-swallow-size` — DataSize, defaultValue **2MB** (spring-boot-tomcat) ✓
   - `server.max-http-request-header-size` — DataSize, defaultValue **8KB** (spring-boot-web-server) ✓
   Pinned values equal Boot's own defaults → drift protection only, no behavior change, exactly as §P6 prescribes ("e.g. 200" / safe defaults).
2. **Pinning approach consistent:** extends the existing graceful-shutdown `DEFAULT_PROPERTIES` `Map.of` (now 5 entries; Map.of supports up to 10 pairs). Mixed `Integer`/`String` values are correct — `defaultProperties` feed a `PropertiesPropertySource` and Boot's Binder converts `"2MB"`/`"8KB"` to `DataSize` via relaxed binding.
3. **Env override documented:** code comment (lines ~16-33) gives correct relaxed-binding env names (`SERVER_TOMAT_THREADS_MAX` family → actually `SERVER_TOMCAT_THREADS_MAX`, `SERVER_TOMCAT_MAX_SWALLOW_SIZE`, `SERVER_MAX_HTTP_REQUEST_HEADER_SIZE`) — all correct per Boot rules; satisfies st-31 output "document env-override path" and pre-documents for st-26. Also documents that body-size is governed by st-12 app caps, not Tomcat form limits — matches §P6 requirement.
4. **Test asserts real map contents:** `defaultPropertiesPinServerLimits` asserts all three keys/values directly against `DEFAULT_PROPERTIES` (`assertEquals(200, ...)`, `"2MB"`, `"8KB"`). `java.util.Map` already imported. Test lives in existing `SpringRuntimeModuleTest` — consistent with "runner/properties test if exists" touch spec.
5. **No unintended behavior change:** pinned values = Boot 4.2.0 defaults → zero runtime delta; defaults are lowest precedence so env overrides still win.
6. **Style:** comment style, 4-space indent, naming all conform to Appendix A; comment explicitly cites Boot version and metadata source as required ("cite Boot docs/source in code comment").

## Non-blocking observations

- The `Map.of` value types are heterogeneous (`String` for shutdown, `Integer`/`String` mix for new pins) — harmless since the map feeds a property source, but a future reader could wonder why `threads.max` is `Integer` while sizes are `String`. Acceptable as-is.
- Comment block is fairly long (~20 lines); justified by the plan's explicit documentation requirements (env override + body-size caveat + version citation).

## Another review pass required?

No — APPROVED as-is.

## Re-verification (round 2, independent reviewer)

- Re-inspected `git diff` of `SpringBootApplicationRunner.java` and `SpringRuntimeModuleTest.java`: st-31's contribution is exactly the three `DEFAULT_PROPERTIES` pins + `defaultPropertiesPinServerLimits` test. The TLS-launch tests and `runWithCapturedOutput` helper in the same test file belong to st-30 (separate step, already implemented) — not st-31 scope creep.
- Independently re-extracted `META-INF/spring-configuration-metadata.json` from local `~/.m2` `spring-boot-tomcat-4.2.0.jar` and `spring-boot-web-server-4.2.0.jar`:
  - `server.tomcat.threads.max` = Integer, default **200** ✓
  - `server.tomcat.max-swallow-size` = DataSize, default **2MB** ✓
  - `server.max-http-request-header-size` = DataSize, default **8KB** ✓
  Pinned values equal Boot 4.2.0 defaults → zero runtime delta; drift protection only, matching §P6.
- Confirmed `app.setDefaultProperties(DEFAULT_PROPERTIES)` at `SpringBootApplicationRunner.java:59` — lowest-precedence source, env/`SERVER_*` relaxed-binding overrides still win; `pom.xml` parent = spring-boot-starter-parent 4.2.0 (line 11).
- Spec outputs all present: three pins in `Map.of` (5 entries, within Map.of's 10-pair limit), comment documents env-override names and the body-size/st-12-caps caveat required by step-decomposition st-31.
- Verdict stands: **APPROVED**.
