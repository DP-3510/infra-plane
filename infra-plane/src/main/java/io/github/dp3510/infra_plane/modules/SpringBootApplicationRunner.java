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

    // pinned graceful-shutdown defaults; Spring Boot 4.2.0 already ships
    // these values, the pin is kept as drift protection so a future Boot
    // upgrade cannot silently change drain semantics
    public static final Map<String, Object> DEFAULT_PROPERTIES = Map.of(
        "server.shutdown", "graceful",
        "spring.lifecycle.timeout-per-shutdown-phase", "30s"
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
