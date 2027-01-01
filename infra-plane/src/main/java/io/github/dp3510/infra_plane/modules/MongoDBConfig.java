package io.github.dp3510.infra_plane.modules;
// java
// mvn
// core
// own

// immutable snapshot of the MongoDB connection configuration published by
// MongoDBModule_EnvLoader (st-03, additive phase of concurrency-audit F2 / C2):
// the 9 connection values formerly held in MongoDBModule's public static
// fields (the 10th legacy value, WERE_LOADED, travels in MongoDBModuleState),
// captured once at load time so a published instance can never be torn by a
// concurrent $ rb-modules rebuild. Fields stay null/default exactly like the
// pre-load statics did — a config built with defaults preserves the
// WERE_LOADED=false "not loaded" semantics; readers must check
// MongoDBModule.wereLoaded()/state().getWereLoaded() before trusting values.
// There are no setters: a new load publishes a NEW MongoDBConfig through a
// new MongoDBModuleState, never mutates this one.
public class MongoDBConfig {

    // VARIABLES
    private final Boolean MONGO_DB_USE;
    private final String MONGO_DB_HOST;
    private final Integer MONGO_DB_PORT;
    private final Boolean MONGO_DB_AUTH;
    private final String INFRASTRUCTURE_DATA_BASE_NAME;
    private final String SERVICES_COLLECTION_NAME;
    private final String CONFIGS_COLLECTION_NAME;
    private final String SERVICES_REPORTS_COLLECTION_NAME;
    private final String TOKENS_COLLECTION_NAME;

    // CONSTRUCTORS
    // no-arg ctor: the empty/unloaded config — every field null, mirroring
    // the pre-load state of the legacy static fields; used by
    // MongoDBModuleState.empty() as the never-null default
    public MongoDBConfig(
    ) {
        this(null, null, null, null, null, null, null, null, null);
    }

    // full ctor: every value explicit; the loader assembles the candidate
    // from parsed env results and validates it BEFORE publishing
    public MongoDBConfig(
        Boolean mongoDbUse,
        String mongoDbHost,
        Integer mongoDbPort,
        Boolean mongoDbAuth,
        String infrastructureDataBaseName,
        String servicesCollectionName,
        String configsCollectionName,
        String servicesReportsCollectionName,
        String tokensCollectionName
    ) {
        this.MONGO_DB_USE = mongoDbUse;
        this.MONGO_DB_HOST = mongoDbHost;
        this.MONGO_DB_PORT = mongoDbPort;
        this.MONGO_DB_AUTH = mongoDbAuth;
        this.INFRASTRUCTURE_DATA_BASE_NAME = infrastructureDataBaseName;
        this.SERVICES_COLLECTION_NAME = servicesCollectionName;
        this.CONFIGS_COLLECTION_NAME = configsCollectionName;
        this.SERVICES_REPORTS_COLLECTION_NAME = servicesReportsCollectionName;
        this.TOKENS_COLLECTION_NAME = tokensCollectionName;
    }

    // GETTERS
    public Boolean getMongoDbUse() { return this.MONGO_DB_USE; }
    public String getMongoDbHost() { return this.MONGO_DB_HOST; }
    public Integer getMongoDbPort() { return this.MONGO_DB_PORT; }
    public Boolean getMongoDbAuth() { return this.MONGO_DB_AUTH; }
    public String getInfrastructureDataBaseName() { return this.INFRASTRUCTURE_DATA_BASE_NAME; }
    public String getServicesCollectionName() { return this.SERVICES_COLLECTION_NAME; }
    public String getConfigsCollectionName() { return this.CONFIGS_COLLECTION_NAME; }
    public String getServicesReportsCollectionName() { return this.SERVICES_REPORTS_COLLECTION_NAME; }
    public String getTokensCollectionName() { return this.TOKENS_COLLECTION_NAME; }
}
