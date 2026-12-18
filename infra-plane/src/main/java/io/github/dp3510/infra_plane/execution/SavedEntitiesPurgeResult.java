package io.github.dp3510.infra_plane.execution;
// java
// mvn
// core
// own

// immutable result payload of a completed saved-entity purge run —
// WorkloadRunResult carries no payload, so the workload run id and the
// purged entry count travel together through SavedEntitiesExecutor
public final class SavedEntitiesPurgeResult {

    // VARIABLES
    private final String workloadRunId;
    private final long purgedElements;

    // CONSTRUCTORS
    public SavedEntitiesPurgeResult(
        String workloadRunId,
        long purgedElements
    ) {
        this.workloadRunId = workloadRunId;
        this.purgedElements = purgedElements;
    }

    // GETTERS
    public String getWorkloadRunId() { return this.workloadRunId; }
    public long getPurgedElements() { return this.purgedElements; }
}
