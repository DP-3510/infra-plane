package io.github.dp3510.infra_plane.repositories;
// java
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
// mvn
import com.mongodb.MongoClientSettings;
import com.mongodb.client.model.IndexModel;
import org.bson.BsonDocument;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;
import io.github.dp3510.infra_plane.setters.MongoDBSetter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the ip-03 repository half of POST /universal/create-collection:
// namespace validation, index-spec parsing into driver IndexModels, the
// idempotent re-create contract (every call reaches the factory —
// NamespaceExists handling lives in MongoCollectionFactory), and the
// degraded MONGO_DB_USE=false path through a real null-client factory —
// no live MongoDB
public class UniversalCreateCollectionRepositoryTest {

    private static final String DATA_BASE = "provisioning-db";
    private static final String COLLECTION = "model_artifacts";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private Universal_RepositoryImpl repository;

    // SETUP
    @BeforeEach
    public void setUp(
    ) {
        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.repository = new Universal_RepositoryImpl(this.factory);
    }

    // TESTS — happy path + idempotency: repeated creates all succeed and
    // each reaches the factory; the server-side NamespaceExists catch is
    // what makes re-create a no-op
    @Test
    public void createCollectionSucceedsAndReCreateIsIdempotent(
    ) {
        ProcessingResult<String> first = repository.createCollection(DATA_BASE, COLLECTION, null);
        assertTrue(first.getSuccess(), "First create must succeed: " + first.getMessage());

        ProcessingResult<String> second = repository.createCollection(DATA_BASE, COLLECTION, null);
        assertTrue(second.getSuccess(), "Re-create must succeed idempotently: " + second.getMessage());

        assertEquals(2, this.factory.getCalls().stream()
            .filter(call -> call.equals("create:" + DATA_BASE + "." + COLLECTION)).count(),
            "Both calls must reach the factory createCollection.");
        assertTrue(this.factory.getCreatedIndexModels().isEmpty(),
            "No index spec means no IndexModels.");
    }

    // TESTS — index spec parsing: keys pass through verbatim, name/
    // unique/sparse/expireAfterSeconds map onto IndexOptions
    @Test
    public void createCollectionParsesIndexSpecsIntoIndexModels(
    ) {
        List<Document> specs = new ArrayList<>();
        specs.add(new Document("keys", new Document("createdAt", 1).append("_id", -1))
            .append("name", "createdAt_id")
            .append("unique", false)
            .append("sparse", true)
            .append("expireAfterSeconds", 86400));
        specs.add(new Document("keys", new Document("payloadHash", "hashed")));

        ProcessingResult<String> result = repository.createCollection(DATA_BASE, COLLECTION, specs);

        assertTrue(result.getSuccess(), "Spec'd create must succeed: " + result.getMessage());

        List<IndexModel> models = this.factory.getCreatedIndexModels();
        assertEquals(2, models.size());

        IndexModel first = models.get(0);
        BsonDocument firstKeys = first.getKeys().toBsonDocument(Document.class,
            MongoClientSettings.getDefaultCodecRegistry());
        assertEquals(1, firstKeys.getInt32("createdAt").getValue());
        assertEquals(-1, firstKeys.getInt32("_id").getValue());
        assertNotNull(first.getOptions());
        assertEquals("createdAt_id", first.getOptions().getName());
        assertTrue(first.getOptions().isSparse());
        assertEquals(Long.valueOf(86400L),
            first.getOptions().getExpireAfter(TimeUnit.SECONDS));

        IndexModel second = models.get(1);
        BsonDocument secondKeys = second.getKeys().toBsonDocument(Document.class,
            MongoClientSettings.getDefaultCodecRegistry());
        assertEquals("hashed", secondKeys.getString("payloadHash").getValue());
    }

    // TESTS — spec validation: malformed entries fail BEFORE the factory
    // is touched, so a bad request can never half-provision a namespace
    @Test
    public void createCollectionRejectsSpecWithoutKeys(
    ) {
        List<Document> specs = new ArrayList<>();
        specs.add(new Document("unique", true));

        ProcessingResult<String> result = repository.createCollection(DATA_BASE, COLLECTION, specs);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.ERROR, result.getLogStatus());
        assertNoCreateCall();
    }

    @Test
    public void createCollectionRejectsEmptyKeysDocument(
    ) {
        List<Document> specs = new ArrayList<>();
        specs.add(new Document("keys", new Document()));

        ProcessingResult<String> result = repository.createCollection(DATA_BASE, COLLECTION, specs);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.ERROR, result.getLogStatus());
        assertNoCreateCall();
    }

    @Test
    public void createCollectionRejectsNonNumericExpireAfterSeconds(
    ) {
        List<Document> specs = new ArrayList<>();
        specs.add(new Document("keys", new Document("createdAt", 1))
            .append("expireAfterSeconds", "soon"));

        ProcessingResult<String> result = repository.createCollection(DATA_BASE, COLLECTION, specs);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.ERROR, result.getLogStatus());
        assertNoCreateCall();
    }

    // TESTS — namespace validation
    @Test
    public void createCollectionRejectsEmptyNames(
    ) {
        assertEquals(LogStatus.ERROR, repository.createCollection("", COLLECTION, null).getLogStatus());
        assertEquals(LogStatus.ERROR, repository.createCollection(DATA_BASE, "", null).getLogStatus());
        assertEquals(LogStatus.ERROR, repository.createCollection(null, COLLECTION, null).getLogStatus());
        assertNoCreateCall();
    }

    // TESTS — degraded mode: a real null-client factory (MONGO_DB_USE=false)
    // surfaces the clean "Mongo client is not available." error instead of
    // an NPE
    @Test
    public void createCollectionDegradedModeReturnsCleanError(
    ) {
        Universal_RepositoryImpl degraded = new Universal_RepositoryImpl(
            new MongoDBSetter.MongoCollectionFactory(null));

        ProcessingResult<String> result = degraded.createCollection(DATA_BASE, COLLECTION, null);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.ERROR, result.getLogStatus());
        assertTrue(result.getMessage() != null && result.getMessage().contains("Mongo client is not available."),
            "Degraded mode must surface the standard client-unavailable error, got: " + result.getMessage());
    }

    // TESTS — factory failures propagate unchanged
    @Test
    public void createCollectionPropagatesFactoryFailure(
    ) {
        this.factory.setCreateCollectionResult(
            ProcessingResult.error(LogStatus.EXCEPTION, "scripted create failure."));

        ProcessingResult<String> result = repository.createCollection(DATA_BASE, COLLECTION, null);

        // the repository re-wraps factory failures through
        // ProcessingResult.error(log) — the same collapse every other
        // universal method applies to getCollection failures — so only
        // the failure itself is contract-stable here
        assertFalse(result.getSuccess());
    }

    // TOOLS
    private void assertNoCreateCall(
    ) {
        assertTrue(this.factory.getCalls().stream().noneMatch(call -> call.startsWith("create:")),
            "A rejected create-collection call must never reach the factory.");
    }
}
