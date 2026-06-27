package bridge_db.additional_modules.configs;
// java
// spring
// core
// own

public class EndPoints_Configurations {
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
        
        // SERVICE REPORTS
    public static final String SERVICE_REPORTS_ROOT_END_POINT = "/service-reports";
            // GET
    public static final String SERVICE_REPORTS_END_POINT_EXIST_BY_ID = "/exist-by-id";
    public static final String SERVICE_REPORTS_END_POINT_GET_BY_ID = "/get-by-id";
    public static final String SERVICE_REPORTS_END_POINT_GET_OWNED_BY_ID = "/get-owned-by-id";
            // WRITE
    public static final String SERVICE_REPORTS_END_POINT_PLACE = "/place";
    public static final String SERVICE_REPORTS_END_POINT_REPLACE_BY_ID = "/replace-by-id";
    public static final String SERVICE_REPORTS_END_POINT_REPLACE_CONTENT_BY_ID = "/replace-content-by-id";
            // DELETE
    public static final String SERVICE_REPORTS_END_POINT_REMOVE_BY_ID = "/remove-by-id";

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
