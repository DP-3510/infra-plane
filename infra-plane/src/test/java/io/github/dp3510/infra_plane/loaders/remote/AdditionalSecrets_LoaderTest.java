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
import java.util.Map;
import java.util.Optional;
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
import io.github.dp3510.infra_plane.modules.MongoDBModule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
        MongoDBModule.MONGO_DB_AUTH = Boolean.TRUE;

        ProcessingResult<Boolean> result = new AdditionalSecrets_Loader().processing();

        assertTrue(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("MONGO_DB_AUTH_DATA_BASE"));
    }

    @Test
    public void loadingSkippedWhenVaultIsDisabled() {
        MongoDBModule.MONGO_DB_AUTH = Boolean.TRUE;
        ModuleManager.addModule(VaultModule.class, new VaultModule());

        ProcessingResult<Boolean> result = new AdditionalSecrets_Loader().processing();

        assertTrue(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("MONGO_DB_AUTH_DATA_BASE"));
    }

    @Test
    public void loadingSkippedWhenMongoAuthIsDisabled() {
        MongoDBModule.MONGO_DB_AUTH = Boolean.FALSE;
        ModuleManager.addModule(VaultModule.class, new VaultModule(true, "http", "localhost", 8200));

        ProcessingResult<Boolean> result = new AdditionalSecrets_Loader().processing();

        assertTrue(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("MONGO_DB_AUTH_DATA_BASE"));
    }

    @Test
    public void failsWhenSecretCoordinatesAreMissing() {
        MongoDBModule.MONGO_DB_AUTH = Boolean.TRUE;
        ModuleManager.addModule(VaultModule.class, new VaultModule(true, "http", "localhost", 8200));
        ModuleManager.setCustomHttpClient(HttpClient.newHttpClient());

        ProcessingResult<Boolean> result = new AdditionalSecrets_Loader().processing();

        assertFalse(result.getSuccess());
        assertFalse(ModuleManager.getSecretManager().exist("MONGO_DB_AUTH_DATA_BASE"));
    }

    @Test
    public void failsWhenNoPreferredHttpClientIsAvailable() {
        MongoDBModule.MONGO_DB_AUTH = Boolean.TRUE;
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
        MongoDBModule.MONGO_DB_AUTH = Boolean.TRUE;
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
    public void fallsBackToDefaultHttpClientWhenCustomIsAbsent() {
        MongoDBModule.MONGO_DB_AUTH = Boolean.TRUE;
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

    private static void resetMongoDBModule() {
        MongoDBModule.MONGO_DB_USE = null;
        MongoDBModule.MONGO_DB_HOST = null;
        MongoDBModule.MONGO_DB_PORT = null;
        MongoDBModule.MONGO_DB_AUTH = null;
        MongoDBModule.INFRASTRUCTURE_DATA_BASE_NAME = null;
        MongoDBModule.SERVICES_COLLECTION_NAME = null;
        MongoDBModule.CONFIGS_COLLECTION_NAME = null;
        MongoDBModule.SERVICES_REPORTS_COLLECTION_NAME = null;
        MongoDBModule.TOKENS_COLLECTION_NAME = null;
        MongoDBModule.WERE_LOADED = false;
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
