package io.github.dp3510.infra_plane.modules;
// java
// mvn
// core
// own

// immutable publication unit of the MongoDB module state (st-03, additive
// phase of concurrency-audit F2 / C2): bundles the MongoDBConfig snapshot
// with the wereLoaded flag so MongoDBModule can publish the whole state with
// ONE volatile write instead of rewriting ~10 independent static fields
// field-by-field. Both fields are final — an instance is fully constructed
// before publication and can never be observed half-written. empty() is the
// mandatory non-null default: it carries a non-null MongoDBConfig whose
// fields are null (pre-load semantics) and wereLoaded=false, so readers can
// never see a null state or NPE on config field reads.
public class MongoDBModuleState {

    // VARIABLES
    private final MongoDBConfig CONFIG;
    private final boolean WERE_LOADED;

    // CONSTRUCTORS
    public MongoDBModuleState(
        MongoDBConfig config,
        boolean wereLoaded
    ) {
        // defensive: a null config degrades to the empty config so
        // getConfig() can never return null on a published state
        this.CONFIG = config != null ? config : new MongoDBConfig();
        this.WERE_LOADED = wereLoaded;
    }

    // FACTORIES
    // the never-null default state: empty config (all fields null) +
    // wereLoaded=false — identical observable semantics to the pre-load
    // static fields, and the value STATE is initialized with before the
    // first env load or a reset publish
    public static MongoDBModuleState empty() {
        return new MongoDBModuleState(new MongoDBConfig(), false);
    }

    // GETTERS
    public MongoDBConfig getConfig() { return this.CONFIG; }
    public boolean getWereLoaded() { return this.WERE_LOADED; }
}
