package io.github.dp3510.infra_plane.modules;
// java
import java.util.Map;
// mvn
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.Main;

public class SpringBootApplicationRunner implements SpringApplicationRunnerInt {

    // pinned defaults; Spring Boot 4.2.0 (spring-boot-starter-parent in
    // infra-plane/pom.xml) already ships the shutdown values below, and the
    // pinned server limits currently equal Boot's own documented defaults
    // (server.tomcat.threads.max=200, server.tomcat.max-swallow-size=2MB,
    // server.max-http-request-header-size=8KB — verified against
    // META-INF/spring-configuration-metadata.json in the 4.2.0 jars
    // spring-boot-tomcat and spring-boot-web-server). The pins are kept as
    // drift protection so a future Boot upgrade cannot silently change
    // drain semantics or loosen resource limits.
    //
    // These are constants, not env knobs. Env overrides still work
    // automatically through Spring relaxed binding, e.g.
    // SERVER_TOMCAT_THREADS_MAX, SERVER_TOMCAT_MAX_SWALLOW_SIZE,
    // SERVER_MAX_HTTP_REQUEST_HEADER_SIZE (env var names derived from the
    // canonical property names per Spring Boot relaxed binding rules).
    //
    // Request BODY size is NOT covered by these server limits: @RequestBody
    // JSON is materialized by Jackson regardless of Tomcat form limits
    // (server.tomcat.max-http-form-post-size / max-http-post-size apply to
    // form/multipart posts only). The effective body-size control is the
    // application-level caps introduced by the infra-audit-hardening
    // initiative (st-12), not these pinned servlet properties.
    public static final Map<String, Object> DEFAULT_PROPERTIES = Map.of(
        "server.shutdown", "graceful",
        "spring.lifecycle.timeout-per-shutdown-phase", "30s",
        "server.tomcat.threads.max", 200,
        "server.tomcat.max-swallow-size", "2MB",
        "server.max-http-request-header-size", "8KB"
    );

    @Override
    public ConfigurableApplicationContext run(
        String[] args
    ) {
        try {
            // Disabled SpringBoot logs
            System.setProperty("logging.level.root", "WARN");
            System.setProperty("logging.level.org.springframework", "WARN");

            SpringApplication app = new SpringApplication(Main.class);

            app.setBannerMode(Banner.Mode.OFF);
            app.setLogStartupInfo(false);
            app.setDefaultProperties(DEFAULT_PROPERTIES);

            return app.run(args);
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while running the spring boot application.", e);
            return null;
        }
    }
}
