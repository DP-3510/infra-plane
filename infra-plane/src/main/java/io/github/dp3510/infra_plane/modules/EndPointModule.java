package io.github.dp3510.infra_plane.modules;
// java
// mvn
// core
// own

public class EndPointModule {
    // END POINTS
    public static final String ROOT_END_POINT = "/infra-plane";

        // SERVICES
    public static final String SERVICES_ROOT_END_POINT = "/services";
    //public static final String SERVICES_STATUS_ENDPOINT = "/status";
                // READ
    public static final String SERVICES_EXIST_BY_ID_END_POINT = "/exist-by-id";
    public static final String SERVICES_FETCH_BY_ID_END_POINT = "/fetch-by-id";
                // WRITE
    public static final String SERVICES_PLACE_END_POINT = "/place";
    public static final String SERVICES_REPLACE_BY_ID_END_POINT = "/replace-by-id";
                // DELETE
    public static final String SERVICES_REMOVE_BY_ID_END_POINT = "/remove-by-id";

        // CONFIGS
    public static final String CONFIGS_ROOT_END_POINT = "/configs";
    //public static final String CONFIGS_ENDPOINT_STATUS = "/status";
                // READ
    public static final String CONFIGS_EXIST_BY_ID_END_POINT = "/exist-by-id";
    public static final String CONFIGS_FETCH_BY_ID_END_POINT = "/fetch-by-id";
    public static final String CONFIGS_FETCH_OWNED_BY_ID_END_POINT = "/fetch-owned-by-id";
    public static final String CONFIGS_FETCH_OWNED_END_POINT = "/fetch-owned-list";
                // WRITE
    public static final String CONFIGS_PLACE_END_POINT = "/place";
    public static final String CONFIGS_REPLACE_BY_ID_END_POINT = "/replace-by-id";
            // DELETE
    public static final String CONFIGS_REMOVE_BY_ID_END_POINT = "/remove-by-id";

        // TOKENS
    public static final String TOKENS_ROOT_ENDPOINT = "/tokens";
    //public static final String TOKENS_ENDPOINT_STATUS = "/status";
                // READ
    public static final String TOKENS_EXIST_BY_ID_END_POINT = "/exist-by-id";
    public static final String TOKENS_FETCH_BY_ID_END_POINT = "/fetch-by-id";
    public static final String TOKENS_APPROVE_ACCESS_TO_END_POINT_END_POINT = "/approve-access-to-end-point";
                // WRITE
    public static final String TOKENS_PLACE_END_POINT = "/place";
    public static final String TOKENS_REPLACE_BY_ID_END_POINT = "/replace-by-id";
                // DELETE                
    public static final String TOKENS_REMOVE_BY_ID_END_POINT = "/remove-by-id";
        
        // SERVICE REPORTS
    public static final String SERVICE_REPORTS_ROOT_END_POINT = "/service-reports";
            // GET
    public static final String SERVICE_REPORTS_EXIST_BY_ID_END_POINT = "/exist-by-id";
    public static final String SERVICE_REPORTS_FETCH_BY_ID_END_POINT = "/fetch-by-id";
    public static final String SERVICE_REPORTS_FETCH_OWNED_BY_ID_END_POINT = "/fetch-owned-by-id";
    public static final String SERVICE_REPORTS_FETCH_OWNED_LIST_END_POINT = "/fetch-owned-list";
            // WRITE
    public static final String SERVICE_REPORTS_PLACE_END_POINT = "/place";
    public static final String SERVICE_REPORTS_REPLACE_BY_ID_END_POINT = "/replace-by-id";
    public static final String SERVICE_REPORTS_REPLACE_CONTENT_BY_ID_END_POINT = "/replace-content-by-id";
            // DELETE
    public static final String SERVICE_REPORTS_REMOVE_BY_ID_END_POINT = "/remove-by-id";

        // UNIVERSAL 
    public static final String UNIVERSAL_ROOT_ENDPOINT = "/universal";
    //public static final String UNIVERSAL_ENDPOINT_STATUS = "/status";
        // GET
    public static final String UNIVERSAL_EXIST_BY_ID_END_POINT = "/exist-by-id";
    public static final String UNIVERSAL_EXIST_MANY_BY_ID_END_POINT = "/exist-many-by-id"; // new
    
    public static final String UNIVERSAL_FETCH_BY_ID_END_POINT = "/fetch-by-id";
    public static final String UNIVERSAL_FETCH_MANY_BY_ID_END_POINT = "/fetch-many-by-id"; // new
    public static final String UNIVERSAL_FETCH_IDS_BY_TIME_RANGE_END_POINT = "/fetch-ids-by-time-range"; // new
    public static final String UNIVERSAL_FETCH_DOCS_BY_TIME_RANGE_END_POINT = "/fetch-docs-by-time-range"; // new
    public static final String UNIVERSAL_COUNT_BY_TIME_RANGE_END_POINT = "/count-by-time-range"; // new — countDocuments over the same range filter as the time-range scans
    public static final String UNIVERSAL_FETCH_BINARY_END_POINT = "/fetch-binary"; // new — GridFS download, GET exception to the all-POST convention
    public static final String UNIVERSAL_FETCH_BINARY_METADATA_END_POINT = "/fetch-binary-metadata"; // new — GridFS file doc, no payload
    public static final String UNIVERSAL_EXIST_BINARY_BY_ID_END_POINT = "/exist-binary-by-id"; // new — GridFS existence probe
        // WRITE
    public static final String UNIVERSAL_PLACE_END_POINT = "/place";
    public static final String UNIVERSAL_PLACE_MANY_END_POINT = "/place-many"; // new
    public static final String UNIVERSAL_PLACE_BINARY_END_POINT = "/place-binary"; // new — GridFS upload, octet-stream body

    public static final String UNIVERSAL_REPLACE_BY_ID_END_POINT = "/replace-by-id";
    public static final String UNIVERSAL_REPLACE_MANY_BY_ID_END_POINT = "/replace-many-by-id"; // new
    public static final String UNIVERSAL_UPSERT_BY_ID_END_POINT = "/upsert-by-id"; // new — replaceOne upsert, single atomic round trip
    public static final String UNIVERSAL_INCREMENT_FIELD_END_POINT = "/increment-field"; // new — atomic $inc via findOneAndUpdate AFTER
    public static final String UNIVERSAL_CREATE_COLLECTION_END_POINT = "/create-collection"; // new — idempotent namespace provisioning, gated by the INFRA_PLANE_ADMIN_DATABASES env allowlist (not the per-collection ACL)
        // DELETE
    public static final String UNIVERSAL_REMOVE_BY_ID_END_POINT = "/remove-by-id";
    public static final String UNIVERSAL_REMOVE_MANY_BY_ID_END_POINT = "/remove-many-by-id"; // new
    public static final String UNIVERSAL_REMOVE_BINARY_END_POINT = "/remove-binary"; // new — GridFS delete
}
