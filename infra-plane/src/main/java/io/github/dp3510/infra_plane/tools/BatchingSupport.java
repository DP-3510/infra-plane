package io.github.dp3510.infra_plane.tools;
// java
import java.util.ArrayList;
import java.util.List;
// mvn
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own

// pure helper that splits an index range [0, size) into [start, end) pairs of at
// most batchSize elements; no Spring, no Mongo imports, fully unit-testable
public final class BatchingSupport {
    // CONSTRUCTORS
    private BatchingSupport() {
    }

    // TOOLS
    public static ProcessingResult<List<int[]>> chunkRanges(
        int size,
        int batchSize
    ) {
        try {
            if (size < 0)
                return ProcessingResult.error(LogStatus.ERROR, "Variable [size] is negative.");

            if (batchSize <= 0)
                return ProcessingResult.error(LogStatus.ERROR, "Variable [batchSize] is not positive.");

            List<int[]> ranges = new ArrayList<>();

            for (int start = 0; start < size; start += batchSize) {
                int end = Math.min(start + batchSize, size);

                ranges.add(new int[]{start, end});
            }

            return ProcessingResult.success(LogStatus.INFO, "Ranges chunked successfully.", ranges);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while chunking ranges.", e);
        }
    }
}
