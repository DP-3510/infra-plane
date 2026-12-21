package io.github.dp3510.infra_plane.repositories;
// java
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
// mvn
import com.mongodb.MongoClientSettings;
import com.mongodb.client.gridfs.GridFSBucket;
import com.mongodb.client.gridfs.GridFSDownloadStream;
import com.mongodb.client.gridfs.GridFSFindIterable;
import com.mongodb.client.gridfs.GridFSUploadStream;
import com.mongodb.client.gridfs.model.GridFSFile;
import com.mongodb.client.gridfs.model.GridFSUploadOptions;
import org.bson.BsonDocument;
import org.bson.BsonObjectId;
import org.bson.BsonValue;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.bson.types.ObjectId;
// core
// own

// stateful in-memory GridFSBucket fake for the universal binary
// repository tests: files are stored as ObjectId -> StoredFile in a
// ConcurrentHashMap; find() decodes the eq("metadata.artifactId", id)
// filter the repository issues, openUploadStream buffers through a
// concrete GridFSUploadStream subclass and registers the file on
// close() (abort() discards it), openDownloadStream serves the stored
// bytes through a concrete GridFSDownloadStream subclass, delete()
// removes the file. No chunking is simulated — GridFS semantics that
// matter to the repository (id resolution, metadata, streaming
// direction, abort) are preserved; chunkSize is reported as the driver
// default. Built entirely on java.lang.reflect.Proxy for the two
// interfaces plus two small abstract-class subclasses — no live
// MongoDB required
public final class BinaryTestFakes {

    // CONSTRUCTORS
    private BinaryTestFakes(

    ) {
    }

    // OTHER — bucket factory
    public static GridFSBucket inMemoryBucket(
    ) {
        return new InMemoryGridFS().bucketProxy();
    }

    // OTHER — in-memory store + proxies
    private static final class InMemoryGridFS {

        private static final int FAKE_CHUNK_SIZE = 261120;

        private final Map<ObjectId, StoredFile> files = new ConcurrentHashMap<>();

        private GridFSBucket bucketProxy(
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

                        if ("getBucketName".equals(name)) return "fake_fs";
                        if ("getChunkSizeBytes".equals(name)) return FAKE_CHUNK_SIZE;

                        if ("find".equals(name))
                            return findIterable(filterArtifactId(args));

                        if ("openUploadStream".equals(name)) {
                            String filename = args != null && args.length > 0 && args[0] instanceof String
                                ? (String) args[0] : "unnamed";
                            GridFSUploadOptions options = args != null && args.length > 1 && args[args.length - 1] instanceof GridFSUploadOptions
                                ? (GridFSUploadOptions) args[args.length - 1] : null;
                            return new FakeGridFSUploadStream(InMemoryGridFS.this, filename, options);
                        }

                        if ("openDownloadStream".equals(name)) {
                            ObjectId id = toObjectId(args != null && args.length > 0 ? args[0] : null);
                            StoredFile file = id == null ? null : files.get(id);
                            if (file == null)
                                throw new IllegalStateException("No such GridFS file: " + id);
                            return new FakeGridFSDownloadStream(file.data);
                        }

                        if ("delete".equals(name)) {
                            ObjectId id = toObjectId(args != null && args.length > 0 ? args[0] : null);
                            if (id != null) files.remove(id);
                            return null;
                        }

                        if ("drop".equals(name)) {
                            files.clear();
                            return null;
                        }

                        return defaultValue(method.getReturnType());
                    }
                };

                return (GridFSBucket) Proxy.newProxyInstance(
                    BinaryTestFakes.class.getClassLoader(),
                    new Class<?>[] {GridFSBucket.class},
                    handler
                );
            }
            catch (Exception e) {
                throw new IllegalStateException("Failed to build the fake GridFS bucket.", e);
            }
        }

        private void register(
            ObjectId id,
            String filename,
            Document metadata,
            byte[] data
        ) {
            files.put(id, new StoredFile(filename, metadata, data, new Date()));
        }

        // decodes the artifactId out of the eq("metadata.artifactId", id)
        // filter the repository issues; returns null when the filter
        // carries no artifactId predicate (the fake then matches every
        // file, mirroring an unfiltered find)
        private String filterArtifactId(
            Object[] args
        ) {
            if (args == null || args.length == 0 || !(args[0] instanceof Bson))
                return null;

            try {
                BsonDocument filter = ((Bson) args[0]).toBsonDocument(
                    Document.class, MongoClientSettings.getDefaultCodecRegistry());
                BsonValue value = filter.get("metadata.artifactId");
                if (value == null || value.isNull()) return null;

                // eq() renders as the bare value or an explicit {"$eq": ...}
                if (value.isString()) return value.asString().getValue();
                if (value.isDocument()) {
                    BsonValue eqValue = value.asDocument().get("$eq");
                    if (eqValue != null && eqValue.isString())
                        return eqValue.asString().getValue();
                }
            }
            catch (Exception ignored) {
            }

            return null;
        }

        private List<GridFSFile> matchingFiles(
            String artifactId
        ) {
            List<GridFSFile> matches = new ArrayList<>();

            for (Map.Entry<ObjectId, StoredFile> entry : files.entrySet()) {
                StoredFile file = entry.getValue();
                String fileArtifactId = file.metadata == null ? null : file.metadata.getString("artifactId");

                if (artifactId == null || artifactId.equals(fileArtifactId))
                    matches.add(toGridFSFile(entry.getKey(), file));
            }

            return matches;
        }

        private GridFSFile toGridFSFile(
            ObjectId id,
            StoredFile file
        ) {
            return new GridFSFile(new BsonObjectId(id), file.filename, file.data.length,
                FAKE_CHUNK_SIZE, file.uploadDate, file.metadata);
        }

        private GridFSFindIterable findIterable(
            String artifactId
        ) {
            try {
                final List<GridFSFile> matches = matchingFiles(artifactId);

                InvocationHandler handler = new InvocationHandler() {
                    @Override
                    @SuppressWarnings("unchecked")
                    public Object invoke(
                        Object proxy,
                        Method method,
                        Object[] args
                    ) {
                        String name = method.getName();

                        if ("first".equals(name))
                            return matches.isEmpty() ? null : matches.get(0);

                        if ("iterator".equals(name))
                            return matches.iterator();

                        if ("into".equals(name) && args != null && args.length == 1 &&
                            args[0] instanceof Collection) {
                            Collection<GridFSFile> target = (Collection<GridFSFile>) args[0];
                            target.addAll(matches);
                            return args[0];
                        }

                        // fluent GridFSFindIterable/MongoIterable methods
                        // (filter/limit/skip/sort/batchSize/...) keep the
                        // proxy so chained calls still resolve
                        if (method.getReturnType().isInstance(proxy))
                            return proxy;

                        return defaultValue(method.getReturnType());
                    }
                };

                return (GridFSFindIterable) Proxy.newProxyInstance(
                    BinaryTestFakes.class.getClassLoader(),
                    new Class<?>[] {GridFSFindIterable.class},
                    handler
                );
            }
            catch (Exception e) {
                throw new IllegalStateException("Failed to build the fake GridFS find iterable.", e);
            }
        }

        private static ObjectId toObjectId(
            Object id
        ) {
            if (id instanceof ObjectId) return (ObjectId) id;
            if (id instanceof BsonObjectId) return ((BsonObjectId) id).getValue();
            if (id instanceof BsonValue && ((BsonValue) id).isObjectId()) return ((BsonValue) id).asObjectId().getValue();
            return null;
        }

        private static Object defaultValue(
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
    }

    // OTHER — stored file record
    private static final class StoredFile {

        private final String filename;
        private final Document metadata;
        private final byte[] data;
        private final Date uploadDate;

        private StoredFile(
            String filename,
            Document metadata,
            byte[] data,
            Date uploadDate
        ) {
            this.filename = filename;
            this.metadata = metadata;
            this.data = data;
            this.uploadDate = uploadDate;
        }
    }

    // OTHER — concrete GridFSUploadStream: buffers the streamed bytes
    // and registers the file on close(); abort() discards the buffer so
    // an over-cap upload leaves nothing behind (mirrors the real
    // driver's abort semantics for the repository contract)
    private static final class FakeGridFSUploadStream extends GridFSUploadStream {

        private final InMemoryGridFS store;
        private final String filename;
        private final Document metadata;
        private final ObjectId objectId = new ObjectId();
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        private boolean finished;

        private FakeGridFSUploadStream(
            InMemoryGridFS store,
            String filename,
            GridFSUploadOptions options
        ) {
            this.store = store;
            this.filename = filename;
            this.metadata = options != null ? options.getMetadata() : null;
        }

        @Override
        public ObjectId getObjectId() {
            return this.objectId;
        }

        @Override
        public BsonValue getId() {
            return new BsonObjectId(this.objectId);
        }

        @Override
        public void abort() {
            this.finished = true;
            this.buffer.reset();
        }

        @Override
        public void write(int value) {
            this.buffer.write(value);
        }

        @Override
        public void write(byte[] bytes) {
            this.buffer.write(bytes, 0, bytes.length);
        }

        @Override
        public void write(byte[] bytes, int offset, int length) {
            this.buffer.write(bytes, offset, length);
        }

        @Override
        public void close() {
            if (this.finished) return;
            this.finished = true;
            this.store.register(this.objectId, this.filename,
                this.metadata == null ? new Document() : new Document(this.metadata),
                this.buffer.toByteArray());
        }
    }

    // OTHER — concrete GridFSDownloadStream over the stored bytes;
    // getGridFSFile() is unused by the repository (the file document
    // comes from find()) so it returns null
    private static final class FakeGridFSDownloadStream extends GridFSDownloadStream {

        private final ByteArrayInputStream input;

        private FakeGridFSDownloadStream(
            byte[] data
        ) {
            this.input = new ByteArrayInputStream(data);
        }

        @Override
        public GridFSFile getGridFSFile() {
            return null;
        }

        @Override
        public GridFSDownloadStream batchSize(int batchSize) {
            return this;
        }

        @Override
        public int read() {
            return this.input.read();
        }

        @Override
        public int read(byte[] bytes) {
            return this.input.read(bytes, 0, bytes.length);
        }

        @Override
        public int read(byte[] bytes, int offset, int length) {
            return this.input.read(bytes, offset, length);
        }

        @Override
        public long skip(long count) {
            return this.input.skip(count);
        }

        @Override
        public int available() {
            return this.input.available();
        }

        @Override
        public void mark() {
            this.input.mark(Integer.MAX_VALUE);
        }

        @Override
        public void reset() {
            this.input.reset();
        }

        @Override
        public void close() {
            // ByteArrayInputStream.close() declares IOException but is a
            // no-op; the fake needs no resource release
        }
    }
}
