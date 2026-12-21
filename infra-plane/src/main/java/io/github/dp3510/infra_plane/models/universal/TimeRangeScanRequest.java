package io.github.dp3510.infra_plane.models.universal;
// java
// mvn
// core
// sdk
// own

public class TimeRangeScanRequest {
    // VARIABLES
    private String timeField;
    private Long fromInclusive;
    private Long toExclusive;
    private Integer limit;
    private String cursor;

    // CONSTRUCTORS
    public TimeRangeScanRequest(

    ) {}

    public TimeRangeScanRequest(
            String timeField,
            Long fromInclusive,
            Long toExclusive,
            Integer limit,
            String cursor) {
        this.timeField = timeField;
        this.fromInclusive = fromInclusive;
        this.toExclusive = toExclusive;
        this.limit = limit;
        this.cursor = cursor;
    }

    // GETTERS & SETTERS
    public String getTimeField() { return this.timeField; }
    public void setTimeField(String timeField) { this.timeField = timeField; }

    public Long getFromInclusive() { return this.fromInclusive; }
    public void setFromInclusive(Long fromInclusive) { this.fromInclusive = fromInclusive; }

    public Long getToExclusive() { return this.toExclusive; }
    public void setToExclusive(Long toExclusive) { this.toExclusive = toExclusive; }

    public Integer getLimit() { return this.limit; }
    public void setLimit(Integer limit) { this.limit = limit; }

    public String getCursor() { return this.cursor; }
    public void setCursor(String cursor) { this.cursor = cursor; }
}
