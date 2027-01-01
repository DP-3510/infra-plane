package io.github.dp3510.infra_plane.models.universal;
// java
import java.io.InputStream;
// mvn
// core
// own

// streamed payload of a universal GridFS binary artifact: the open
// GridFSDownloadStream (an InputStream the caller MUST close), the
// caller-facing artifact id, the stored byte length and the optional
// contentType recorded at place-binary time. Carries no buffered
// payload — RAM stays O(chunk) end to end
public class BinaryArtifactDownload {

    // VARIABLES
    private final String artifactId;
    private final InputStream content;
    private final long contentLength;
    private final String contentType;

    // CONSTRUCTORS
    public BinaryArtifactDownload(
        String artifactId,
        InputStream content,
        long contentLength,
        String contentType
    ) {
        this.artifactId = artifactId;
        this.content = content;
        this.contentLength = contentLength;
        this.contentType = contentType;
    }

    // GETTERS & SETTERS
    public String getArtifactId() { return this.artifactId; }
    public InputStream getContent() { return this.content; }
    public long getContentLength() { return this.contentLength; }
    public String getContentType() { return this.contentType; }
}
