package com.bridge.configs;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import java.net.http.HttpClient;

public class AppConfig {
    
    public static final String APP_NAME = "bridge-db";
    
    // HTTP
    public static HttpClient HTTP_CLIENT;
    public static int PORT;
    public static int CONNECTION_TIMEOUT_S;

    // SSL
    public static boolean SSL_ENABLED;
    public static boolean mTLS_ENABLED;
    
    public static String SSL_CONTEXT_NAME;
    public static String TLS_VERSION;
    
    public static String KEY_STORE_PATH;
    public static String KEY_STORE_TYPE;
    public static String KEY_STORE_ALIAS;    

    public static String TRUST_STORE_PATH;
    public static String TRUST_STORE_TYPE;
    public static String TRUST_STORE_ALIAS;

    public static SSLContext SSL_CONTEXT;
    public static SSLParameters SSL_PARAMETERS;

    // VAULT
    public static boolean VAULT_USE;
    public static int VAULT_CONNECTION_TIMEOUT_S;

    public static String VAULT_PROTO;
    public static String VAULT_HOST;
    public static int VAULT_PORT;

    public static String VAULT_TLS_VERSION;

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
    public static final String SERVICES_ENDPOINT_EXIST = "/exist-by-id";
    public static final String SERVICES_ENDPOINT_GET_BY_ID = "/get-by-id";

                // WRITE
    public static final String SERVICES_ENDPOINT_CREATE = "/save";
    public static final String SERVICES_ENDPOINT_UPDATE = "/update-by-id";

                // DELETE
    public static final String SERVICES_ENDPOINT_DELETE_BY_ID = "/delete-by-id";

        // CONFIGS
    public static final String CONFIGS_ROOT_ENDPOINT = "/configs";
    public static final String CONFIGS_ENDPOINT_STATUS = "/status";

                // READ
    public static final String CONFIGS_ENDPOINT_EXIST = "/exist-by-id";
    public static final String CONFIGS_ENDPOINT_GET_BY_ID = "/get-by-id";
    public static final String CONFIGS_ENDPOINT_GET_ALL = "/get-all";
    public static final String CONFIGS_ENDPOINT_GET_OWNED_BY_ID = "/get-owned-by-id";
    public static final String CONFIGS_ENDPOINT_GET_OWNED = "/get-owned-list";

                // WRITE
    public static final String CONFIGS_ENDPOINT_CREATE = "/save";
    public static final String CONFIGS_ENDPOINT_UPDATE = "/update-by-id";

                // DELETE
    public static final String CONFIGS_ENDPOINT_DELETE_BY_ID = "/delete-by-id";

        // TOKENS
    public static final String TOKENS_ROOT_ENDPOINT = "/tokens";
    public static final String TOKENS_ENDPOINT_STATUS = "/status";
                // READ
    public static final String TOKENS_ENDPOINT_EXIST = "/exist-by-id";
    public static final String TOKENS_ENDPOINT_GET_BY_ID = "/get-by-id";
    public static final String TOKENS_ENDPOINT_GET_ALL = "/get-all";
    public static final String TOKENS_ENDPOINT_APPROVE_ACCESS_TO_END_POINT = "/approve-access-to-end-point";
                // WRITE
    public static final String TOKENS_ENDPOINT_CREATE = "/save";
    public static final String TOKENS_ENDPOINT_UPDATE = "/update-by-id";
                // DELETE
    public static final String TOKENS_ENDPOINT_DELETE_BY_ID = "/delete-by-id";

        // UNIVERSAL 
    public static final String UNIVERSAL_ROOT_ENDPOINT = "/any-db-collection";
    public static final String UNIVERSAL_ENDPOINT_STATUS = "/status";
            // GET
    public static final String UNIVERSAL_ENDPOINT_EXIST = "/exist-by-id";
    public static final String UNIVERSAL_ENDPOINT_GET_BY_ID = "/get-by-id";
    public static final String UNIVERSAL_ENDPOINT_GET_ALL = "/get-all";
            // WRITE
    public static final String UNIVERSAL_ENDPOINT_ADD_DATA = "/save";
    public static final String UNIVERSAL_ENDPOINT_UPDATE_DATA = "/update-by-id";

            // DELETE
    public static final String UNIVERSAL_ENDPOINT_DELETE_BY_ID = "/delete-by-id";
}   
