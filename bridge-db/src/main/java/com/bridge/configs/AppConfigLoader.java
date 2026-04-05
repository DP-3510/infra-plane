package com.bridge.configs;

import com.bridge.tools.Parse;

public class AppConfigLoader {
    public static void load() {

        // SSL
        String PORT = System.getenv("PORT");
        AppConfig.PORT = Parse.port("PORT", PORT);

        String SSL_ENABLED = System.getenv("SSL_ENABLED");
        AppConfig.SSL_ENABLED = Parse.toBoolean("SSL_ENABLED", SSL_ENABLED);

        String SSL_CONTEXT = System.getenv("SSL_CONTEXT");
        AppConfig.SSL_CONTEXT = Parse.toString("SSL_CONTEXT", SSL_CONTEXT);

        String KEY_STORE_PATH = System.getenv("KEY_STORE_PATH");
        AppConfig.KEY_STORE_PATH = Parse.toString("KEY_STORE_PATH", KEY_STORE_PATH);

        String TRUST_STORE_PATH = System.getenv("TRUST_STORE_PATH");
        AppConfig.TRUST_STORE_PATH = Parse.toString("TRUST_STORE_PATH", TRUST_STORE_PATH);

        String KEY_STORE_TYPE = System.getenv("KEY_STORE_TYPE");
        AppConfig.KEY_STORE_TYPE = Parse.toString("KEY_STORE_TYPE", KEY_STORE_TYPE);

        String TRUST_STORE_TYPE = System.getenv("TRUST_STORE_TYPE");
        AppConfig.TRUST_STORE_TYPE = Parse.toString("TRUST_STORE_TYPE", TRUST_STORE_TYPE);

        String KEY_STORE_ALIAS = System.getenv("KEY_STORE_ALIAS");
        AppConfig.KEY_STORE_ALIAS = Parse.toString("KEY_STORE_ALIAS", KEY_STORE_ALIAS);

        String TRUST_STORE_ALIAS = System.getenv("TRUST_STORE_ALIAS");
        AppConfig.TRUST_STORE_ALIAS = Parse.toString("TRUST_STORE_ALIAS", TRUST_STORE_ALIAS);

        // VAULT
        String VAULT_USE = System.getenv("VAULT_USE");
        AppConfig.VAULT_USE = Parse.toBoolean("VAULT_USE", VAULT_USE);

        if (AppConfig.VAULT_USE) {
            String VAULT_CONNECTION_TIMEOUT = System.getenv("VAULT_CONNECTION_TIMEOUT");
            AppConfig.VAULT_CONNECTION_TIMEOUT = Parse.toInt("VAULT_CONNECTION_TIMEOUT", VAULT_CONNECTION_TIMEOUT);

            String VAULT_PROTO = System.getenv("VAULT_PROTO");
            AppConfig.VAULT_PROTO = Parse.toString("VAULT_PROTO", VAULT_PROTO);

            String VAULT_HOST = System.getenv("VAULT_HOST");
            AppConfig.VAULT_HOST = Parse.toString("VAULT_HOST", VAULT_HOST);

            String VAULT_PORT = System.getenv("VAULT_PORT");
            AppConfig.VAULT_PORT = Parse.port("VAULT_PORT", VAULT_PORT);

            String VAULT_SECRET_PATH = System.getenv("VAULT_SECRET_PATH");
            AppConfig.VAULT_SECRET_PATH = Parse.toCharArray("VAULT_SECRET_PATH", VAULT_SECRET_PATH);

            String VAULT_SECRET_TOKEN = System.getenv("VAULT_SECRET_TOKEN");
            AppConfig.VAULT_SECRET_TOKEN = Parse.toCharArray("VAULT_SECRET_TOKEN", VAULT_SECRET_TOKEN);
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
    }
}
