package io.github.dp3510.infra_plane.loaders.remote;
// java
import java.net.http.HttpClient;
// mvn
import tools.jackson.databind.JsonNode;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
import io.github.dp3510.core.core.ModuleManager;
import io.github.dp3510.core.interfaces.environment.LxSecretStoreInt;
import io.github.dp3510.core.modules.VaultModule;
import io.github.dp3510.core.tools.adapters.VaultServerAdapterModule;
// own
import io.github.dp3510.infra_plane.modules.MongoDBModule;

public class AdditionalSecrets_Loader {

    private JsonNode dataNode;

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
        String secretValue = value == null ? null : value.asString();
        if (value == null || value.isNull() || secretValue == null || secretValue.isEmpty()) {
            ProcessingResult.error(LogStatus.ERROR, "Missing secret [" + key + "] in Vault response.");
            return null;
        }

        return secretValue;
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

            LxSecretStoreInt secretManager = ModuleManager.getSecretManager();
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
            VaultModule vaultModule = ModuleManager.getVaultModule();
            if (vaultModule == null || !vaultModule.VAULT_USE)
                return ProcessingResult.success(LogStatus.INFO, "Additional secrets remote loading was skipped because Vault is disabled.", true);

            if (MongoDBModule.MONGO_DB_AUTH == null || !MongoDBModule.MONGO_DB_AUTH)
                return ProcessingResult.success(LogStatus.INFO, "Additional secrets remote loading was skipped because MongoDB authentication is disabled.", true);

            LxSecretStoreInt secretManager = ModuleManager.getSecretManager();
            if (!secretManager.exist("ADDITIONAL_VAULT_SECRET_PATH") || !secretManager.exist("ADDITIONAL_VAULT_SECRET_TOKEN"))
                return ProcessingResult.error(LogStatus.SECURITY, "Cannot load additional secrets because Vault secret coordinates are missing.");

            HttpClient client = ModuleManager.getPreferredHttpClient();
            if (client == null)
                return ProcessingResult.error(LogStatus.ERROR, "Cannot load additional secrets because no HTTP client is available.");

            VaultServerAdapterModule vaultServerAdapter = new VaultServerAdapterModule();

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
