package infra_plane.additional_modules.loaders.remote;
// java
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.URI;
// mvn
import com.fasterxml.jackson.databind.JsonNode;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
import core.tools.*;
import core.main.ModuleManager;
import core.secrets.SecretManager;
// own
import infra_plane.additional_modules.configs.MongoDBConfgurations;


public class AdditionalSecrets_Loader {
    private static HttpResponse<String> response;
    private static JsonNode dataNode;

    private static HttpClient setClient() {
        SecretManager secretManager = ModuleManager.getSecreManager();
        
        if (secretManager.exist("KEY_STORE_PWD") && secretManager.exist("TRUST_STORE_PWD") && 
            ModuleManager.getCustomHttpClient() != null) return ModuleManager.getCustomHttpClient();
        else return ModuleManager.getTrustEveryOneHttpClient();
    }

    private static void httpRequest(HttpClient httpClient) {            
        try {
            SecretManager secretManager = ModuleManager.getSecreManager();
            
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(ModuleManager.getVaultConfigurations().VAULT_ADDR + "/v1/" + new String(secretManager.get("ADDITIONAL_VAULT_SECRET_PATH"))))
                .header("X-Vault-Token", new String(secretManager.get("ADDITIONAL_VAULT_SECRET_TOKEN")))
                .GET()
            .build();

            secretManager.remove("ADDITIONAL_VAULT_SECRET_PATH");
            secretManager.remove("ADDITIONAL_VAULT_SECRET_TOKEN");

            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION,"Failed send an http request to Vault", e);
        }
    }

    private static void readResponse() {
        try {
            if (response.statusCode() != 200) {
                ProcessingResult.error(LogStatus.ERROR,"Failed retrive data from Vault.");
                return;
            }

            JsonNode root = ModuleManager.getObjectMapper().readTree(response.body());
            dataNode = root.at("/data/data");

            if (dataNode.isMissingNode()) {
                ProcessingResult.error(LogStatus.ERROR,"Vault response doesn't contain the [/data/data] node.");
                return;
            }
        } catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION,"Failed read response from Vault", e);
        }
    }

    private static String requireText(JsonNode node, String key) {
        JsonNode value = node.get(key);
        if (value == null || value.isNull()) {
            ProcessingResult.error(LogStatus.ERROR,"Missing secret [" + key + "] in Vault response.");
            return "";
        }
        return value.asText();
    }

    private static void setSecrets() {
        SecretManager secretManager = ModuleManager.getSecreManager();

        secretManager.put("MONGO_DB_AUTH_DATA_BASE", Parse.toCharArray("MONGO_DB_AUTH_DATA_BASE", requireText(dataNode, "MONGO_DB_AUTH_DATA_BASE")).getData());
        secretManager.put("MONGO_DB_AUTH_USER", Parse.toCharArray("MONGO_DB_AUTH_USER", requireText(dataNode, "MONGO_DB_AUTH_USER")).getData());
        secretManager.put("MONGO_DB_AUTH_PWD", Parse.toCharArray("MONGO_DB_AUTH_PWD", requireText(dataNode, "MONGO_DB_AUTH_PWD")).getData());
    }

    private static void validate() {
        SecretManager secretManager = ModuleManager.getSecreManager();


        if (secretManager.exist("MONGO_DB_AUTH_DATA_BASE") && secretManager.exist("MONGO_DB_AUTH_USER") && secretManager.exist("MONGO_DB_AUTH_PWD")) {
            ProcessingResult.success(LogStatus.INFO, "Additional secrets were successfully set.");
        }
        else ProcessingResult.error(LogStatus.ERROR, "Failed set additional secrets.");
    }

    public static void processing() {
        try {
            if (ModuleManager.getVaultConfigurations().VAULT_USE) {
                if ((MongoDBConfgurations.WERE_LOADED && 
                    MongoDBConfgurations.MONGO_DB_USE != null && MongoDBConfgurations.MONGO_DB_USE &&
                    MongoDBConfgurations.MONGO_DB_AUTH != null && MongoDBConfgurations.MONGO_DB_AUTH)
                ) {
                    httpRequest(setClient());
                    readResponse();
                    setSecrets();
                    validate();
                }
            }
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while loading additional secrets.");
        }
    }    
}
