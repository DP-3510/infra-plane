package com.bridge.configs.secrets.loaders;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.cert.X509Certificate;
import java.time.Duration;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import com.bridge.configs.AppConfig;
import com.bridge.configs.secrets.EnvSecrets;
import com.bridge.configs.secrets.Secrets;
import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;
import com.bridge.tools.Parse;

public class OptionalVaultSecretsLoader {

    private static HttpResponse<String> response;
    private static JsonNode dataNode;

    private static boolean checkConfig() {
        if (!AppConfig.VAULT_USE) {
            Universal_DTO message = 
            Universal_DTO.success(LogStatus.INFO, "Using [OptionalEnvSecretsLoader.java] to load secrets.");
            System.out.println(message.getLog());
        }
        return AppConfig.VAULT_USE;
    }

    private static SSLContext trustAllSslContext() throws Exception {
        TrustManager[] trustAll = new TrustManager[]{
            new X509TrustManager() {
                public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                public void checkClientTrusted(X509Certificate[] certs, String authType) {}
                public void checkServerTrusted(X509Certificate[] certs, String authType) {}
            }
        };
        SSLContext ctx = SSLContext.getInstance(AppConfig.VAULT_TLS_VERSION);
        ctx.init(null, trustAll, null);
        return ctx;
    }

    private static void httpRequest() throws IOException, InterruptedException {
        String VAULT_ADDR = AppConfig.VAULT_PROTO + "://" + AppConfig.VAULT_HOST + ":" + AppConfig.VAULT_PORT;

        try {
            SSLParameters sslParameters = new SSLParameters();
            sslParameters.setProtocols(new String[]{AppConfig.VAULT_TLS_VERSION});

            HttpClient client = HttpClient.newBuilder()
                .sslContext(trustAllSslContext())
                .sslParameters(sslParameters)
                .connectTimeout(Duration.ofSeconds(AppConfig.VAULT_CONNECTION_TIMEOUT_S))
                .build();

            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(VAULT_ADDR + "/v1/" + new String(EnvSecrets.getVAULT_SECRET_PATH())))
                .timeout(Duration.ofSeconds(AppConfig.VAULT_CONNECTION_TIMEOUT_S))
                .header("X-Vault-Token", new String(EnvSecrets.getVAULT_SECRET_TOKEN()))
                .GET()
                .build();

            response = client.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (Exception e) {
            Universal_DTO exceptionMessage = 
            Universal_DTO.error(LogStatus.EXCEPTION,"Failed send an http request to Vault.", e);
            throw new IllegalStateException(exceptionMessage.getLog() + exceptionMessage.getStackTrace());
        }
    }

    public static void readResponse() throws IOException {
        try {
            if (response.statusCode() != 200) {
                Universal_DTO exceptionMessage = 
                Universal_DTO.error(LogStatus.EXCEPTION,"Failed retrive data from Vault.");
                throw new IllegalStateException(exceptionMessage.getLog());
            }

            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.body());
            dataNode = root.at("/data/data");

            if (dataNode.isMissingNode()) {
                Universal_DTO exceptionMessage = 
                Universal_DTO.error(LogStatus.EXCEPTION,"Vault response doesn't contain the [/data/data] node.");
                throw new IllegalStateException(exceptionMessage.getLog());
            }
        } catch (Exception e) {
            Universal_DTO exceptionMessage = 
            Universal_DTO.error(LogStatus.EXCEPTION,"Failed read response from [Vault].", e);
            throw new IllegalStateException(exceptionMessage.getLog() + exceptionMessage.getStackTrace());
        }
    }

    public static String requireText(JsonNode node, String key) {
        JsonNode value = node.get(key);
        if (value == null || value.isNull()) {
            Universal_DTO exceptionMessage = 
            Universal_DTO.error(LogStatus.EXCEPTION,"Missing secret [" + key + "] in Vault response.");
            throw new IllegalStateException(exceptionMessage.getLog());
        }
        return value.asText();
    }

    public static void setSecrets() {
        // SSL
        if (AppConfig.SSL_ENABLED) {
            Secrets.setKEY_STORE_PWD(Parse.toCharArray("KEY_STORE_PWD", requireText(dataNode, "KEY_STORE_PWD")));
            Secrets.setTRUST_STORE_PWD(Parse.toCharArray("TRUST_STORE_PWD", requireText(dataNode, "TRUST_STORE_PWD")));
        }
        // MONGO-DB
        Secrets.setMONGO_AUTH_PWD(Parse.toCharArray("MONGO_AUTH_PWD", requireText(dataNode, "MONGO_AUTH_PWD")));
    }

    public static void load() throws IOException, InterruptedException {
        if (checkConfig()) {
            httpRequest();
            readResponse();
            setSecrets();
            Secrets.validate();
        }
    }
}