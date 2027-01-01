package io.github.dp3510.infra_plane.models.universal;
// java
import java.util.List;
// mvn
// core
// sdk
// own
import org.bson.Document;

public class TimeRangeDocumentsPage {
    // VARIABLES
    private List<Document> documents;
    private String nextCursor;
    private boolean hasMore;

    // CONSTRUCTORS
    public TimeRangeDocumentsPage(

    ) {}

    public TimeRangeDocumentsPage(
            List<Document> documents,
            String nextCursor,
            boolean hasMore) {
        this.documents = documents;
        this.nextCursor = nextCursor;
        this.hasMore = hasMore;
    }

    // GETTERS & SETTERS
    public List<Document> getDocuments() { return this.documents; }
    public void setDocuments(List<Document> documents) { this.documents = documents; }

    public String getNextCursor() { return this.nextCursor; }
    public void setNextCursor(String nextCursor) { this.nextCursor = nextCursor; }

    public boolean getHasMore() { return this.hasMore; }
    public void setHasMore(boolean hasMore) { this.hasMore = hasMore; }
}
