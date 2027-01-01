package io.github.dp3510.infra_plane.models.universal;
// java
// mvn
// core
// sdk
// own

// request body of POST /infra-plane/universal/increment-field:
// {"id": "<document _id>", "field": "<field path>", "delta": <integral number>}
// the dataBaseName/collectionName namespace arrives as query params like
// every other universal endpoint. "field" is a BSON field path (top-level
// or dotted, e.g. "counter" or "stats.hits") that must not be "_id";
// "delta" must be an integral number — the response contract is the new
// value as a Long, so fractional deltas are rejected server-side
public class IncrementFieldRequest {
    // VARIABLES
    private String id;
    private String field;
    private Number delta;

    // CONSTRUCTORS
    public IncrementFieldRequest(

    ) {}

    public IncrementFieldRequest(
            String id,
            String field,
            Number delta) {
        this.id = id;
        this.field = field;
        this.delta = delta;
    }

    // GETTERS & SETTERS
    public String getId() { return this.id; }
    public void setId(String id) { this.id = id; }

    public String getField() { return this.field; }
    public void setField(String field) { this.field = field; }

    public Number getDelta() { return this.delta; }
    public void setDelta(Number delta) { this.delta = delta; }
}
