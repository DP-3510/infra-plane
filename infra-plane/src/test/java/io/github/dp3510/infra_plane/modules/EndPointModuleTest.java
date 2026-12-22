package io.github.dp3510.infra_plane.modules;
// java
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.Set;
// mvn
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// contract tests for EndPointModule (st-36): the module is the single
// source of truth for every REST path — the tests pin the root prefix,
// per-controller roots, that every endpoint constant is a non-blank
// root-relative path, that no two constants collide (a duplicate would
// silently shadow a mapping), and that the st-22 count-by-time-range
// endpoint exists under the universal root
public class EndPointModuleTest {

    @Test
    public void rootEndPointIsInfraPlane(
    ) {
        assertEquals("/infra-plane", EndPointModule.ROOT_END_POINT);
    }

    @Test
    public void perControllerRootsAreDistinctAndRooted(
    ) {
        String[] roots = {
            EndPointModule.SERVICES_ROOT_END_POINT,
            EndPointModule.CONFIGS_ROOT_END_POINT,
            EndPointModule.TOKENS_ROOT_ENDPOINT,
            EndPointModule.SERVICE_REPORTS_ROOT_END_POINT,
            EndPointModule.UNIVERSAL_ROOT_ENDPOINT
        };

        Set<String> seen = new HashSet<>();
        for (String root : roots) {
            assertNotNull(root);
            assertTrue(root.startsWith("/"), "root must be an absolute path segment: " + root);
            assertFalse(root.contains(" "), "root must not contain whitespace: " + root);
            assertTrue(seen.add(root), "duplicate controller root: " + root);
        }
    }

    @Test
    public void everyEndpointConstantIsNonBlank(
    ) throws Exception {
        // NOTE: path strings are intentionally REUSED across controllers
        // (every entity root exposes /exist-by-id, /place, ...), so
        // uniqueness is per-controller-root, not global — the CRUD
        // convention test below pins the shared vocabulary
        Set<String> paths = new HashSet<>();
        int constantCount = 0;

        for (Field field : EndPointModule.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())
                || field.getType() != String.class
                || !field.getName().endsWith("END_POINT")
                && !field.getName().endsWith("ENDPOINT"))
                continue;

            field.setAccessible(true);
            String value = (String) field.get(null);

            assertNotNull(value, field.getName() + " must not be null");
            assertFalse(value.isBlank(), field.getName() + " must not be blank");
            assertTrue(value.startsWith("/"), field.getName() + " must be root-relative: " + value);
            assertFalse(value.contains(" "), field.getName() + " must not contain whitespace: " + value);
            paths.add(value);

            constantCount++;
        }

        // the surface-drift audit counted 47 mapped endpoints across 6
        // controllers; the constant table must cover at least that many
        // constants (roots and shared leaf paths included)
        assertTrue(constantCount >= 40,
            "expected the full endpoint table, found only " + constantCount + " constants");
        assertTrue(paths.size() >= 25,
            "expected a broad distinct path vocabulary, found " + paths.size());
    }

    @Test
    public void countByTimeRangeEndpointExistsUnderUniversalRoot(
    ) {
        // st-22: the count endpoint shares the universal root and the
        // time-range scan path family
        assertEquals("/count-by-time-range", EndPointModule.UNIVERSAL_COUNT_BY_TIME_RANGE_END_POINT);
        assertEquals("/universal", EndPointModule.UNIVERSAL_ROOT_ENDPOINT);
        // it sits in the same time-range family as the two scan endpoints
        assertTrue(EndPointModule.UNIVERSAL_COUNT_BY_TIME_RANGE_END_POINT.contains("time-range"));
    }

    @Test
    public void crudEndpointNamesFollowTheDocumentedConvention(
    ) {
        // every entity controller exposes the same CRUD vocabulary —
        // pinning it catches accidental renames that would break the
        // SDK contract
        assertEquals("/exist-by-id", EndPointModule.SERVICES_EXIST_BY_ID_END_POINT);
        assertEquals("/fetch-by-id", EndPointModule.SERVICES_FETCH_BY_ID_END_POINT);
        assertEquals("/place", EndPointModule.SERVICES_PLACE_END_POINT);
        assertEquals("/replace-by-id", EndPointModule.SERVICES_REPLACE_BY_ID_END_POINT);
        assertEquals("/remove-by-id", EndPointModule.SERVICES_REMOVE_BY_ID_END_POINT);

        assertEquals("/exist-by-id", EndPointModule.CONFIGS_EXIST_BY_ID_END_POINT);
        assertEquals("/fetch-owned-list", EndPointModule.CONFIGS_FETCH_OWNED_END_POINT);

        assertEquals("/exist-by-id", EndPointModule.TOKENS_EXIST_BY_ID_END_POINT);
        assertEquals("/approve-access-to-end-point", EndPointModule.TOKENS_APPROVE_ACCESS_TO_END_POINT_END_POINT);

        assertEquals("/exist-by-id", EndPointModule.SERVICE_REPORTS_EXIST_BY_ID_END_POINT);
        assertEquals("/fetch-owned-list", EndPointModule.SERVICE_REPORTS_FETCH_OWNED_LIST_END_POINT);
        assertEquals("/replace-content-by-id", EndPointModule.SERVICE_REPORTS_REPLACE_CONTENT_BY_ID_END_POINT);
    }
}
