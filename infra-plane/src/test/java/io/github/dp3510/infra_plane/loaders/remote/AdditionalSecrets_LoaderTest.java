package io.github.dp3510.infra_plane.loaders.remote;
// java
import java.io.IOException;
import java.net.Authenticator;
import java.net.CookieHandler;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
// mvn
import tools.jackson.databind.ObjectMapper;
// core
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxSecretStoreInt;
import io.github.dp3510.core.modules.ClientsModule;
import io.github.dp3510.core.modules.VaultModule;
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// sdk
// own
import io.github.dp3510.infra_plane.modules.MongoDBConfig;
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import io.github.dp3510.infra_plane.modules.MongoDBModuleState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class AdditionalSecrets_LoaderTest {

    @BeforeEach
    public void setUp() {
        resetMongoDBModule();
        // restores the registry to the post-seed state: a fresh
        // SecretManagerModule, no VaultModule, default HTTP clients —
        // the same clean state the manual save/restore dance produced
        ModuleManager.resetForTests();
    }

    @AfterEach
    public void tearDown() {
        resetMongoDBModule();
        ModuleManager.resetForTests();
    }

    @Test
    public void loadingSkippedWhenVaultModuleIsNotRegistered() {
        setMongoDbAuth(Boolean.TRUE);

        ProcessingResult<Boolean> result = new AdditionalSecrets_Loader().processing();

        assertTrue(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("MONGO_DB_AUTH_DATA_BASE"));
    }

    @Test
    public void loadingSkippedWhenVaultIsDisabled() {
        setMongoDbAuth(Boolean.TRUE);
        ModuleManager.addModule(VaultModule.class, new VaultModule());

        ProcessingResult<Boolean> result = new AdditionalSecrets_Loader().processing();

        assertTrue(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("MONGO_DB_AUTH_DATA_BASE"));
    }

    @Test
    public void loadingSkippedWhenMongoAuthIsDisabled() {
        setMongoDbAuth(Boolean.FALSE);
        ModuleManager.addModule(VaultModule.class, new VaultModule(true, "http", "localhost", 8200));

        ProcessingResult<Boolean> result = new AdditionalSecrets_Loader().processing();

        assertTrue(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("MONGO_DB_AUTH_DATA_BASE"));
    }

    @Test
    public void failsWhenSecretCoordinatesAreMissing() {
        setMongoDbAuth(Boolean.TRUE);
        ModuleManager.addModule(VaultModule.class, new VaultModule(true, "http", "localhost", 8200));
        ModuleManager.setCustomHttpClient(HttpClient.newHttpClient());

        ProcessingResult<Boolean> result = new AdditionalSecrets_Loader().processing();

        assertFalse(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("MONGO_DB_AUTH_DATA_BASE"));
    }

    @Test
    public void failsWhenNoPreferredHttpClientIsAvailable() {
        setMongoDbAuth(Boolean.TRUE);
        ModuleManager.addModule(VaultModule.class, new VaultModule(true, "http", "localhost", 8200));
        putSecretCoordinates();

        ModuleManager.setCustomHttpClient(null);
        ModuleManager.setDefaultHttpClient(null);
        ModuleManager.setTrustEveryOneHttpClient(null);

        ProcessingResult<Boolean> result = new AdditionalSecrets_Loader().processing();

        assertFalse(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("MONGO_DB_AUTH_DATA_BASE"));
    }

    @Test
    public void secretsAreLoadedThroughPreferredHttpClient() {
        setMongoDbAuth(Boolean.TRUE);
        ModuleManager.addModule(VaultModule.class, new VaultModule(true, "http", "localhost", 8200));
        ModuleManager.setObjectMapper(new ObjectMapper());
        putSecretCoordinates();
        putClientsModule();

        StubHttpClient customClient = new StubHttpClient(200, vaultResponseBody());
        StubHttpClient defaultClient = new StubHttpClient(500, "{}");
        StubHttpClient trustEveryOneClient = new StubHttpClient(500, "{}");

        ModuleManager.setCustomHttpClient(customClient);
        ModuleManager.setDefaultHttpClient(defaultClient);
        ModuleManager.setTrustEveryOneHttpClient(trustEveryOneClient);

        ProcessingResult<Boolean> result = new AdditionalSecrets_Loader().processing();

        assertTrue(result.getSuccess());
        assertEquals(1, customClient.getSendCount());
        assertEquals(0, defaultClient.getSendCount());
        assertEquals(0, trustEveryOneClient.getSendCount());

        assertEquals("infra-plane-db", fetchSecret("MONGO_DB_AUTH_DATA_BASE"));
        assertEquals("svc-user", fetchSecret("MONGO_DB_AUTH_USER"));
        assertEquals("s3cret-pwd", fetchSecret("MONGO_DB_AUTH_PWD"));

        assertFalse(ModuleManager.getSecretManager().exist("ADDITIONAL_VAULT_SECRET_PATH"));
        assertFalse(ModuleManager.getSecretManager().exist("ADDITIONAL_VAULT_SECRET_TOKEN"));
    }

    @Test
    public void mongoSecretArraysAreWipedAfterStoring() {
        setMongoDbAuth(Boolean.TRUE);
        ModuleManager.addModule(VaultModule.class, new VaultModule(true, "http", "localhost", 8200));
        ModuleManager.setObjectMapper(new ObjectMapper());
        putClientsModule();

        LxSecretStoreInt realStore = ModuleManager.getSecretManager();
        RecordingSecretStore recordingStore = new RecordingSecretStore(realStore);
        ModuleManager.removeModule(LxSecretStoreInt.class);
        ModuleManager.addModule(LxSecretStoreInt.class, recordingStore);

        putSecretCoordinates();
        ModuleManager.setCustomHttpClient(new StubHttpClient(200, vaultResponseBody()));
        ModuleManager.setDefaultHttpClient(new StubHttpClient(500, "{}"));
        ModuleManager.setTrustEveryOneHttpClient(new StubHttpClient(500, "{}"));

        AdditionalSecrets_Loader loader = new AdditionalSecrets_Loader();
        ProcessingResult<Boolean> result = loader.processing();

        assertTrue(result.getSuccess());

        // the three char[] intermediates handed to put() are caller-owned
        // and must be fully wiped; put() stored defensive copies, so the
        // recorded references being all-NUL proves only the intermediates
        // were zeroed while the store kept the real secrets
        assertEquals(3, recordingStore.getRecordedMongoSecrets().size());
        for (char[] recorded : recordingStore.getRecordedMongoSecrets()) {
            assertNotNull(recorded);
            for (char c : recorded)
                assertEquals('\0', c);
        }

        // the parsed Vault payload must also be dropped: it still
        // references the immutable secret Strings
        try {
            java.lang.reflect.Field dataNodeField =
                AdditionalSecrets_Loader.class.getDeclaredField("dataNode");
            dataNodeField.setAccessible(true);
            assertNull(dataNodeField.get(loader));
        }
        catch (Exception e) {
            throw new AssertionError("Cannot inspect loader dataNode field.", e);
        }

        assertEquals("infra-plane-db", fetchSecret("MONGO_DB_AUTH_DATA_BASE"));
        assertEquals("svc-user", fetchSecret("MONGO_DB_AUTH_USER"));
        assertEquals("s3cret-pwd", fetchSecret("MONGO_DB_AUTH_PWD"));
    }

    @Test
    public void fallsBackToDefaultHttpClientWhenCustomIsAbsent() {
        setMongoDbAuth(Boolean.TRUE);
        ModuleManager.addModule(VaultModule.class, new VaultModule(true, "http", "localhost", 8200));
        ModuleManager.setObjectMapper(new ObjectMapper());
        putSecretCoordinates();
        putClientsModule();

        ModuleManager.setCustomHttpClient(null);
        StubHttpClient defaultClient = new StubHttpClient(200, vaultResponseBody());
        ModuleManager.setDefaultHttpClient(defaultClient);
        ModuleManager.setTrustEveryOneHttpClient(new StubHttpClient(500, "{}"));

        ProcessingResult<Boolean> result = new AdditionalSecrets_Loader().processing();

        assertTrue(result.getSuccess());
        assertEquals(1, defaultClient.getSendCount());
    }

    // NetworkRequestSenderModule.trySend requires a CLIENTS_MODULE with a
    // positive HTTP_REQUESTS_TIME_OUT_MS; the build flags stay off because the
    // stub clients are injected directly
    private static void putClientsModule() {
        ModuleManager.removeModule(ClientsModule.class);
        ModuleManager.addModule(ClientsModule.class, new ClientsModule(
            5000,
            "TLSv1.3",
            false,
            5000,
            "TLSv1.3",
            false,
            5000,
            "TLSv1.3",
            false,
            30000
        ));
    }

    private static void putSecretCoordinates() {
        LxSecretStoreInt secretManager = ModuleManager.getSecretManager();
        secretManager.put("ADDITIONAL_VAULT_SECRET_PATH", "secret/data/mongo".toCharArray());
        secretManager.put("ADDITIONAL_VAULT_SECRET_TOKEN", "vault-token".toCharArray());
    }

    private static String vaultResponseBody() {
        return "{\"data\":{\"data\":{" +
            "\"MONGO_DB_AUTH_DATA_BASE\":\"infra-plane-db\"," +
            "\"MONGO_DB_AUTH_USER\":\"svc-user\"," +
            "\"MONGO_DB_AUTH_PWD\":\"s3cret-pwd\"" +
            "}}}";
    }

    private static String fetchSecret(
        String key
    ) {
        ProcessingResult<char[]> result = ModuleManager.getSecretManager().get(key);
        assertTrue(result.getSuccess());
        assertNotNull(result.getData());
        String value = new String(result.getData());
        return value;
    }

    // publishes a minimal state carrying only the mongoDbAuth flag the
    // loader's guard reads
    private static void setMongoDbAuth(
        Boolean mongoDbAuth
    ) {
        MongoDBModule.publish(new MongoDBModuleState(
            new MongoDBConfig(null, null, null, mongoDbAuth,
                null, null, null, null, null),
            false));
    }

    private static void resetMongoDBModule() {
        MongoDBModule.publish(MongoDBModuleState.empty());
    }

    // LxSecretStoreInt decorator recording every char[] reference handed
    // to put() for the MongoDB secret keys so tests can prove the loader
    // wipes its caller-owned intermediates; every other call delegates
    private static class RecordingSecretStore implements LxSecretStoreInt {

        private final LxSecretStoreInt delegate;
        private final List<char[]> recordedMongoSecrets = new ArrayList<>();

        public RecordingSecretStore(
            LxSecretStoreInt delegate
        ) {
            this.delegate = delegate;
        }

        public List<char[]> getRecordedMongoSecrets() {
            return this.recordedMongoSecrets;
        }

        @Override
        public ProcessingResult<Boolean> put(
            String key,
            char[] secret
        ) {
            if (key != null && key.startsWith("MONGO_DB_AUTH_"))
                this.recordedMongoSecrets.add(secret);
            return this.delegate.put(key, secret);
        }

        @Override
        public boolean exist(String key) { return this.delegate.exist(key); }

        @Override
        public ProcessingResult<char[]> get(String key) { return this.delegate.get(key); }

        @Override
        public ProcessingResult<Boolean> remove(String key) { return this.delegate.remove(key); }

        @Override
        public Set<String> keySet() { return this.delegate.keySet(); }

        @Override
        public void clear() { this.delegate.clear(); }

        @Override
        public void use(String key, SecretAction action) { this.delegate.use(key, action); }

        @Override
        public void useAndClear(String key, SecretAction action) { this.delegate.useAndClear(key, action); }
    }

    // HttpClient stub returning a canned response without any network I/O,
    // used to prove which preferred client the loader selects
    private static class StubHttpClient extends HttpClient {

        private final int statusCode;
        private final String body;
        private final AtomicInteger sendCount = new AtomicInteger();

        public StubHttpClient(
            int statusCode,
            String body
        ) {
            this.statusCode = statusCode;
            this.body = body;
        }

        public int getSendCount() {
            return this.sendCount.get();
        }

        @Override
        public Optional<CookieHandler> cookieHandler() { return Optional.empty(); }

        @Override
        public Optional<Duration> connectTimeout() { return Optional.empty(); }

        @Override
        public Redirect followRedirects() { return Redirect.NEVER; }

        @Override
        public Optional<ProxySelector> proxy() { return Optional.empty(); }

        @Override
        public SSLContext sslContext() { return null; }

        @Override
        public SSLParameters sslParameters() { return new SSLParameters(); }

        @Override
        public Optional<Authenticator> authenticator() { return Optional.empty(); }

        @Override
        public Version version() { return Version.HTTP_1_1; }

        @Override
        public Optional<Executor> executor() { return Optional.empty(); }

        @Override
        @SuppressWarnings("unchecked")
        public <T> HttpResponse<T> send(
            HttpRequest request,
            HttpResponse.BodyHandler<T> responseBodyHandler
        ) throws IOException, InterruptedException {
            this.sendCount.incrementAndGet();
            return new StubHttpResponse<T>(this.statusCode, (T) this.body);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> CompletableFuture<HttpResponse<T>> sendAsync(
            HttpRequest request,
            HttpResponse.BodyHandler<T> responseBodyHandler
        ) {
            this.sendCount.incrementAndGet();
            return CompletableFuture.completedFuture(new StubHttpResponse<T>(this.statusCode, (T) this.body));
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> CompletableFuture<HttpResponse<T>> sendAsync(
            HttpRequest request,
            HttpResponse.BodyHandler<T> responseBodyHandler,
            HttpResponse.PushPromiseHandler<T> pushPromiseHandler
        ) {
            this.sendCount.incrementAndGet();
            return CompletableFuture.completedFuture(new StubHttpResponse<T>(this.statusCode, (T) this.body));
        }

        @Override
        public WebSocket.Builder newWebSocketBuilder() {
            throw new UnsupportedOperationException();
        }
    }

    private static class StubHttpResponse<T> implements HttpResponse<T> {

        private final int statusCode;
        private final T body;

        public StubHttpResponse(
            int statusCode,
            T body
        ) {
            this.statusCode = statusCode;
            this.body = body;
        }

        @Override
        public int statusCode() { return this.statusCode; }

        @Override
        public HttpRequest request() { return null; }

        @Override
        public Optional<HttpResponse<T>> previousResponse() { return Optional.empty(); }

        @Override
        public HttpHeaders headers() { return HttpHeaders.of(Map.of(), (a, b) -> true); }

        @Override
        public T body() { return this.body; }

        @Override
        public Optional<SSLSession> sslSession() { return Optional.empty(); }

        @Override
        public URI uri() { return null; }

        @Override
        public HttpClient.Version version() { return HttpClient.Version.HTTP_1_1; }
    }
}
