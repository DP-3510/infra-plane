package io.github.dp3510.infra_plane.repositories;
// java
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
// mvn
import com.mongodb.DuplicateKeyException;
import com.mongodb.MongoClientSettings;
import com.mongodb.ServerAddress;
import com.mongodb.WriteConcernResult;
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoCursor;
import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.ReplaceOptions;
import com.mongodb.client.model.ReturnDocument;
import com.mongodb.client.result.DeleteResult;
import com.mongodb.client.result.UpdateResult;
import org.bson.BsonDocument;
import org.bson.BsonInt32;
import org.bson.BsonString;
import org.bson.BsonValue;
import org.bson.Document;
import org.bson.conversions.Bson;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own

// stateful in-memory MongoCollection<Document> fake for the universal
// atomic-write tests (ip-04): documents live in a ConcurrentHashMap keyed
// by string _id; findOneAndUpdate applies $inc through map.compute so the
// update is atomic per key exactly like the server-side document lock —
// N concurrent increments can never lose an update; replaceOne honours
// the upsert option (replace when present, insert when absent + upsert,
// no-op when absent without upsert). Every findOneAndUpdate/replaceOne/
// find/insertOne call is recorded with its raw arguments so tests can
// assert the exact query/update/options shape (upsert flag,
// ReturnDocument.AFTER, $inc payload). Built on java.lang.reflect.Proxy
// like RepositoryTestFakes/BinaryTestFakes — no live MongoDB required
public final class WriteTestFakes {

    // CONSTRUCTORS
    private WriteTestFakes(

    ) {
    }

    // OTHER — fake factory
    public static InMemoryCollection inMemoryCollection(
    ) {
        return new InMemoryCollection();
    }

    // OTHER — scripted factory result
    // wraps the fake collection in the ProcessingResult shape
    // RecordingCollectionFactory.setScriptedResult expects
    public static ProcessingResult<MongoCollection<Document>> collectionResult(
        InMemoryCollection state
    ) {
        return ProcessingResult.successWithoutOutput(LogStatus.INFO,
            "Fake in-memory collection was retrieved.", state.collectionProxy());
    }

    // OTHER — in-memory store + recording
    public static final class InMemoryCollection {

        private final Map<String, Document> documents = new ConcurrentHashMap<>();
        private final List<RecordedWriteCall> calls = new CopyOnWriteArrayList<>();
        // st-14 ordering-test seams: scriptedFailures maps a write method
        // name ("insertOne"/"replaceOne"/"deleteOne"/"deleteMany"/
        // "findOneAndUpdate") to a RuntimeException thrown ONCE on the
        // next call of that name — after the call is recorded, before the
        // write is applied — so tests can simulate a Mongo failure
        // mid-operation; writeHook is invoked with the method name at the
        // same point so a test can observe cache state exactly when the
        // write executes (evict-before-write ordering proof). The seam is
        // intentionally generic: findOneAndUpdate is gated too because the
        // universal repositories share this fake — hooks filter by method
        // name and a null hook/empty failure map makes gateWrite a no-op
        private final Map<String, RuntimeException> scriptedFailures = new ConcurrentHashMap<>();
        private volatile Consumer<String> writeHook;

        @SuppressWarnings("unchecked")
        private MongoCollection<Document> collectionProxy(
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

                        if ("findOneAndUpdate".equals(name)) {
                            recordCall(name, args);
                            thisState().gateWrite(name);
                            return applyFindOneAndUpdate(args);
                        }

                        if ("replaceOne".equals(name)) {
                            recordCall(name, args);
                            thisState().gateWrite(name);
                            return applyReplaceOne(args);
                        }

                        if ("insertOne".equals(name)) {
                            recordCall(name, args);
                            thisState().gateWrite(name);
                            if (args != null && args.length > 0 && args[0] instanceof Document) {
                                Document document = (Document) args[0];
                                String id = document.getString("_id");
                                if (id != null) {
                                    // the unique _id index is the real
                                    // guard: a second insert of the same
                                    // id fails with a duplicate-key error
                                    // exactly like the server, so the
                                    // entity repositories' WARNING
                                    // mapping can be tested honestly
                                    if (thisState().documents.containsKey(id))
                                        throw duplicateKeyException(id);

                                    thisState().documents.put(id, new Document(document));
                                }
                            }
                            return null;
                        }

                        if ("deleteOne".equals(name) || "deleteMany".equals(name)) {
                            recordCall(name, args);
                            thisState().gateWrite(name);
                            return applyDelete(name, args);
                        }

                        if ("find".equals(name)) {
                            recordCall(name, args);
                            return proxyFindIterable(args);
                        }

                        // self-returning fluent methods keep the proxy
                        if (method.getReturnType().isInstance(proxy))
                            return proxy;

                        return defaultValue(method.getReturnType());
                    }

                    private InMemoryCollection thisState(
                    ) {
                        return InMemoryCollection.this;
                    }
                };

                return (MongoCollection<Document>) Proxy.newProxyInstance(
                    WriteTestFakes.class.getClassLoader(),
                    new Class<?>[] {MongoCollection.class},
                    handler
                );
            }
            catch (Exception e) {
                throw new IllegalStateException("Failed to build the fake in-memory collection.", e);
            }
        }

        // applies the pinned update shape {"$inc": {<field>: <delta>}} —
        // the only update operator the repository issues — atomically per
        // key through ConcurrentHashMap.compute; returns the AFTER (or
        // BEFORE when the options say so) document like the driver would
        private Document applyFindOneAndUpdate(
            Object[] args
        ) {
            String id = filterId(args != null && args.length > 0 ? args[0] : null);
            Document increments = incUpdates(args != null && args.length > 1 ? args[1] : null);
            boolean upsert = updateOptionsUpsert(args != null && args.length > 2 ? args[2] : null);
            boolean returnBefore = updateOptionsReturnBefore(args != null && args.length > 2 ? args[2] : null);

            final Document[] beforeHolder = new Document[1];
            final Document[] afterHolder = new Document[1];

            this.documents.compute(id, (key, existing) -> {
                // absent + no upsert -> compute returns null and nothing
                // is inserted, matching findOneAndUpdate semantics
                if (existing == null && !upsert)
                    return null;

                Document before = existing == null ? null : new Document(existing);
                beforeHolder[0] = before;

                Document target = existing == null
                    ? new Document("_id", id)
                    : new Document(existing);

                applyIncrements(target, increments);
                afterHolder[0] = target;

                return target;
            });

            if (afterHolder[0] == null)
                return null;

            return returnBefore ? beforeHolder[0] : afterHolder[0];
        }

        // replaceOne semantics: existing -> whole-document replace;
        // absent + upsert -> insert the replacement; absent without
        // upsert -> no-op (the replacement _id must equal the filter id,
        // which the repository already guarantees). Returns the honest
        // acknowledged UpdateResult — matchedCount is 1 only when a
        // document actually matched the filter, so repositories can
        // detect the 0-match race instead of reporting false success
        private UpdateResult applyReplaceOne(
            Object[] args
        ) {
            String id = filterId(args != null && args.length > 0 ? args[0] : null);
            Document replacement = args != null && args.length > 1 && args[1] instanceof Document
                ? new Document((Document) args[1])
                : new Document();
            boolean upsert = replaceOptionsUpsert(args != null && args.length > 2 ? args[2] : null);

            final boolean[] existedHolder = new boolean[1];
            final boolean[] upsertedHolder = new boolean[1];
            final Document[] beforeHolder = new Document[1];

            this.documents.compute(id, (key, existing) -> {
                if (existing != null) {
                    existedHolder[0] = true;
                    beforeHolder[0] = new Document(existing);
                    return replacement;
                }

                if (upsert) {
                    upsertedHolder[0] = true;
                    return replacement;
                }

                return existing;
            });

            long matched = existedHolder[0] ? 1 : 0;
            long modified = existedHolder[0] && !beforeHolder[0].equals(replacement) ? 1 : 0;
            BsonValue upsertedId = upsertedHolder[0] && id != null ? new BsonString(id) : null;

            return UpdateResult.acknowledged(matched, modified, upsertedId);
        }

        // deleteOne/deleteMany return the honest acknowledged
        // DeleteResult — deletedCount reflects the documents actually
        // removed, so repositories can detect the 0-match race instead
        // of reporting false success
        private DeleteResult applyDelete(
            String name,
            Object[] args
        ) {
            if (args == null || args.length == 0 || !(args[0] instanceof Bson))
                return DeleteResult.acknowledged(0);

            if ("deleteOne".equals(name)) {
                String id = filterId(args[0]);
                long deleted = id != null && this.documents.remove(id) != null ? 1 : 0;
                return DeleteResult.acknowledged(deleted);
            }

            // deleteMany: only the in("_id", ids) shape the repository
            // issues is decoded; anything else is a no-op on the fake
            BsonDocument filterDocument = toBsonDocument((Bson) args[0]);
            if (filterDocument == null) return DeleteResult.acknowledged(0);

            BsonValue inClause = filterDocument.get("_id");
            if (inClause == null || !inClause.isDocument()) return DeleteResult.acknowledged(0);

            BsonDocument inDocument = inClause.asDocument();
            BsonValue values = inDocument.get("$in");
            if (values == null || !values.isArray()) return DeleteResult.acknowledged(0);

            long deleted = 0;
            for (BsonValue value : values.asArray().getValues()) {
                if (value.isString() && this.documents.remove(value.asString().getValue()) != null)
                    deleted++;
            }

            return DeleteResult.acknowledged(deleted);
        }

        // scripts the driver error insertOne throws when the unique _id
        // index rejects a second document — same exception type the real
        // driver raises for E11000
        private static DuplicateKeyException duplicateKeyException(
            String id
        ) {
            BsonDocument response = new BsonDocument()
                .append("errmsg", new BsonString("E11000 duplicate key error collection: fake." + id))
                .append("code", new BsonInt32(11000))
                .append("codeName", new BsonString("DuplicateKey"));

            return new DuplicateKeyException(response,
                new ServerAddress("localhost", 27017),
                WriteConcernResult.acknowledged(1, false, null));
        }

        // find() yields the documents matching an eq("_id", id) or an
        // in("_id", ids) filter (st-15a fetchByIds) — or every document
        // when the filter carries no _id clause — so tests can verify
        // stored state through repository.fetchById/fetchByIds too
        @SuppressWarnings("unchecked")
        private FindIterable<Document> proxyFindIterable(
            Object[] args
        ) {
            final Set<String> idFilter = args != null && args.length > 0 && args[0] instanceof Bson
                ? filterIds((Bson) args[0])
                : null;
            final boolean hasIdFilter = args != null && args.length > 0 && args[0] instanceof Bson;

            List<Document> snapshot = new ArrayList<>();
            for (Document document : this.documents.values()) {
                if (!hasIdFilter || (idFilter != null && idFilter.contains(document.getString("_id"))))
                    snapshot.add(document);
            }

            try {
                InvocationHandler iterableHandler = new InvocationHandler() {
                    @Override
                    public Object invoke(
                        Object proxy,
                        Method method,
                        Object[] methodArgs
                    ) {
                        String name = method.getName();

                        if ("into".equals(name) && methodArgs != null && methodArgs.length == 1 &&
                            methodArgs[0] instanceof Collection) {
                            Collection<Document> target = (Collection<Document>) methodArgs[0];
                            target.addAll(snapshot);
                            return methodArgs[0];
                        }

                        if ("first".equals(name))
                            return snapshot.isEmpty() ? null : snapshot.get(0);

                        if ("iterator".equals(name) || "cursor".equals(name)) {
                            if (com.mongodb.client.MongoCursor.class.isAssignableFrom(method.getReturnType()))
                                return proxyMongoCursor(snapshot);
                            return snapshot.iterator();
                        }

                        if (method.getReturnType().isInstance(proxy))
                            return proxy;

                        return defaultValue(method.getReturnType());
                    }
                };

                return (FindIterable<Document>) Proxy.newProxyInstance(
                    WriteTestFakes.class.getClassLoader(),
                    new Class<?>[] {FindIterable.class},
                    iterableHandler
                );
            }
            catch (Exception e) {
                throw new IllegalStateException("Failed to build the fake find iterable.", e);
            }
        }

        @SuppressWarnings("unchecked")
        private MongoCursor<Document> proxyMongoCursor(
            List<Document> documents
        ) {
            try {
                final java.util.concurrent.atomic.AtomicInteger position =
                    new java.util.concurrent.atomic.AtomicInteger(0);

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
                                throw new java.util.NoSuchElementException();
                            return documents.get(position.getAndIncrement());
                        }

                        if ("tryNext".equals(name))
                            return position.get() >= documents.size() ? null : documents.get(position.getAndIncrement());

                        if ("available".equals(name))
                            return documents.size() - position.get();

                        if (method.getReturnType().isInstance(proxy))
                            return proxy;

                        return defaultValue(method.getReturnType());
                    }
                };

                return (MongoCursor<Document>) Proxy.newProxyInstance(
                    WriteTestFakes.class.getClassLoader(),
                    new Class<?>[] {MongoCursor.class},
                    cursorHandler
                );
            }
            catch (Exception e) {
                throw new IllegalStateException("Failed to build the fake mongo cursor.", e);
            }
        }

        // OTHER — argument decoding helpers
        // extracts the _id equality value from an eq("_id", id) filter
        // Bson; returns null when the filter is absent or carries no
        // top-level _id clause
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

        // find-path counterpart of filterId: extracts the matched _id
        // set from an eq("_id", id) or in("_id", [...]) filter Bson;
        // returns null when the filter is absent or carries no
        // top-level _id clause (find then yields every document)
        private Set<String> filterIds(
            Bson filter
        ) {
            BsonDocument filterDocument = toBsonDocument(filter);
            if (filterDocument == null) return null;

            BsonValue idValue = filterDocument.get("_id");
            if (idValue == null) return null;

            // eq("_id", id) -> singleton set
            if (idValue instanceof BsonString)
                return Set.of(((BsonString) idValue).getValue());

            // in("_id", ids) -> {"_id": {"$in": [...]}}
            if (idValue.isDocument()) {
                BsonValue inClause = idValue.asDocument().get("$in");
                if (inClause != null && inClause.isArray()) {
                    Set<String> ids = new HashSet<>();
                    for (BsonValue value : inClause.asArray().getValues()) {
                        if (value.isString())
                            ids.add(value.asString().getValue());
                    }
                    return ids;
                }
            }

            return null;
        }

        // decodes the update Bson into a {"$inc": {<field>: <Number>}}
        // map; unsupported operators are ignored (the repository only
        // ever issues $inc)
        private Document incUpdates(
            Object update
        ) {
            Document increments = new Document();
            if (!(update instanceof Bson)) return increments;

            BsonDocument updateDocument = toBsonDocument((Bson) update);
            if (updateDocument == null) return increments;

            BsonValue incClause = updateDocument.get("$inc");
            if (incClause == null || !incClause.isDocument()) return increments;

            for (Map.Entry<String, BsonValue> entry : incClause.asDocument().entrySet()) {
                BsonValue value = entry.getValue();
                if (value != null && value.isNumber())
                    increments.put(entry.getKey(), value.asNumber().longValue());
            }

            return increments;
        }

        // applies each $inc entry to the target document, creating
        // dotted-path sub-documents like MongoDB does
        private void applyIncrements(
            Document target,
            Document increments
        ) {
            for (String field : increments.keySet()) {
                long delta = ((Number) increments.get(field)).longValue();
                String[] path = field.split("\\.");

                Document current = target;
                for (int i = 0; i < path.length - 1; i++) {
                    Object next = current.get(path[i]);
                    if (!(next instanceof Document)) {
                        Document created = new Document();
                        current.put(path[i], created);
                        current = created;
                    }
                    else {
                        current = (Document) next;
                    }
                }

                String leaf = path[path.length - 1];
                Object existing = current.get(leaf);
                long base = existing instanceof Number ? ((Number) existing).longValue() : 0L;
                current.put(leaf, base + delta);
            }
        }

        private boolean updateOptionsUpsert(
            Object options
        ) {
            return options instanceof FindOneAndUpdateOptions &&
                ((FindOneAndUpdateOptions) options).isUpsert();
        }

        private boolean updateOptionsReturnBefore(
            Object options
        ) {
            return options instanceof FindOneAndUpdateOptions &&
                ((FindOneAndUpdateOptions) options).getReturnDocument() == ReturnDocument.BEFORE;
        }

        private boolean replaceOptionsUpsert(
            Object options
        ) {
            return options instanceof ReplaceOptions && ((ReplaceOptions) options).isUpsert();
        }

        private BsonDocument toBsonDocument(
            Bson bson
        ) {
            try {
                return bson.toBsonDocument(Document.class, MongoClientSettings.getDefaultCodecRegistry());
            }
            catch (Exception e) {
                return null;
            }
        }

        // write-path gate shared by every mutating collection call:
        // consumes a scripted one-shot failure first (the write never
        // reaches the store), then fires the observation hook so tests
        // can assert pre-write state — e.g. that the Saved* cache was
        // already evicted when the Mongo op executes
        private void gateWrite(
            String name
        ) {
            RuntimeException failure = this.scriptedFailures.remove(name);
            if (failure != null)
                throw failure;

            Consumer<String> hook = this.writeHook;
            if (hook != null)
                hook.accept(name);
        }

        private void recordCall(
            String name,
            Object[] args
        ) {
            this.calls.add(new RecordedWriteCall(name, args == null ? new Object[0] : args.clone()));
        }

        // GETTERS & SETTERS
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

        public List<RecordedWriteCall> getCalls(
        ) {
            return new ArrayList<>(this.calls);
        }

        public long countCalls(
            String method
        ) {
            return this.calls.stream().filter(call -> call.getMethod().equals(method)).count();
        }

        // scripts a RuntimeException thrown once on the next call of
        // methodName — pass null to disarm; the call is still recorded
        // so tests can assert the write was attempted
        public void failNextWrite(
            String methodName,
            RuntimeException failure
        ) {
            if (failure == null)
                this.scriptedFailures.remove(methodName);
            else
                this.scriptedFailures.put(methodName, failure);
        }

        // installs (or clears with null) a Consumer<String> invoked with
        // the write method name at the moment the write would execute —
        // after any scripted failure, before the store is touched
        public void setWriteHook(
            Consumer<String> hook
        ) {
            this.writeHook = hook;
        }
    }

    // OTHER — recorded invocation
    // one entry per recorded collection call; getArguments() returns the
    // raw driver arguments (filter Bson, update Bson, options object)
    public static final class RecordedWriteCall {

        private final String method;
        private final Object[] arguments;

        private RecordedWriteCall(
            String method,
            Object[] arguments
        ) {
            this.method = method;
            this.arguments = arguments;
        }

        // GETTERS & SETTERS
        public String getMethod() {
            return this.method;
        }

        public Object[] getArguments() {
            return this.arguments.clone();
        }
    }

    // OTHER — shared helpers
    private static Object defaultValue(
        Class<?> type
    ) {
        if (!type.isPrimitive())
            return null;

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
}
