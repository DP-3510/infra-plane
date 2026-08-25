package infra_plane.additional_modules.loaders.remote;
// java
import java.net.http.HttpClient;
// mvn
import com.fasterxml.jackson.databind.JsonNode;
// core
import core.tools.debugging.ProcessingResult;
import core.tools.debugging.ProcessingResult.LogStatus;
import core.tools.*;
import core.main.ModuleManager;
import core.secrets.SecretManager;
import core.configs.ClientsConfigurations;
import core.configs.NetworkConfigurations;
import core.configs.VaultConfigurations;
import core.tools.adapters.VaultServerAddapter;
// own
import infra_plane.additional_modules.configs.MongoDBConfgurations;

public class AdditionalSecrets_Loader {

    private JsonNode dataNode;

    private HttpClient setClient() {
        ClientsConfigurations clientsConfigurations = ModuleManager.getClientsConfigurations();
        
        if (clientsConfigurations == null)
            return null;

        if (ModuleManager.getCustomHttpClient() == null && ModuleManager.getTrustEveryOneHttpClient() == null)
            return null;

        HttpClient httpClient = ModuleManager.getCustomHttpClient();

        if (httpClient == null)
            httpClient = ModuleManager.getTrustEveryOneHttpClient();

        return httpClient;
    }

    private ProcessingResult readResponse(JsonNode dataNode) {
        try {
            if (dataNode.isMissingNode()) {                
                return ProcessingResult.error(LogStatus.ERROR,"Vault response doesn't contain the [/data/data] node.");
            }

            this.dataNode = dataNode;
            return ProcessingResult.success(LogStatus.INFO, "Vault`s response contain data.");
        } 
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION,"Failed read response from Vault", e);
        }
    }

    private String requireText(JsonNode node, String key) {
        JsonNode value = node.get(key);
        if (value == null || value.isNull()) {
            ProcessingResult.error(LogStatus.ERROR,"Missing secret [" + key + "] in Vault response.");
            return "";
        }
        return value.asText();
    }

    private void putSecrets() {
        SecretManager secretManager = ModuleManager.getSecretManager();

        secretManager.put("MONGO_DB_AUTH_DATA_BASE", Parse.toCharArray("MONGO_DB_AUTH_DATA_BASE", requireText(dataNode, "MONGO_DB_AUTH_DATA_BASE")).getData());
        secretManager.put("MONGO_DB_AUTH_USER", Parse.toCharArray("MONGO_DB_AUTH_USER", requireText(dataNode, "MONGO_DB_AUTH_USER")).getData());
        secretManager.put("MONGO_DB_AUTH_PWD", Parse.toCharArray("MONGO_DB_AUTH_PWD", requireText(dataNode, "MONGO_DB_AUTH_PWD")).getData());
    }

    public void processing() {
        try {
            NetworkConfigurations networkConfigurations = ModuleManager.getNetworkConfigurations();
            VaultConfigurations vaultConfigurations = ModuleManager.getVaultConfigurations();

            if (networkConfigurations != null && networkConfigurations.SSL_ENABLED) {

                if (vaultConfigurations != null && !vaultConfigurations.VAULT_USE) {
                    ProcessingResult.error(LogStatus.ERROR, "Vault usage is signed as false.");
                    return;
                }

                SecretManager secretManager = ModuleManager.getSecretManager();

                if (secretManager.exist("ADDITIONAL_VAULT_SECRET_PATH") && secretManager.exist("ADDITIONAL_VAULT_SECRET_TOKEN")) {
                    VaultServerAddapter vaultServerAdapter = new VaultServerAddapter();

                    ProcessingResult<JsonNode> fetchSecretResult = 
                    vaultServerAdapter.fetchSecrets(setClient(), secretManager, "ADDITIONAL_VAULT_SECRET_PATH", "ADDITIONAL_VAULT_SECRET_TOKEN");

                    if (!fetchSecretResult.getSuccess())
                        return;

                    if (readResponse(fetchSecretResult.getData()).getSuccess()) 
                        putSecrets();
                    
                    secretManager.remove("ADDITIONAL_VAULT_SECRET_PATH");
                    secretManager.remove("ADDITIONAL_VAULT_SECRET_TOKEN");             
                }
            }
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while loading additional secrets", e);
        }
    }    

}
