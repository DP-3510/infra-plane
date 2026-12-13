package io.github.dp3510.infra_plane.tools;
// java
import java.util.List;
// mvn
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
// sdk
// own
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class BatchingSupportTest {

    @Test
    public void chunkRangesWithZeroSizeReturnsEmptyList() {
        ProcessingResult<List<int[]>> result = BatchingSupport.chunkRanges(0, 1000);

        assertTrue(result.getSuccess());
        assertNotNull(result.getData());
        assertEquals(0, result.getData().size());
    }

    @Test
    public void chunkRangesWithSizeEqualToBatchSizeReturnsSingleRange() {
        ProcessingResult<List<int[]>> result = BatchingSupport.chunkRanges(1000, 1000);

        assertTrue(result.getSuccess());
        assertEquals(1, result.getData().size());
        assertEquals(0, result.getData().get(0)[0]);
        assertEquals(1000, result.getData().get(0)[1]);
    }

    @Test
    public void chunkRangesWithExactMultipleReturnsFullChunks() {
        ProcessingResult<List<int[]>> result = BatchingSupport.chunkRanges(10, 5);

        assertTrue(result.getSuccess());
        assertEquals(2, result.getData().size());
        assertRange(result.getData().get(0), 0, 5);
        assertRange(result.getData().get(1), 5, 10);
    }

    @Test
    public void chunkRangesWithSizeSmallerThanBatchSizeReturnsSingleRange() {
        ProcessingResult<List<int[]>> result = BatchingSupport.chunkRanges(3, 1000);

        assertTrue(result.getSuccess());
        assertEquals(1, result.getData().size());
        assertRange(result.getData().get(0), 0, 3);
    }

    @Test
    public void chunkRangesWithBatchSizeGreaterThanSizeReturnsSingleRange() {
        ProcessingResult<List<int[]>> result = BatchingSupport.chunkRanges(7, 100);

        assertTrue(result.getSuccess());
        assertEquals(1, result.getData().size());
        assertRange(result.getData().get(0), 0, 7);
    }

    @Test
    public void chunkRangesWithRemainderCoversWholeRange() {
        ProcessingResult<List<int[]>> result = BatchingSupport.chunkRanges(7, 3);

        assertTrue(result.getSuccess());
        assertEquals(3, result.getData().size());
        assertRange(result.getData().get(0), 0, 3);
        assertRange(result.getData().get(1), 3, 6);
        assertRange(result.getData().get(2), 6, 7);
    }

    @Test
    public void chunkRangesWithNegativeSizeReturnsError() {
        ProcessingResult<List<int[]>> result = BatchingSupport.chunkRanges(-1, 1000);

        assertFalse(result.getSuccess());
    }

    @Test
    public void chunkRangesWithZeroBatchSizeReturnsError() {
        ProcessingResult<List<int[]>> result = BatchingSupport.chunkRanges(10, 0);

        assertFalse(result.getSuccess());
    }

    @Test
    public void chunkRangesWithNegativeBatchSizeReturnsError() {
        ProcessingResult<List<int[]>> result = BatchingSupport.chunkRanges(10, -5);

        assertFalse(result.getSuccess());
    }

    private static void assertRange(int[] range, int expectedStart, int expectedEnd) {
        assertEquals(expectedStart, range[0]);
        assertEquals(expectedEnd, range[1]);
    }
}
