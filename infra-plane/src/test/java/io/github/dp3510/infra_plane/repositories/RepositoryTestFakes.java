package io.github.dp3510.infra_plane.repositories;
// java
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.concurrent.atomic.AtomicInteger;
// mvn
import com.mongodb.MongoClientSettings;
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoCursor;
import com.mongodb.client.gridfs.GridFSBucket;
import com.mongodb.client.model.IndexModel;
import com.mongodb.client.model.IndexOptions;
import org.bson.Document;
import org.bson.conversions.Bson;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import io.github.dp3510.infra_plane.setters.MongoDBSetter;

// shared fakes for the lazy-collection-resolution tests: a
// MongoCollectionFactory subclass that records the (dataBase,
// collection) pair of every getCollection call and returns a scripted
// result (default: success carrying a proxy MongoCollection whose find
// yields a canned document), plus java.lang.reflect.Proxy-based
// MongoCollection/FindIterable/MongoCursor stand-ins so repository
// success paths run without a live MongoDB. The scan-testing additions
// (universal-api-expansion ip-06) let a test script a List<Document>
// result that into()/first()/iterator()/cursor() yield, record every
// createIndex/createIndexes spec (keys + options, per collection),
// script a createIndex failure, and capture every find()/fluent
// (filter/sort/limit/projection/...)/terminal call so repository tests
// can assert the exact query shape. Also the MongoDBModule state
// snapshot/publish helpers — the published MongoDBModuleState is
// process-global and lives outside the ModuleManager registry, so
// every test class touching it must restore the captured state itself
public final class RepositoryTestFakes {

    // CONSTRUCTORS
    private RepositoryTestFakes(

    ) {
    }

    // OTHER — collection proxies
    @SuppressWarnings("unchecked")
    public static MongoCollection<Document> proxyCollection(
        Document findResult
    ) {
        return proxyCollection(new FakeCollectionState(findResult));
    }

    @SuppressWarnings("unchecked")
    private static MongoCollection<Document> proxyCollection(
        FakeCollectionState state
    ) {
        try {
            InvocationHandler collectionHandler = new InvocationHandler() {
                @Override
                public Object invoke(
                    Object proxy,
                    Method method,
                    Object[] args
                ) {
                    String name = method.getName();

                    if ("find".equals(name)) {
                        recordCall(state, name, args);
                        return proxyFindIterable(state);
                    }

                    // index ensures are recorded BEFORE a scripted
                    // failure throws, so tests can count the attempts
                    if ("createIndex".equals(name)) {
                        recordIndexSpecs(state, args);

                        if (state.indexCreationFailure != null)
                            throw state.indexCreationFailure;

                        return state.createdIndexName;
                    }

                    if ("createIndexes".equals(name)) {
                        int recorded = recordIndexModels(state, args);

                        if (state.indexCreationFailure != null)
                            throw state.indexCreationFailure;

                        List<String> names = new ArrayList<>();
                        for (int i = 0; i < recorded; i++)
                            names.add(state.createdIndexName);

                        return names;
                    }

                    // countDocuments is recorded and answered from the
                    // scripted count; absent a script it reports the
                    // scripted document page size so a count over a
                    // fixture matches the scan cardinality (st-22)
                    if ("countDocuments".equals(name)) {
                        recordCall(state, name, args);

                        if (state.countDocumentsResult != null)
                            return state.countDocumentsResult;

                        return Long.valueOf(state.documentsSnapshot().size());
                    }

                    // write ops whose results the repositories ignore
                    if ("insertOne".equals(name) || "insertMany".equals(name) ||
                        "replaceOne".equals(name) || "replaceMany".equals(name) ||
                        "deleteOne".equals(name) || "deleteMany".equals(name) ||
                        "updateOne".equals(name) || "updateMany".equals(name) ||
                        "bulkWrite".equals(name))
                        return null;

                    // self-returning fluent methods keep the proxy
                    if (method.getReturnType().isInstance(proxy))
                        return proxy;

                    return defaultValue(method.getReturnType());
                }
            };

            return (MongoCollection<Document>) Proxy.newProxyInstance(
                RepositoryTestFakes.class.getClassLoader(),
                new Class<?>[] {MongoCollection.class},
                collectionHandler
            );
        }
        catch (Exception e) {
            throw new IllegalStateException("Failed to build the fake mongo collection.", e);
        }
    }

    @SuppressWarnings("unchecked")
    private static FindIterable<Document> proxyFindIterable(
        FakeCollectionState state
    ) {
        try {
            InvocationHandler iterableHandler = new InvocationHandler() {
                @Override
                public Object invoke(
                    Object proxy,
                    Method method,
                    Object[] args
                ) {
                    String name = method.getName();

                    // every fluent/terminal call is recorded so tests
                    // can assert the query shape (filter, sort, limit,
                    // projection, into, first, ...)
                    recordCall(state, name, args);

                    // into() populates the caller's collection with the
                    // scripted page — the scan contract relies on this
                    if ("into".equals(name) && args != null && args.length == 1 &&
                        args[0] instanceof Collection) {
                        Collection<Document> target = (Collection<Document>) args[0];
                        target.addAll(state.findResults);
                        return args[0];
                    }

                    if ("first".equals(name))
                        return state.firstDocument();

                    // iterator()/cursor() yield the scripted documents;
                    // the return type decides between the plain Iterator
                    // bridge and the MongoCursor view of the same data
                    if ("iterator".equals(name) || "cursor".equals(name)) {
                        if (MongoCursor.class.isAssignableFrom(method.getReturnType()))
                            return proxyMongoCursor(state);

                        return state.documentsSnapshot().iterator();
                    }

                    // fluent FindIterable methods (filter/sort/limit/...)
                    // keep the proxy so chained calls still work
                    if (method.getReturnType().isInstance(proxy))
                        return proxy;

                    return defaultValue(method.getReturnType());
                }
            };

            return (FindIterable<Document>) Proxy.newProxyInstance(
                RepositoryTestFakes.class.getClassLoader(),
                new Class<?>[] {FindIterable.class},
                iterableHandler
            );
        }
        catch (Exception e) {
            throw new IllegalStateException("Failed to build the fake find iterable.", e);
        }
    }

    @SuppressWarnings("unchecked")
    private static MongoCursor<Document> proxyMongoCursor(
        FakeCollectionState state
    ) {
        try {
            final List<Document> documents = state.documentsSnapshot();
            final AtomicInteger position = new AtomicInteger(0);

            InvocationHandler cursorHandler = new InvocationHandler() {
                @Override
                public Object invoke(
                    Object proxy,
                    Method method,
                    Object[] args
                ) {
                    String name = method.getName();

                    if ("hasNext".equals(name))
                        return position.get() < documents.size();

                    if ("next".equals(name)) {
                        if (position.get() >= documents.size())
                            throw new NoSuchElementException();

                        return documents.get(position.getAndIncrement());
                    }

                    if ("tryNext".equals(name)) {
                        if (position.get() >= documents.size())
                            return null;

                        return documents.get(position.getAndIncrement());
                    }

                    if ("available".equals(name))
                        return documents.size() - position.get();

                    // close/remove/cursor metadata need no document data
                    if (method.getReturnType().isInstance(proxy))
                        return proxy;

                    return defaultValue(method.getReturnType());
                }
            };

            return (MongoCursor<Document>) Proxy.newProxyInstance(
                RepositoryTestFakes.class.getClassLoader(),
                new Class<?>[] {MongoCursor.class},
                cursorHandler
            );
        }
        catch (Exception e) {
            throw new IllegalStateException("Failed to build the fake mongo cursor.", e);
        }
    }

    // OTHER — recording helpers
    private static void recordCall(
        FakeCollectionState state,
        String name,
        Object[] args
    ) {
        state.findCalls.add(new RecordedFindCall(state.collectionName, name, singleArgument(args)));
    }

    private static Object singleArgument(
        Object[] args
    ) {
        if (args == null || args.length == 0)
            return null;

        if (args.length == 1)
            return args[0];

        return args;
    }

    private static void recordIndexSpecs(
        FakeCollectionState state,
        Object[] args
    ) {
        Bson indexKeys = null;
        IndexOptions indexOptions = null;

        if (args != null) {
            for (int i = 0; i < args.length; i++) {
                if (args[i] instanceof Bson)
                    indexKeys = (Bson) args[i];
                else if (args[i] instanceof IndexOptions)
                    indexOptions = (IndexOptions) args[i];
            }
        }

        state.indexSpecs.add(new RecordedIndexSpec(
            state.dataBaseName, state.collectionName, indexKeys, indexOptions));
    }

    private static int recordIndexModels(
        FakeCollectionState state,
        Object[] args
    ) {
        int recorded = 0;

        if (args == null)
            return recorded;

        for (int i = 0; i < args.length; i++) {
            if (!(args[i] instanceof List))
                continue;

            List<?> models = (List<?>) args[i];

            for (int j = 0; j < models.size(); j++) {
                if (!(models.get(j) instanceof IndexModel))
                    continue;

                IndexModel model = (IndexModel) models.get(j);
                state.indexSpecs.add(new RecordedIndexSpec(
                    state.dataBaseName, state.collectionName,
                    model.getKeys(), model.getOptions()));
                recorded++;
            }
        }

        return recorded;
    }

    private static Object defaultValue(
        Class<?> type
    ) {
        if (!type.isPrimitive())
            return null;

        if (type == boolean.class)
            return Boolean.FALSE;

        if (type == char.class)
            return Character.valueOf('\0');

        if (type == byte.class)
            return Byte.valueOf((byte) 0);

        if (type == short.class)
            return Short.valueOf((short) 0);

        if (type == int.class)
            return Integer.valueOf(0);

        if (type == long.class)
            return Long.valueOf(0L);

        if (type == float.class)
            return Float.valueOf(0.0f);

        if (type == double.class)
            return Double.valueOf(0.0d);

        return null;
    }

    // OTHER — per-proxy scripted state
    // shared by one MongoCollection proxy and every FindIterable /
    // MongoCursor it yields; the recording lists are the factory-level
    // synchronized lists so concurrent scans record safely
    private static final class FakeCollectionState {

        private final Document findResult;
        private final List<Document> findResults;
        private final List<RecordedFindCall> findCalls;
        private final List<RecordedIndexSpec> indexSpecs;
        private final String dataBaseName;
        private final String collectionName;
        private final String createdIndexName;
        private final RuntimeException indexCreationFailure;
        private final Long countDocumentsResult;

        private FakeCollectionState(
            Document findResult
        ) {
            this(findResult, new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
                null, null, "fake-created-index", null, null);
        }

        private FakeCollectionState(
            Document findResult,
            List<Document> findResults,
            List<RecordedFindCall> findCalls,
            List<RecordedIndexSpec> indexSpecs,
            String dataBaseName,
            String collectionName,
            String createdIndexName,
            RuntimeException indexCreationFailure,
            Long countDocumentsResult
        ) {
            this.findResult = findResult;
            this.findResults = findResults;
            this.findCalls = findCalls;
            this.indexSpecs = indexSpecs;
            this.dataBaseName = dataBaseName;
            this.collectionName = collectionName;
            this.createdIndexName = createdIndexName;
            this.indexCreationFailure = indexCreationFailure;
            this.countDocumentsResult = countDocumentsResult;
        }

        private Document firstDocument(
        ) {
            if (!this.findResults.isEmpty())
                return this.findResults.get(0);

            return this.findResult;
        }

        private List<Document> documentsSnapshot(
        ) {
            List<Document> snapshot = new ArrayList<>();

            if (!this.findResults.isEmpty())
                snapshot.addAll(this.findResults);
            else if (this.findResult != null)
                snapshot.add(this.findResult);

            return snapshot;
        }
    }

    // OTHER — recorded invocations
    // one entry per find()/fluent/terminal call on a fake collection or
    // its iterables; argument holds the single call argument, the raw
    // Object[] for multi-arg calls, or null for no-arg calls.
    // getArgumentJson() serializes Bson arguments (filter/sort/
    // projection) to extended JSON for assertions and returns null for
    // non-Bson arguments
    public static final class RecordedFindCall {

        private final String collectionName;
        private final String method;
        private final Object argument;

        private RecordedFindCall(
            String collectionName,
            String method,
            Object argument
        ) {
            this.collectionName = collectionName;
            this.method = method;
            this.argument = argument;
        }

        // GETTERS & SETTERS
        public String getCollectionName() {
            return this.collectionName;
        }

        public String getMethod() {
            return this.method;
        }

        public Object getArgument() {
            return this.argument;
        }

        public String getArgumentJson() {
            if (!(this.argument instanceof Bson))
                return null;

            return ((Bson) this.argument).toBsonDocument(
                Document.class, MongoClientSettings.getDefaultCodecRegistry()).toJson();
        }
    }

    // OTHER — recorded index spec
    // one entry per createIndex/createIndexes model; indexKeys and
    // indexOptions are the raw driver objects — getIndexKeysJson()
    // serializes the keys to extended JSON for assertions
    public static final class RecordedIndexSpec {

        private final String dataBaseName;
        private final String collectionName;
        private final Bson indexKeys;
        private final IndexOptions indexOptions;

        private RecordedIndexSpec(
            String dataBaseName,
            String collectionName,
            Bson indexKeys,
            IndexOptions indexOptions
        ) {
            this.dataBaseName = dataBaseName;
            this.collectionName = collectionName;
            this.indexKeys = indexKeys;
            this.indexOptions = indexOptions;
        }

        // GETTERS & SETTERS
        public String getDataBaseName() {
            return this.dataBaseName;
        }

        public String getCollectionName() {
            return this.collectionName;
        }

        public Bson getIndexKeys() {
            return this.indexKeys;
        }

        public IndexOptions getIndexOptions() {
            return this.indexOptions;
        }

        public String getIndexKeysJson() {
            if (this.indexKeys == null)
                return null;

            return this.indexKeys.toBsonDocument(
                Document.class, MongoClientSettings.getDefaultCodecRegistry()).toJson();
        }
    }

    // OTHER — recording factory
    // non-final by design: the lazy-resolution tests subclass the real
    // MongoCollectionFactory and override getCollection to observe the
    // per-call (dataBase, collection) resolution without a MongoClient
    public static class RecordingCollectionFactory extends MongoDBSetter.MongoCollectionFactory {

        private final List<String> calls = Collections.synchronizedList(new ArrayList<>());
        private final List<RecordedFindCall> findCalls = Collections.synchronizedList(new ArrayList<>());
        private final List<RecordedIndexSpec> indexSpecs = Collections.synchronizedList(new ArrayList<>());
        private ProcessingResult<MongoCollection<Document>> scriptedResult;
        private ProcessingResult<GridFSBucket> scriptedGridFSBucketResult;
        private ProcessingResult<Boolean> scriptedCreateCollectionResult;
        private final List<IndexModel> createdIndexModels = Collections.synchronizedList(new ArrayList<>());
        private Document findResult;
        private List<Document> findResults = new ArrayList<>();
        private RuntimeException indexCreationFailure;
        private String createdIndexName = "fake-created-index";
        private Long countDocumentsResult;

        public RecordingCollectionFactory(

        ) {
            super(null);
        }

        @Override
        public ProcessingResult<MongoCollection<Document>> getCollection(
            String dataBaseName,
            String collectionName
        ) {
            this.calls.add(dataBaseName + "." + collectionName);

            if (this.scriptedResult != null)
                return this.scriptedResult;

            FakeCollectionState state = new FakeCollectionState(
                this.findResult,
                this.findResults,
                this.findCalls,
                this.indexSpecs,
                dataBaseName,
                collectionName,
                this.createdIndexName,
                this.indexCreationFailure,
                this.countDocumentsResult);

            return ProcessingResult.successWithoutOutput(LogStatus.INFO,
                "Fake collection [" + collectionName + "] was retrieved.",
                RepositoryTestFakes.proxyCollection(state));
        }

        // GETTERS & SETTERS
        public List<String> getCalls() {
            return new ArrayList<>(this.calls);
        }

        public List<RecordedFindCall> getFindCalls() {
            return new ArrayList<>(this.findCalls);
        }

        public List<RecordedIndexSpec> getIndexSpecs() {
            return new ArrayList<>(this.indexSpecs);
        }

        public void setScriptedResult(
            ProcessingResult<MongoCollection<Document>> scriptedResult
        ) {
            this.scriptedResult = scriptedResult;
        }

        public void setFindResult(
            Document findResult
        ) {
            this.findResult = findResult;
        }

        // scripts the List<Document> page that into()/iterator()/cursor()
        // yield and first() returns the head of; takes precedence over
        // the single-document findResult when non-empty
        public void setFindResults(
            List<Document> findResults
        ) {
            this.findResults = findResults == null
                ? new ArrayList<>()
                : new ArrayList<>(findResults);
        }

        // scripts a RuntimeException that every createIndex/createIndexes
        // call throws AFTER the attempt is recorded — the ip-07
        // failure-never-cached test clears it to prove the retry
        public void setIndexCreationFailure(
            RuntimeException indexCreationFailure
        ) {
            this.indexCreationFailure = indexCreationFailure;
        }

        public void setCreatedIndexName(
            String createdIndexName
        ) {
            this.createdIndexName = createdIndexName;
        }

        // scripts the long returned by every countDocuments call on the
        // resolved collection proxies; null (the default) makes the fake
        // report the scripted document-page size instead
        public void setCountDocumentsResult(
            Long countDocumentsResult
        ) {
            this.countDocumentsResult = countDocumentsResult;
        }

        // binary (GridFS) resolution override: scripts the bucket a
        // getGridFSBucket call returns — pass BinaryTestFakes.inMemoryBucket()
        // for a stateful round-trip fake or an error result for the
        // degraded/unavailable paths; the call is still recorded under
        // the "gridfs:" prefix so tests can assert reachability
        @Override
        public ProcessingResult<GridFSBucket> getGridFSBucket(
            String dataBaseName,
            String collectionName
        ) {
            this.calls.add("gridfs:" + dataBaseName + "." + collectionName);

            if (this.scriptedGridFSBucketResult != null)
                return this.scriptedGridFSBucketResult;

            return ProcessingResult.error(LogStatus.ERROR,
                "No GridFS bucket was scripted for [" + collectionName + "] in database [" + dataBaseName + "].");
        }

        public void setGridFSBucket(
            GridFSBucket gridFSBucket
        ) {
            this.scriptedGridFSBucketResult = gridFSBucket == null
                ? null
                : ProcessingResult.successWithoutOutput(LogStatus.INFO,
                    "Fake GridFS bucket was retrieved.", gridFSBucket);
        }

        public void setGridFSBucketResult(
            ProcessingResult<GridFSBucket> scriptedGridFSBucketResult
        ) {
            this.scriptedGridFSBucketResult = scriptedGridFSBucketResult;
        }

        // collection provisioning override: scripts the result of
        // MongoCollectionFactory.createCollection and records every
        // IndexModel the repository resolved from the index spec —
        // the call is recorded under the "create:" prefix in calls so
        // tests can assert reachability and idempotent re-create counts
        @Override
        public ProcessingResult<Boolean> createCollection(
            String dataBaseName,
            String collectionName,
            List<IndexModel> indexModels
        ) {
            this.calls.add("create:" + dataBaseName + "." + collectionName);

            if (indexModels != null)
                this.createdIndexModels.addAll(indexModels);

            if (this.scriptedCreateCollectionResult != null)
                return this.scriptedCreateCollectionResult;

            return ProcessingResult.successWithoutOutput(LogStatus.INFO,
                "Fake collection [" + collectionName + "] was ensured.", true);
        }

        public void setCreateCollectionResult(
            ProcessingResult<Boolean> scriptedCreateCollectionResult
        ) {
            this.scriptedCreateCollectionResult = scriptedCreateCollectionResult;
        }

        // flattened view of every IndexModel passed to createCollection
        // across all calls, in call order
        public List<IndexModel> getCreatedIndexModels() {
            return new ArrayList<>(this.createdIndexModels);
        }

        // clears the find()/index recordings only — the getCollection
        // call log and the scripted results stay, so a test can assert
        // per-scenario query shapes on a reused factory
        public void clearRecordings(
        ) {
            this.findCalls.clear();
            this.indexSpecs.clear();
        }
    }

    // OTHER — MongoDBModule state snapshot/publish helpers
    // the published state IS the snapshot: MongoDBModuleState is
    // immutable, so capturing state() and publishing it back restores
    // the exact pre-test configuration atomically
    public static MongoDBModuleState captureMongoDBModuleState(
    ) {
        return MongoDBModule.state();
    }

    public static void restoreMongoDBModuleState(
        MongoDBModuleState state
    ) {
        MongoDBModule.publish(state);
    }

    // publishes a fully-specified module state in one call — the test
    // equivalent of MongoDBModule_EnvLoader's assemble-then-publish:
    // every field explicit, no partial writes
    public static void publishMongoDBModuleState(
        Boolean mongoDbUse,
        String mongoDbHost,
        Integer mongoDbPort,
        Boolean mongoDbAuth,
        String infrastructureDataBaseName,
        String servicesCollectionName,
        String configsCollectionName,
        String servicesReportsCollectionName,
        String tokensCollectionName,
        boolean wereLoaded
    ) {
        MongoDBModule.publish(new MongoDBModuleState(new MongoDBConfig(
            mongoDbUse,
            mongoDbHost,
            mongoDbPort,
            mongoDbAuth,
            infrastructureDataBaseName,
            servicesCollectionName,
            configsCollectionName,
            servicesReportsCollectionName,
            tokensCollectionName
        ), wereLoaded));
    }
}
