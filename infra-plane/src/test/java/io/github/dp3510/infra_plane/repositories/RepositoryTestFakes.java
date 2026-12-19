package io.github.dp3510.infra_plane.repositories;
// java
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
// mvn
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import org.bson.Document;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.setters.MongoDBSetter;

// shared fakes for the lazy-collection-resolution tests: a
// MongoCollectionFactory subclass that records the (dataBase,
// collection) pair of every getCollection call and returns a scripted
// result (default: success carrying a proxy MongoCollection whose find
// yields a canned document), plus java.lang.reflect.Proxy-based
// MongoCollection/FindIterable stand-ins so repository success paths
// run without a live MongoDB. Also the MongoDBModule statics
// snapshot/restore pair — the statics are plain public fields outside
// the ModuleManager registry, so every test class touching them must
// restore them itself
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
        try {
            InvocationHandler collectionHandler = new InvocationHandler() {
                @Override
                public Object invoke(
                    Object proxy,
                    Method method,
                    Object[] args
                ) {
                    String name = method.getName();

                    if ("find".equals(name))
                        return proxyFindIterable(findResult);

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
        Document findResult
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

                    if ("first".equals(name))
                        return findResult;

                    if ("into".equals(name) && args != null && args.length == 1)
                        return args[0];

                    if ("iterator".equals(name))
                        return Collections.emptyIterator();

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

    // OTHER — recording factory
    // non-final by design: the lazy-resolution tests subclass the real
    // MongoCollectionFactory and override getCollection to observe the
    // per-call (dataBase, collection) resolution without a MongoClient
    public static class RecordingCollectionFactory extends MongoDBSetter.MongoCollectionFactory {

        private final List<String> calls = new ArrayList<>();
        private ProcessingResult<MongoCollection<Document>> scriptedResult;
        private Document findResult;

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

            return ProcessingResult.successWithoutOutput(LogStatus.INFO,
                "Fake collection [" + collectionName + "] was retrieved.",
                RepositoryTestFakes.proxyCollection(this.findResult));
        }

        // GETTERS & SETTERS
        public List<String> getCalls() {
            return this.calls;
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
    }

    // OTHER — MongoDBModule statics snapshot/restore
    public static MongoStaticsSnapshot captureMongoDBStatics(
    ) {
        MongoStaticsSnapshot snapshot = new MongoStaticsSnapshot();
        snapshot.mongoDbUse = MongoDBModule.MONGO_DB_USE;
        snapshot.mongoDbHost = MongoDBModule.MONGO_DB_HOST;
        snapshot.mongoDbPort = MongoDBModule.MONGO_DB_PORT;
        snapshot.mongoDbAuth = MongoDBModule.MONGO_DB_AUTH;
        snapshot.infrastructureDataBaseName = MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME;
        snapshot.servicesCollectionName = MongoDBModule.SERVICES_COLLECTION_NAME;
        snapshot.configsCollectionName = MongoDBModule.CONFIGS_COLLECTION_NAME;
        snapshot.servicesReportsCollectionName = MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME;
        snapshot.tokensCollectionName = MongoDBModule.TOKENS_COLLECTION_NAME;
        snapshot.wereLoaded = MongoDBModule.WERE_LOADED;
        return snapshot;
    }

    public static void restoreMongoDBStatics(
        MongoStaticsSnapshot snapshot
    ) {
        MongoDBModule.MONGO_DB_USE = snapshot.mongoDbUse;
        MongoDBModule.MONGO_DB_HOST = snapshot.mongoDbHost;
        MongoDBModule.MONGO_DB_PORT = snapshot.mongoDbPort;
        MongoDBModule.MONGO_DB_AUTH = snapshot.mongoDbAuth;
        MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME = snapshot.infrastructureDataBaseName;
        MongoDBModule.SERVICES_COLLECTION_NAME = snapshot.servicesCollectionName;
        MongoDBModule.CONFIGS_COLLECTION_NAME = snapshot.configsCollectionName;
        MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME = snapshot.servicesReportsCollectionName;
        MongoDBModule.TOKENS_COLLECTION_NAME = snapshot.tokensCollectionName;
        MongoDBModule.WERE_LOADED = snapshot.wereLoaded;
    }

    // nested snapshot record — plain fields, no lombok/records per style
    public static final class MongoStaticsSnapshot {

        private Boolean mongoDbUse;
        private String mongoDbHost;
        private Integer mongoDbPort;
        private Boolean mongoDbAuth;
        private String infrastructureDataBaseName;
        private String servicesCollectionName;
        private String configsCollectionName;
        private String servicesReportsCollectionName;
        private String tokensCollectionName;
        private boolean wereLoaded;
    }
}
