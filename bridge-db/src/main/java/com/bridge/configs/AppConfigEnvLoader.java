package com.bridge.configs;

import com.bridge.tools.Parse;

public class AppConfigEnvLoader {
    public static void load() {
        // HTTP
        String PORT = System.getenv("PORT");
        AppConfig.PORT = Parse.port("PORT", PORT);

        String CONNECTION_TIMEOUT_S = System.getenv("CONNECTION_TIMEOUT_S");
        AppConfig.CONNECTION_TIMEOUT_S = Parse.toInt("CONNECTION_TIMEOUT_S", CONNECTION_TIMEOUT_S);
        
        // SSL
        String SSL_ENABLED = System.getenv("SSL_ENABLED");
        AppConfig.SSL_ENABLED = Parse.toBoolean("SSL_ENABLED", SSL_ENABLED);

        if (AppConfig.SSL_ENABLED) {
            String mTLS_ENABLED = System.getenv("mTLS_ENABLED");
            AppConfig.mTLS_ENABLED = Parse.toBoolean("mTLS_ENABLED", mTLS_ENABLED);

            String SSL_CONTEXT_NAME = System.getenv("SSL_CONTEXT_NAME");
            AppConfig.SSL_CONTEXT_NAME = Parse.toString("SSL_CONTEXT_NAME", SSL_CONTEXT_NAME);

            String TLS_VERSION = System.getenv("TLS_VERSION");
            AppConfig.TLS_VERSION = Parse.toString("TLS_VERSION", TLS_VERSION);

            // KEY STORE
            String KEY_STORE_PATH = System.getenv("KEY_STORE_PATH");
            AppConfig.KEY_STORE_PATH = Parse.toString("KEY_STORE_PATH", KEY_STORE_PATH);

            String KEY_STORE_TYPE = System.getenv("KEY_STORE_TYPE");
            AppConfig.KEY_STORE_TYPE = Parse.toString("KEY_STORE_TYPE", KEY_STORE_TYPE);

            String KEY_STORE_ALIAS = System.getenv("KEY_STORE_ALIAS");
            AppConfig.KEY_STORE_ALIAS = Parse.toString("KEY_STORE_ALIAS", KEY_STORE_ALIAS);

            // TRUST STORE
            String TRUST_STORE_PATH = System.getenv("TRUST_STORE_PATH");
            AppConfig.TRUST_STORE_PATH = Parse.toString("TRUST_STORE_PATH", TRUST_STORE_PATH);
            
            String TRUST_STORE_TYPE = System.getenv("TRUST_STORE_TYPE");
            AppConfig.TRUST_STORE_TYPE = Parse.toString("TRUST_STORE_TYPE", TRUST_STORE_TYPE);

            String TRUST_STORE_ALIAS = System.getenv("TRUST_STORE_ALIAS");
            AppConfig.TRUST_STORE_ALIAS = Parse.toString("TRUST_STORE_ALIAS", TRUST_STORE_ALIAS);
        }

        // VAULT
        String VAULT_USE = System.getenv("VAULT_USE");
        AppConfig.VAULT_USE = Parse.toBoolean("VAULT_USE", VAULT_USE);

        if (AppConfig.VAULT_USE) {
            String VAULT_CONNECTION_TIMEOUT_S = System.getenv("VAULT_CONNECTION_TIMEOUT_S");
            AppConfig.VAULT_CONNECTION_TIMEOUT_S = Parse.toInt("VAULT_CONNECTION_TIMEOUT_S", VAULT_CONNECTION_TIMEOUT_S);

            String VAULT_PROTO = System.getenv("VAULT_PROTO");
            AppConfig.VAULT_PROTO = Parse.toString("VAULT_PROTO", VAULT_PROTO);

            String VAULT_HOST = System.getenv("VAULT_HOST");
            AppConfig.VAULT_HOST = Parse.toString("VAULT_HOST", VAULT_HOST);

            String VAULT_PORT = System.getenv("VAULT_PORT");
            AppConfig.VAULT_PORT = Parse.port("VAULT_PORT", VAULT_PORT);
            
            String VAULT_TLS_VERSION = System.getenv("VAULT_TLS_VERSION");
            AppConfig.VAULT_TLS_VERSION = Parse.toString("VAULT_TLS_VERSION", VAULT_TLS_VERSION);
        }

        // MONGO-DB
        String MONGO_HOST = System.getenv("MONGO_HOST");
        AppConfig.MONGO_HOST = Parse.toString("MONGO_HOST", MONGO_HOST);

        String MONGO_PORT = System.getenv("MONGO_PORT");
        AppConfig.MONGO_PORT = Parse.port("MONGO_PORT", MONGO_PORT);

        String MONGO_AUTH_DATA_BASE = System.getenv("MONGO_AUTH_DATA_BASE");
        AppConfig.MONGO_AUTH_DATA_BASE = Parse.toString("MONGO_AUTH_DATA_BASE", MONGO_AUTH_DATA_BASE);

        String MONGO_AUTH_USER = System.getenv("MONGO_AUTH_USER");
        AppConfig.MONGO_AUTH_USER = Parse.toString("MONGO_AUTH_USER", MONGO_AUTH_USER);

        // DATABASES
        String INFRASTRUCTURE_DATA_BASE = System.getenv("INFRASTRUCTURE_DATA_BASE");
        AppConfig.INFRASTRUCTURE_DATA_BASE = Parse.toString("INFRASTRUCTURE_DATA_BASE", INFRASTRUCTURE_DATA_BASE);

        // COLLECTIONS
        String SERVICES_COLLECTION_NAME = System.getenv("SERVICES_COLLECTION_NAME");
        AppConfig.SERVICES_COLLECTION_NAME = Parse.toString("SERVICES_COLLECTION_NAME", SERVICES_COLLECTION_NAME);

        String CONFIGS_COLLECTION_NAME = System.getenv("CONFIGS_COLLECTION_NAME");
        AppConfig.CONFIGS_COLLECTION_NAME = Parse.toString("CONFIGS_COLLECTION_NAME", CONFIGS_COLLECTION_NAME);

        String TOKENS_COLLECTION_NAME = System.getenv("TOKENS_COLLECTION_NAME");
        AppConfig.TOKENS_COLLECTION_NAME = Parse.toString("TOKENS_COLLECTION_NAME", TOKENS_COLLECTION_NAME);
    }
}
