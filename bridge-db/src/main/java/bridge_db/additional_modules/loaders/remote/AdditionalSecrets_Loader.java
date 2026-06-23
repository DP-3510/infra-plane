package bridge_db.additional_modules.loaders.remote;
// java
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.URI;
// spring
import com.fasterxml.jackson.databind.JsonNode;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
import core.tools.*;
import core.clients.*;
import core.configs.Vault_Configurations;
import core.secrets.Network_Secrets;
// own
import bridge_db.additional_modules.configs.MongoDB_Confgurations;
import bridge_db.additional_modules.secrets.AdditionalVault_Secrets;
import bridge_db.additional_modules.secrets.MongoDB_Secrets;

public class AdditionalSecrets_Loader {
    private static HttpResponse<String> response;
    private static JsonNode dataNode;

    private static HttpClient setClient() {
        if (Network_Secrets.getARE_SET() && CustomClient.getWAS_BUILD()) return CustomClient.getCUSTOM_HTTP_CLIENT();
        else return TrustEveryOneClient.getTRUST_EVERY_ONE_HTTP_CLIENT();
    }

    private static void httpRequest(HttpClient httpClient) {            
        try {
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(Vault_Configurations.VAULT_ADDR + "/v1/" + new String(AdditionalVault_Secrets.getADDITIONAL_VAULT_SECRET_PATH())))
                .header("X-Vault-Token", new String(AdditionalVault_Secrets.getADDITIONAL_VAULT_SECRET_TOKEN()))
                .GET()
            .build();

            AdditionalVault_Secrets.clear();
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

            JsonNode root = Main_Tools.OBJECT_MAPPER.readTree(response.body());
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
        MongoDB_Secrets.setMONGO_DB_AUTH_DATA_BASE(Parse_Tools.toCharArray("MONGO_DB_AUTH_DATA_BASE", requireText(dataNode, "MONGO_DB_AUTH_DATA_BASE")).getData());
        MongoDB_Secrets.setMONGO_DB_AUTH_USER(Parse_Tools.toCharArray("MONGO_DB_AUTH_USER", requireText(dataNode, "MONGO_DB_AUTH_USER")).getData());
        MongoDB_Secrets.setMONGO_DB_AUTH_PWD(Parse_Tools.toCharArray("MONGO_DB_AUTH_PWD", requireText(dataNode, "MONGO_DB_AUTH_PWD")).getData());           
    }

    private static void validate() {
        if (MongoDB_Secrets.getARE_SET()) {
            ProcessingResult.success(LogStatus.INFO, "Additional secrets were successfully set.");
        }
        else ProcessingResult.error(LogStatus.ERROR, "Failed set additional secrets.");
    }

    public static void processing() {
        try {
            if (Vault_Configurations.WERE_LOADED && Vault_Configurations.VAULT_USE) {
                if ((MongoDB_Confgurations.WERE_LOADED && 
                    MongoDB_Confgurations.MONGO_DB_USE != null && MongoDB_Confgurations.MONGO_DB_USE &&
                    MongoDB_Confgurations.MONGO_DB_AUTH != null && MongoDB_Confgurations.MONGO_DB_AUTH)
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
