package io.github.dp3510.infra_plane.modules;
// java
// mvn
import org.springframework.context.ConfigurableApplicationContext;
// core
// sdk
// own

public interface SpringApplicationRunnerInt {

    public ConfigurableApplicationContext run(
        String[] args
    );
}
