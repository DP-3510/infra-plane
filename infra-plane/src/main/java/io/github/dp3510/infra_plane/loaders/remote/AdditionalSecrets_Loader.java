package io.github.dp3510.infra_plane.loaders.remote;
// java
import java.net.http.HttpClient;
import java.util.Arrays;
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

    // secret material is handled as char[] end-to-end (DP-3510 invariant):
    // JsonNode.asString() is a library-produced immutable String that cannot
    // be wiped — the char[] returned here is the only secret-material copy
    // this class owns, and putSecrets() zeroes it after secretManager.put
    // (which stores a defensive copy, so the stored secret is unaffected)
    private char[] requireSecretChars(
        JsonNode node,
        String key
    ) {
        JsonNode value = node.get(key);
        String secretValue = value == null ? null : value.asString();
        if (value == null || value.isNull() || secretValue == null || secretValue.isEmpty()) {
            ProcessingResult.error(LogStatus.ERROR, "Missing secret [" + key + "] in Vault response.");
            return null;
        }

        return secretValue.toCharArray();
    }

    private ProcessingResult<Boolean> putSecrets() {
        char[] mongoDBAuthDataBase = null;
        char[] mongoDBAuthUser = null;
        char[] mongoDBAuthPwd = null;
        try {
            if (dataNode == null)
                return ProcessingResult.error(LogStatus.ERROR, "Cannot store MongoDB secrets because Vault data node is null.");

            mongoDBAuthDataBase = requireSecretChars(dataNode, "MONGO_DB_AUTH_DATA_BASE");
            mongoDBAuthUser = requireSecretChars(dataNode, "MONGO_DB_AUTH_USER");
            mongoDBAuthPwd = requireSecretChars(dataNode, "MONGO_DB_AUTH_PWD");

            if (mongoDBAuthDataBase == null || mongoDBAuthUser == null || mongoDBAuthPwd == null)
                return ProcessingResult.error(LogStatus.ERROR, "Cannot store MongoDB secrets because one or more secrets are missing.");

            LxSecretStoreInt secretManager = ModuleManager.getSecretManager();
            secretManager.put("MONGO_DB_AUTH_DATA_BASE", mongoDBAuthDataBase);
            secretManager.put("MONGO_DB_AUTH_USER", mongoDBAuthUser);
            secretManager.put("MONGO_DB_AUTH_PWD", mongoDBAuthPwd);

            return ProcessingResult.success(LogStatus.INFO, "MongoDB secrets were stored successfully.", true);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while storing MongoDB secrets.", e);
        }
        finally {
            // wipe every caller-owned secret array — put() stored defensive
            // copies, so zeroing here never corrupts the secret store; also
            // drop the parsed Vault payload, which still references the
            // immutable secret Strings, so this loader retains nothing
            if (mongoDBAuthDataBase != null)
                Arrays.fill(mongoDBAuthDataBase, '\0');
            if (mongoDBAuthUser != null)
                Arrays.fill(mongoDBAuthUser, '\0');
            if (mongoDBAuthPwd != null)
                Arrays.fill(mongoDBAuthPwd, '\0');
            this.dataNode = null;
        }
    }

    public ProcessingResult<Boolean> processing() {
        try {
            VaultModule vaultModule = ModuleManager.getVaultModule();
            if (vaultModule == null || !vaultModule.VAULT_USE)
                return ProcessingResult.success(LogStatus.INFO, "Additional secrets remote loading was skipped because Vault is disabled.", true);

            Boolean mongoDbAuth = MongoDBModule.config().getMongoDbAuth();
            if (mongoDbAuth == null || !mongoDbAuth)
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
