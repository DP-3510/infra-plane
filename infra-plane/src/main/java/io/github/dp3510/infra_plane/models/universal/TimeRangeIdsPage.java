package io.github.dp3510.infra_plane.models.universal;
// java
import java.util.List;
// mvn
// core
// sdk
// own

public class TimeRangeIdsPage {
    // VARIABLES
    private List<String> ids;
    private String nextCursor;
    private boolean hasMore;

    // CONSTRUCTORS
    public TimeRangeIdsPage(

    ) {}

    public TimeRangeIdsPage(
            List<String> ids,
            String nextCursor,
            boolean hasMore) {
        this.ids = ids;
        this.nextCursor = nextCursor;
        this.hasMore = hasMore;
    }

    // GETTERS & SETTERS
    public List<String> getIds() { return this.ids; }
    public void setIds(List<String> ids) { this.ids = ids; }

    public String getNextCursor() { return this.nextCursor; }
    public void setNextCursor(String nextCursor) { this.nextCursor = nextCursor; }

    public boolean getHasMore() { return this.hasMore; }
    public void setHasMore(boolean hasMore) { this.hasMore = hasMore; }
}
