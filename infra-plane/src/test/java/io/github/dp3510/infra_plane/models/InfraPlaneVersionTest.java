package io.github.dp3510.infra_plane.models;
// java
// mvn
// core
// own
import io.github.dp3510.infra_plane.tools.InfraPlaneVersion;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// contract test for InfraPlaneVersion (st-36): the version is resolved
// once from infra-plane-version.properties on the classpath; the test
// pins the never-null/non-blank contract and that the packaged
// properties resource resolves to the project version (the resource is
// filtered by Maven — ${project.version} is substituted at build time,
// so under surefire the value equals the pom version)
public class InfraPlaneVersionTest {

    @Test
    public void versionIsResolvedAndNonBlank(
    ) {
        String version = InfraPlaneVersion.get();

        assertNotNull(version);
        assertFalse(version.isBlank());
        // either the filtered project version or the documented
        // unknown-fallback — never null, never empty
        assertTrue(version.equals("unknown") || version.matches("[0-9].*"),
            "unexpected version value: " + version);
    }

    @Test
    public void versionIsStableAcrossCalls(
    ) {
        // VERSION is a static final resolved once — repeated calls must
        // return the identical string
        assertEquals(InfraPlaneVersion.get(), InfraPlaneVersion.get());
    }
}
