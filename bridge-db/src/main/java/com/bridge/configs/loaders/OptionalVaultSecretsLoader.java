package com.bridge.configs.loaders;

import com.bridge.configs.secrets.EnvSecrets;
import com.bridge.configs.secrets.Secrets;
import com.bridge.tools.Parse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.bridge.configs.AppConfig;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

public class OptionalVaultSecretsLoader {

    private static HttpClient client;
    private static HttpResponse<String> response;
    private static JsonNode dataNode;

    private static boolean checkConfig() {
        if (!AppConfig.VAULT_USE) System.out.println("[LOG] Using [OptionalEnvSecretsLoader.java] to load secrets.");
        return AppConfig.VAULT_USE;
    }

    private static void httpRequest() throws IOException, InterruptedException {
        String VAULT_ADDR = AppConfig.VAULT_PROTO + "://" + AppConfig.VAULT_HOST + ":" + AppConfig.VAULT_PORT;

        client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(AppConfig.VAULT_CONNECTION_TIMEOUT))
                .build();

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create((VAULT_ADDR + "/v1/" + new String(EnvSecrets.getVAULT_SECRET_PATH()))))
                .header("X-Vault-Token", new String(EnvSecrets.getVAULT_SECRET_TOKEN()))
                .GET()
                .build();

        response = client.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IllegalStateException("[ERROR] Error fetching secrets from Vault " + response.body());
        }
    }

    public static void readResponse() throws IOException{
        ObjectMapper mapper = new ObjectMapper();
        JsonNode root = mapper.readTree(response.body());
        dataNode = root.at("/data/data");

        if (dataNode.isMissingNode()) {
            throw new IllegalStateException("[EXCEPTION] Vault response doesn't contain the [/data/data] node.");
        }
    }

    public static String requireText(JsonNode node, String key) {
        JsonNode value = node.get(key);
        if (value == null || value.isNull())
            throw new IllegalStateException("[EXCEPTION] Missing secret [" + key + "] in Vault response.");

        return value.asText();
    }

    public static void setSecrets() {
        // SSL
        Secrets.setKEY_STORE_PWD(Parse.toCharArray("KEY_STORE_PWD", requireText(dataNode, "KEY_STORE_PWD")));
        Secrets.setTRUST_STORE_PWD(Parse.toCharArray("TRUST_STORE_PWD", requireText(dataNode, "TRUST_STORE_PWD")));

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
