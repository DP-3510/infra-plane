package io.github.dp3510.infra_plane.modules;
// java
// mvn
// core
// own
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class MongoDBModuleStateTest {

    // STATE is process-global: every test that publishes restores the empty
    // default afterwards so no test observes another test's publication
    @AfterEach
    public void tearDown() {
        MongoDBModule.publish(MongoDBModuleState.empty());
    }

    @Test
    public void emptyStateIsNonNullWithNonNullConfigAndNullFields() {
        MongoDBModuleState state = MongoDBModuleState.empty();

        assertNotNull(state);
        assertNotNull(state.getConfig());
        assertFalse(state.getWereLoaded());

        MongoDBConfig config = state.getConfig();
        assertNull(config.getMongoDbUse());
        assertNull(config.getMongoDbHost());
        assertNull(config.getMongoDbPort());
        assertNull(config.getMongoDbAuth());
        assertNull(config.getInfrastructureDataBaseName());
        assertNull(config.getServicesCollectionName());
        assertNull(config.getConfigsCollectionName());
        assertNull(config.getServicesReportsCollectionName());
        assertNull(config.getTokensCollectionName());
    }

    @Test
    public void moduleAccessorsNeverReturnNullBeforeFirstPublish() {
        // fresh JVM state is the empty() publication: config() must be
        // non-null with null fields and wereLoaded=false, exactly like the
        // pre-load static fields
        assertNotNull(MongoDBModule.state());
        assertNotNull(MongoDBModule.config());
        assertFalse(MongoDBModule.wereLoaded());
        assertNull(MongoDBModule.config().getMongoDbHost());
    }

    @Test
    public void publishSwapsTheWholeStateAtomically() {
        MongoDBConfig config = new MongoDBConfig(
            true,
            "localhost",
            27017,
            false,
            "infra",
            "services",
            "configs",
            "service_reports",
            "tokens"
        );
        MongoDBModuleState candidate = new MongoDBModuleState(config, true);

        MongoDBModule.publish(candidate);

        // a single publication is visible through every accessor at once —
        // no torn mix of old and new values is possible
        assertSame(candidate, MongoDBModule.state());
        assertSame(config, MongoDBModule.config());
        assertTrue(MongoDBModule.wereLoaded());
        assertEquals("localhost", MongoDBModule.config().getMongoDbHost());
        assertEquals(27017, MongoDBModule.config().getMongoDbPort());
        assertEquals("tokens", MongoDBModule.config().getTokensCollectionName());
    }

    @Test
    public void publishNullResetsToTheEmptyState() {
        MongoDBModule.publish(new MongoDBModuleState(new MongoDBConfig(), true));
        assertTrue(MongoDBModule.wereLoaded());

        MongoDBModule.publish(null);

        assertNotNull(MongoDBModule.state());
        assertNotNull(MongoDBModule.config());
        assertFalse(MongoDBModule.wereLoaded());
        assertNull(MongoDBModule.config().getMongoDbHost());
    }

    @Test
    public void stateWithNullConfigDegradesToEmptyConfig() {
        MongoDBModuleState state = new MongoDBModuleState(null, true);

        assertNotNull(state.getConfig());
        assertNull(state.getConfig().getMongoDbHost());
        assertTrue(state.getWereLoaded());
    }
}
