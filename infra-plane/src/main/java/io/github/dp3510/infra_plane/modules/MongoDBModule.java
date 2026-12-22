package io.github.dp3510.infra_plane.modules;
// java
// mvn
// core
// own

// ATOMIC PUBLICATION HOLDER (st-03 additive phase, st-04 reader
// migration of concurrency-audit F2 / C2): the env loader assembles a
// candidate MongoDBConfig, validates it BEFORE publication, and
// publishes the whole MongoDBModuleState with ONE volatile write —
// readers can never observe a torn mix of old and new values during a
// [$ rb-modules] rebuild. STATE is initialized to the non-null
// empty() snapshot, so config()/state()/wereLoaded() are safe to call
// before the first publish: config() never returns null and its fields
// read null exactly like the pre-load statics did. The legacy public
// static fields were removed in st-04 (decision D11) — all readers go
// through the holder accessors; methods needing several fields must
// capture state()/config() ONCE per call for intra-call consistency.
public class MongoDBModule {

    private static volatile MongoDBModuleState STATE = MongoDBModuleState.empty();

    // GETTERS & PUBLISH
    // every accessor performs a single volatile read of STATE and returns
    // the immutable snapshot — callers needing several fields must capture
    // state()/config() ONCE per call for intra-call consistency
    public static MongoDBModuleState state() {
        return STATE;
    }

    public static MongoDBConfig config() {
        return STATE.getConfig();
    }

    public static boolean wereLoaded() {
        return STATE.getWereLoaded();
    }

    // single atomic publication point: a fully-constructed state becomes
    // visible to all threads at once; a null argument resets to empty()
    // rather than publishing a null holder
    public static void publish(
        MongoDBModuleState state
    ) {
        STATE = state != null ? state : MongoDBModuleState.empty();
    }
}
