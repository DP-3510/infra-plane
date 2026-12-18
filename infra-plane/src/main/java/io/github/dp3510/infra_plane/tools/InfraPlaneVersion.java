package io.github.dp3510.infra_plane.tools;
// java
import java.io.InputStream;
import java.util.Properties;
// mvn
// core
// sdk
// own

public final class InfraPlaneVersion {

    private static final String UNKNOWN_VERSION = "unknown";
    private static final String VERSION = loadVersion();

    private InfraPlaneVersion(

    ) {

    }

    public static String get() {
        return VERSION;
    }

    private static String loadVersion() {
        try (InputStream inputStream = InfraPlaneVersion.class.getClassLoader().getResourceAsStream("infra-plane-version.properties")) {
            if (inputStream == null)
                return UNKNOWN_VERSION;

            Properties properties = new Properties();
            properties.load(inputStream);

            String version = properties.getProperty("infra-plane.version");
            if (version == null || version.isBlank())
                return UNKNOWN_VERSION;

            return version.trim();
        }
        catch (Exception e) {
            return UNKNOWN_VERSION;
        }
    }
}
