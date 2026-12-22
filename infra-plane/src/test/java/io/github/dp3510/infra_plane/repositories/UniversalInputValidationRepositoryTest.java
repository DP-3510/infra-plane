package io.github.dp3510.infra_plane.repositories;
// java
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
// mvn
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.InsertOneModel;
import com.mongodb.client.model.ReplaceOneModel;
import com.mongodb.bulk.BulkWriteResult;
import com.mongodb.client.result.DeleteResult;
import com.mongodb.client.result.UpdateResult;
import org.bson.BsonDocument;
import org.bson.BsonString;
import org.bson.BsonValue;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.InfraPlanePerformanceModule;
import io.github.dp3510.infra_plane.repositories.implementations.Universal_RepositoryImpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// covers the st-13 (S6) repository-level input validation of the
// universal repository: placeMany rejects the WHOLE request with a
// WARNING when any document lacks a non-empty string _id (offender
// count reported, no partial accept, no bulkWrite issued); replaceById
// and removeById report WARNING instead of silent success when nothing
// matched (UpdateResult.getMatchedCount / DeleteResult.getDeletedCount
// == 0). The in-memory fake applies ordered bulkWrite semantics and
// returns honest acknowledged UpdateResult/DeleteResult values — no
// live MongoDB
public class UniversalInputValidationRepositoryTest {

    private static final String DATA_BASE = "iv-db";
    private static final String COLLECTION = "iv-collection";

    private RepositoryTestFakes.RecordingCollectionFactory factory;
    private ValidationFakeState state;
    private Universal_RepositoryImpl repository;

    // SETUP & TEARDOWN
    @BeforeEach
    public void setUp(
    ) {
        ModuleManager.resetForTests();
        ModuleManager.addModule(
            InfraPlanePerformanceModule.class,
            new InfraPlanePerformanceModule(600000L, 10000, 1000));

        this.factory = new RepositoryTestFakes.RecordingCollectionFactory();
        this.state = new ValidationFakeState();
        this.factory.setScriptedResult(ProcessingResult.successWithoutOutput(
            LogStatus.INFO, "Fake validation collection was retrieved.", this.state.proxy()));
        this.repository = new Universal_RepositoryImpl(this.factory);
    }

    @AfterEach
    public void tearDown(
    ) {
        ModuleManager.resetForTests();
    }

    // TESTS — placeMany: a single _id-less document rejects the whole
    // request with WARNING + offender count; nothing is written and no
    // bulkWrite is ever issued (no partial accept)
    @Test
    public void placeManyRejectsWholeRequestOnMissingId(
    ) {
        List<Document> bodies = new ArrayList<>();
        bodies.add(new Document("_id", "ok1"));
        bodies.add(new Document("value", "no-id-here"));
        bodies.add(null);
        bodies.add(new Document("_id", 42));
        bodies.add(new Document("_id", ""));
        bodies.add(new Document("_id", "ok2"));

        ProcessingResult<String> result = this.repository.placeMany(DATA_BASE, COLLECTION, bodies);

        assertFalse(result.getSuccess());
        assertEquals(LogStatus.WARNING, result.getLogStatus(),
            "A place-many payload with _id-less documents must be a WARNING, got: " + result.getLogStatus());
        assertTrue(result.getMessage() != null
            && result.getMessage().contains("[4] of [6]"),
            "The rejection must report the offender count, got: " + result.getMessage());
        assertTrue(result.getMessage().contains("[_id]"),
            "The rejection must name the missing field, got: " + result.getMessage());

        assertEquals(0, this.state.bulkWriteCallCount(),
            "No bulkWrite may be issued for a rejected place-many request.");
        assertEquals(0, this.state.size(), "Nothing may be written on rejection.");
    }

    // TESTS — placeMany boundary variants: absent _id, empty _id and a
    // non-string _id all count as offenders; a fully valid payload
    // passes validation and lands through bulkWrite
    @Test
    public void placeManyAcceptsFullyIdentifiedDocuments(
    ) {
        List<Document> bodies = bodies("p1", "p2", "p3");

        ProcessingResult<String> result = this.repository.placeMany(DATA_BASE, COLLECTION, bodies);

        assertTrue(result.getSuccess(), "placeMany must succeed: " + result.getMessage());
        assertEquals(1, this.state.bulkWriteCallCount(),
            "The whole batch fits one chunk — exactly one bulkWrite.");
        assertEquals(3, this.state.size());
        assertNotNull(this.state.get("p1"));
        assertNotNull(this.state.get("p2"));
        assertNotNull(this.state.get("p3"));
    }

    // TESTS — removeById honesty: deleting an absent id is a WARNING
    // naming the id, deleting a present id stays a success
    @Test
    public void removeByIdWarnsOnNoMatch(
    ) {
        ProcessingResult<String> missing = this.repository.removeById(DATA_BASE, COLLECTION, "absent");

        assertFalse(missing.getSuccess());
        assertEquals(LogStatus.WARNING, missing.getLogStatus(),
            "A no-match removeById must be a WARNING, got: " + missing.getLogStatus());
        assertTrue(missing.getMessage() != null && missing.getMessage().contains("absent"),
            "The warning must name the unmatched id, got: " + missing.getMessage());

        this.state.documents.put("present", new Document("_id", "present"));
        ProcessingResult<String> removed = this.repository.removeById(DATA_BASE, COLLECTION, "present");

        assertTrue(removed.getSuccess(), "A matched removeById must succeed: " + removed.getMessage());
        assertNull(this.state.get("present"));
    }

    // TESTS — replaceById honesty: replacing an absent id is a WARNING
    // (matchedCount == 0), replacing a present id stays a success and
    // upsertById on the same absent id still inserts (upsert semantics
    // are unchanged — matchedCount is not consulted there)
    @Test
    public void replaceByIdWarnsOnNoMatch(
    ) {
        ProcessingResult<String> missing = this.repository.replaceById(
            DATA_BASE, COLLECTION, new Document("_id", "absent").append("v", 1));

        assertFalse(missing.getSuccess());
        assertEquals(LogStatus.WARNING, missing.getLogStatus(),
            "A no-match replaceById must be a WARNING, got: " + missing.getLogStatus());
        assertTrue(missing.getMessage() != null && missing.getMessage().contains("absent"),
            "The warning must name the unmatched id, got: " + missing.getMessage());
        assertNull(this.state.get("absent"), "A no-match replace must not insert.");

        this.state.documents.put("present", new Document("_id", "present").append("v", 0));
        ProcessingResult<String> replaced = this.repository.replaceById(
            DATA_BASE, COLLECTION, new Document("_id", "present").append("v", 2));

        assertTrue(replaced.getSuccess(), "A matched replaceById must succeed: " + replaced.getMessage());
        assertEquals(2, this.state.get("present").get("v"));

        ProcessingResult<String> upserted = this.repository.upsertById(
            DATA_BASE, COLLECTION, new Document("_id", "upserted").append("v", 3));

        assertTrue(upserted.getSuccess(), "upsertById must still insert on a cold id: " + upserted.getMessage());
        assertNotNull(this.state.get("upserted"));
    }

    // TOOLS — body list builder
    private static List<Document> bodies(
        String... ids
    ) {
        List<Document> bodies = new ArrayList<>();
        for (String id : ids)
            bodies.add(new Document("_id", id).append("value", id));
        return bodies;
    }

    // OTHER — in-memory MongoCollection fake: documents live in a
    // ConcurrentHashMap keyed by string _id; bulkWrite applies the ops
    // sequentially honouring ordered semantics; replaceOne/deleteOne
    // decode the eq("_id", id) filter and return honest acknowledged
    // UpdateResult/DeleteResult so the repository's matched/deleted
    // count checks see real values; every mutating call is recorded
    private static final class ValidationFakeState {

        private final Map<String, Document> documents = new ConcurrentHashMap<>();
        private final List<String> writeCalls = new CopyOnWriteArrayList<>();

        @SuppressWarnings("unchecked")
        private com.mongodb.client.MongoCollection<Document> collectionProxy(
        ) {
            try {
                InvocationHandler handler = new InvocationHandler() {
                    @Override
                    public Object invoke(
                        Object proxy,
                        Method method,
                        Object[] args
                    ) {
                        String name = method.getName();

                        if ("bulkWrite".equals(name)) {
                            record(name);
                            return applyBulkWrite(args);
                        }

                        if ("insertOne".equals(name)) {
                            record(name);
                            if (args != null && args.length > 0 && args[0] instanceof Document) {
                                Document document = (Document) args[0];
                                String id = document.getString("_id");
                                if (id != null)
                                    ValidationFakeState.this.documents.put(id, new Document(document));
                            }
                            return null;
                        }

                        if ("replaceOne".equals(name)) {
                            record(name);
                            return applyReplaceOne(args);
                        }

                        if ("deleteOne".equals(name) || "deleteMany".equals(name)) {
                            record(name);
                            return applyDelete(name, args);
                        }

                        // self-returning fluent methods keep the proxy
                        if (method.getReturnType().isInstance(proxy))
                            return proxy;

                        return defaultValue(method.getReturnType());
                    }
                };

                return (com.mongodb.client.MongoCollection<Document>) Proxy.newProxyInstance(
                    UniversalInputValidationRepositoryTest.class.getClassLoader(),
                    new Class<?>[] {MongoCollection.class},
                    handler
                );
            }
            catch (Exception e) {
                throw new IllegalStateException("Failed to build the validation fake collection.", e);
            }
        }

        @SuppressWarnings("unchecked")
        private BulkWriteResult applyBulkWrite(
            Object[] args
        ) {
            List<?> models = args != null && args.length > 0 && args[0] instanceof List
                ? (List<?>) args[0]
                : List.of();

            for (Object model : models) {
                if (model instanceof InsertOneModel) {
                    Document document = (Document) ((InsertOneModel<?>) model).getDocument();
                    String id = document == null ? null : document.getString("_id");
                    if (id != null)
                        this.documents.put(id, new Document(document));
                }
                else if (model instanceof ReplaceOneModel) {
                    ReplaceOneModel<Document> replace = (ReplaceOneModel<Document>) model;
                    String id = filterId(replace.getFilter());
                    Document replacement = replace.getReplacement();
                    if (id != null && this.documents.containsKey(id) && replacement != null)
                        this.documents.put(id, new Document(replacement));
                }
            }

            // the repository ignores the bulk result — unacknowledged
            // is sufficient for the fake (same as the st-09 fake)
            return BulkWriteResult.unacknowledged();
        }

        private UpdateResult applyReplaceOne(
            Object[] args
        ) {
            String id = filterId(args != null && args.length > 0 ? args[0] : null);
            Document replacement = args != null && args.length > 1 && args[1] instanceof Document
                ? (Document) args[1]
                : null;
            boolean upsert = args != null && args.length > 2 && args[2] instanceof com.mongodb.client.model.ReplaceOptions
                && ((com.mongodb.client.model.ReplaceOptions) args[2]).isUpsert();

            if (id == null)
                return UpdateResult.acknowledged(0L, 0L, null);

            Document existing = this.documents.get(id);
            if (existing != null) {
                if (replacement != null)
                    this.documents.put(id, new Document(replacement));
                return UpdateResult.acknowledged(1L, 1L, null);
            }

            if (upsert && replacement != null) {
                this.documents.put(id, new Document(replacement));
                return UpdateResult.acknowledged(0L, 0L, new BsonString(id));
            }

            return UpdateResult.acknowledged(0L, 0L, null);
        }

        private DeleteResult applyDelete(
            String name,
            Object[] args
        ) {
            String id = filterId(args != null && args.length > 0 ? args[0] : null);
            if ("deleteOne".equals(name))
                return DeleteResult.acknowledged(id != null && this.documents.remove(id) != null ? 1 : 0);

            // deleteMany on the in("_id", ids) shape the repository
            // issues; anything else deletes nothing on the fake
            BsonDocument filterDocument = toBsonDocument(args != null && args.length > 0 ? args[0] : null);
            if (filterDocument == null) return DeleteResult.acknowledged(0);

            BsonValue inClause = filterDocument.get("_id");
            if (inClause == null || !inClause.isDocument()) return DeleteResult.acknowledged(0);

            BsonValue values = inClause.asDocument().get("$in");
            if (values == null || !values.isArray()) return DeleteResult.acknowledged(0);

            long deleted = 0;
            for (BsonValue value : values.asArray().getValues()) {
                if (value.isString() && this.documents.remove(value.asString().getValue()) != null)
                    deleted++;
            }
            return DeleteResult.acknowledged(deleted);
        }

        private void record(
            String name
        ) {
            this.writeCalls.add(name);
        }

        private String filterId(
            Object filter
        ) {
            if (!(filter instanceof Bson)) return null;

            BsonDocument filterDocument = toBsonDocument((Bson) filter);
            if (filterDocument == null) return null;

            BsonValue idValue = filterDocument.get("_id");
            if (idValue == null) return null;
            if (idValue instanceof BsonString) return ((BsonString) idValue).getValue();
            return idValue.toString();
        }

        private BsonDocument toBsonDocument(
            Object bson
        ) {
            if (!(bson instanceof Bson)) return null;
            try {
                return ((Bson) bson).toBsonDocument(
                    Document.class, MongoClientSettings.getDefaultCodecRegistry());
            }
            catch (Exception e) {
                return null;
            }
        }

        private Object defaultValue(
            Class<?> type
        ) {
            if (!type.isPrimitive()) return null;
            if (type == boolean.class) return Boolean.FALSE;
            if (type == char.class) return Character.valueOf('\0');
            if (type == byte.class) return Byte.valueOf((byte) 0);
            if (type == short.class) return Short.valueOf((short) 0);
            if (type == int.class) return Integer.valueOf(0);
            if (type == long.class) return Long.valueOf(0L);
            if (type == float.class) return Float.valueOf(0.0f);
            if (type == double.class) return Double.valueOf(0.0d);
            return null;
        }

        // GETTERS & SETTERS
        public com.mongodb.client.MongoCollection<Document> proxy(
        ) {
            return collectionProxy();
        }

        public Document get(
            String id
        ) {
            Document document = this.documents.get(id);
            return document == null ? null : new Document(document);
        }

        public int size(
        ) {
            return this.documents.size();
        }

        public int bulkWriteCallCount(
        ) {
            int count = 0;
            for (String call : this.writeCalls)
                if ("bulkWrite".equals(call)) count++;
            return count;
        }
    }
}
