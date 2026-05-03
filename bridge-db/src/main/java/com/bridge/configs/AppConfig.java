package com.bridge.configs;

public class AppConfig {
    // SSL
    public static int PORT;

    public static boolean SSL_ENABLED;
    public static String SSL_CONTEXT;

    public static String KEY_STORE_PATH;
    public static String TRUST_STORE_PATH;

    public static String KEY_STORE_TYPE;
    public static String TRUST_STORE_TYPE;

    public static String KEY_STORE_ALIAS;
    public static String TRUST_STORE_ALIAS;

    // VAULT
    public static boolean VAULT_USE;
    public static int VAULT_CONNECTION_TIMEOUT;

    public static String VAULT_PROTO;
    public static String VAULT_HOST;
    public static int VAULT_PORT;

    // MONGO-DB
    public static String MONGO_HOST;
    public static int MONGO_PORT;

    public static String MONGO_AUTH_DATA_BASE;
    public static String MONGO_AUTH_USER;

    // DATABASES
    public static String INFRASTRUCTURE_DATA_BASE;

    // COLLECTIONS
    public static String SERVICES_COLLECTION_NAME;
    public static String CONFIGS_COLLECTION_NAME;
    public static String TOKENS_COLLECTION_NAME;

    // END POINTS
    public static final String ROOT_ENDPOINT = "/bridge";

        // SERVICES
    public static final String SERVICES_ROOT_ENDPOINT = "/services";
    public static final String SERVICES_ENDPOINT_STATUS = "/status";

                // READ
    public static final String SERVICES_ENDPOINT_EXIST = "/exist";
    public static final String SERVICES_ENDPOINT_GET_BY_ID = "/service";

                // WRITE
    public static final String SERVICES_ENDPOINT_CREATE = "/create";
    public static final String SERVICES_ENDPOINT_UPDATE = "/update";

                // DELETE
    public static final String SERVICES_ENDPOINT_DELETE_BY_ID = "/delete";

        // CONFIGS
    public static final String CONFIGS_ROOT_ENDPOINT = "/configs-of-services";
    public static final String CONFIGS_ENDPOINT_STATUS = "/status";

                // READ
    public static final String CONFIGS_ENDPOINT_EXIST = "/exist";
    public static final String CONFIGS_ENDPOINT_GET_BY_ID = "/config";
    public static final String CONFIGS_ENDPOINT_GET_ALL = "/configs";
    public static final String CONFIGS_ENDPOINT_GET_OWNED = "/owned-configs";

                // WRITE
    public static final String CONFIGS_ENDPOINT_CREATE = "/create";
    public static final String CONFIGS_ENDPOINT_UPDATE = "/update";

                // DELETE
    public static final String CONFIGS_ENDPOINT_DELETE_BY_ID = "/delete";

        // TOKENS
    public static final String TOKENS_ROOT_ENDPOINT = "/tokens";
    public static final String TOKENS_ENDPOINT_STATUS = "/status";
                // READ
    public static final String TOKENS_ENDPOINT_EXIST = "/exist";
    public static final String TOKENS_ENDPOINT_GET_BY_ID = "/token";
    public static final String TOKENS_ENDPOINT_GET_ALL = "/tokens";
    public static final String TOKENS_ENDPOINT_APPROVE_ACCESS_TO_END_POINT = "/approve-access-to-end-point";
                // WRITE
    //public static final String TOKENS_ENDPOINT_CREATE = "/create";
    //public static final String TOKENS_ENDPOINT_UPDATE = "/update";
                // DELETE
    public static final String TOKENS_ENDPOINT_DELETE_BY_ID = "/delete";

        // UNIVERSAL 
    public static final String UNIVERSAL_ROOT_ENDPOINT = "/universal-db-collections";
    public static final String UNIVERSAL_ENDPOINT_STATUS = "/universal-db-collections-status";
            // GET
    public static final String UNIVERSAL_ENDPOINT_EXIST = "/exist-data-by-id";
    public static final String UNIVERSAL_ENDPOINT_GET_BY_ID = "/get-data-by-id";
    public static final String UNIVERSAL_ENDPOINT_GET_ALL = "/get-all-data";
            // WRITE
    public static final String UNIVERSAL_ENDPOINT_ADD_DATA = "/add-data";
    public static final String UNIVERSAL_ENDPOINT_UPDATE_DATA = "/update-data-by-id";

            // DELETE
    public static final String UNIVERSAL_ENDPOINT_DELETE_BY_ID = "/delete-data-by-id";
}   
