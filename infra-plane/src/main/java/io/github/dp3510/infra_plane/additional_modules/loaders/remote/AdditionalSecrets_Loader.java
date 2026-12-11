package io.github.dp3510.infra_plane.additional_modules.loaders.remote;
// java
import java.net.http.HttpClient;
// mvn
import tools.jackson.databind.JsonNode;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
import io.github.dp3510.core.main.ModuleManager;
import io.github.dp3510.core.secrets.SecretManager;
import io.github.dp3510.core.configs.ClientsConfigurations;
import io.github.dp3510.core.configs.VaultConfigurations;
import io.github.dp3510.core.tools.adapters.VaultServerAdapter;
// own
import io.github.dp3510.infra_plane.additional_modules.configs.MongoDBConfgurations;

public class AdditionalSecrets_Loader {

    private JsonNode dataNode;

    private HttpClient setClient() {
        ClientsConfigurations clientsConfigurations = ModuleManager.getClientsConfigurations();
        if (clientsConfigurations == null)
            return null;

        HttpClient httpClient = ModuleManager.getCustomHttpClient();

        if (httpClient == null)
            httpClient = ModuleManager.getDefaultHttpClient();

        if (httpClient == null)
            httpClient = ModuleManager.getTrustEveryOneHttpClient();

        return httpClient;
    }

    private ProcessingResult<Boolean> readResponse(
        JsonNode responseDataNode
    ) {
        try {
            if (responseDataNode == null || responseDataNode.isMissingNode())
                return ProcessingResult.error(LogStatus.ERROR, "Vault response does not contain the [/data/data] node.");

            this.dataNode = responseDataNode;
            return ProcessingResult.success(LogStatus.INFO, "Vault response contains data.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while reading Vault response.", e);
        }
    }

    private String requireText(
        JsonNode node,
        String key
    ) {
        JsonNode value = node.get(key);
        if (value == null || value.isNull() || value.asText().isEmpty()) {
            ProcessingResult.error(LogStatus.ERROR, "Missing secret [" + key + "] in Vault response.");
            return null;
        }

        return value.asText();
    }

    private ProcessingResult<Boolean> putSecrets() {
        try {
            if (dataNode == null)
                return ProcessingResult.error(LogStatus.ERROR, "Cannot store MongoDB secrets because Vault data node is null.");

            String mongoDBAuthDataBase = requireText(dataNode, "MONGO_DB_AUTH_DATA_BASE");
            String mongoDBAuthUser = requireText(dataNode, "MONGO_DB_AUTH_USER");
            String mongoDBAuthPwd = requireText(dataNode, "MONGO_DB_AUTH_PWD");

            if (mongoDBAuthDataBase == null || mongoDBAuthUser == null || mongoDBAuthPwd == null)
                return ProcessingResult.error(LogStatus.ERROR, "Cannot store MongoDB secrets because one or more secrets are missing.");

            SecretManager secretManager = ModuleManager.getSecretManager();
            secretManager.put("MONGO_DB_AUTH_DATA_BASE", mongoDBAuthDataBase.toCharArray());
            secretManager.put("MONGO_DB_AUTH_USER", mongoDBAuthUser.toCharArray());
            secretManager.put("MONGO_DB_AUTH_PWD", mongoDBAuthPwd.toCharArray());

            return ProcessingResult.success(LogStatus.INFO, "MongoDB secrets were stored successfully.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while storing MongoDB secrets.", e);
        }
    }

    public ProcessingResult<Boolean> processing() {
        try {
            VaultConfigurations vaultConfigurations = ModuleManager.getVaultConfigurations();
            if (vaultConfigurations == null || !vaultConfigurations.VAULT_USE)
                return ProcessingResult.success(LogStatus.INFO, "Additional secrets remote loading was skipped because Vault is disabled.", true);

            if (MongoDBConfgurations.MONGO_DB_AUTH == null || !MongoDBConfgurations.MONGO_DB_AUTH)
                return ProcessingResult.success(LogStatus.INFO, "Additional secrets remote loading was skipped because MongoDB authentication is disabled.", true);

            SecretManager secretManager = ModuleManager.getSecretManager();
            if (!secretManager.exist("ADDITIONAL_VAULT_SECRET_PATH") || !secretManager.exist("ADDITIONAL_VAULT_SECRET_TOKEN"))
                return ProcessingResult.error(LogStatus.SECURITY, "Cannot load additional secrets because Vault secret coordinates are missing.");

            HttpClient client = setClient();
            if (client == null)
                return ProcessingResult.error(LogStatus.ERROR, "Cannot load additional secrets because no HTTP client is available.");

            VaultServerAdapter vaultServerAdapter = new VaultServerAdapter();

            ProcessingResult<JsonNode> fetchSecretResult =
            vaultServerAdapter.fetchSecrets(client, secretManager, "ADDITIONAL_VAULT_SECRET_PATH", "ADDITIONAL_VAULT_SECRET_TOKEN");

            if (!fetchSecretResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to fetch additional secrets from Vault.");

            ProcessingResult<Boolean> readResponseResult = readResponse(fetchSecretResult.getData());
            if (!readResponseResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to read Vault response.");

            ProcessingResult<Boolean> putSecretsResult = putSecrets();
            if (!putSecretsResult.getSuccess())
                return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to store additional secrets.");

            secretManager.remove("ADDITIONAL_VAULT_SECRET_PATH");
            secretManager.remove("ADDITIONAL_VAULT_SECRET_TOKEN");

            return ProcessingResult.success(LogStatus.MESSAGE, "Additional secrets were loaded from Vault successfully.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while loading additional secrets.", e);
        }
    }

}
