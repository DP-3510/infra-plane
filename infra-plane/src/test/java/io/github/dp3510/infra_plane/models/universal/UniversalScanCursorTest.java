package io.github.dp3510.infra_plane.models.universal;
// java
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

public class UniversalScanCursorTest {

    @Test
    public void encodeDecodeRoundTripsTimeAndId() {
        ProcessingResult<String> encodeResult = UniversalScanCursor.encode(1735689600000000L, "trade-123");

        assertTrue(encodeResult.getSuccess());
        assertNotNull(encodeResult.getData());

        ProcessingResult<UniversalScanCursor> decodeResult = UniversalScanCursor.decode(encodeResult.getData());

        assertTrue(decodeResult.getSuccess());
        assertEquals(1735689600000000L, decodeResult.getData().getLastTimeUs());
        assertEquals("trade-123", decodeResult.getData().getLastId());
    }

    @Test
    public void encodeDecodeRoundTripsIdContainingColon() {
        ProcessingResult<String> encodeResult = UniversalScanCursor.encode(42L, "ns:col:doc:1");

        assertTrue(encodeResult.getSuccess());

        ProcessingResult<UniversalScanCursor> decodeResult = UniversalScanCursor.decode(encodeResult.getData());

        assertTrue(decodeResult.getSuccess());
        assertEquals(42L, decodeResult.getData().getLastTimeUs());
        assertEquals("ns:col:doc:1", decodeResult.getData().getLastId());
    }

    @Test
    public void encodeDecodeRoundTripsMaxLongTime() {
        ProcessingResult<String> encodeResult = UniversalScanCursor.encode(Long.MAX_VALUE, "x");

        assertTrue(encodeResult.getSuccess());

        ProcessingResult<UniversalScanCursor> decodeResult = UniversalScanCursor.decode(encodeResult.getData());

        assertTrue(decodeResult.getSuccess());
        assertEquals(Long.MAX_VALUE, decodeResult.getData().getLastTimeUs());
        assertEquals("x", decodeResult.getData().getLastId());
    }

    @Test
    public void decodeRejectsNullAndEmptyCursor() {
        assertFalse(UniversalScanCursor.decode(null).getSuccess());
        assertFalse(UniversalScanCursor.decode("").getSuccess());
    }

    @Test
    public void decodeRejectsNonBase64UrlInput() {
        assertFalse(UniversalScanCursor.decode("!!!not-base64!!!").getSuccess());
        assertFalse(UniversalScanCursor.decode("a b c").getSuccess());
    }

    @Test
    public void decodeRejectsPayloadWithoutColon() {
        String cursor = java.util.Base64.getUrlEncoder().encodeToString("12345".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        assertFalse(UniversalScanCursor.decode(cursor).getSuccess());
    }

    @Test
    public void decodeRejectsNonNumericTimePart() {
        String cursor = java.util.Base64.getUrlEncoder().encodeToString("abc:id".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        assertFalse(UniversalScanCursor.decode(cursor).getSuccess());
    }

    @Test
    public void decodeRejectsEmptyTimePartAndEmptyIdPart() {
        String emptyTime = java.util.Base64.getUrlEncoder().encodeToString(":id".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String emptyId = java.util.Base64.getUrlEncoder().encodeToString("123:".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        assertFalse(UniversalScanCursor.decode(emptyTime).getSuccess());
        assertFalse(UniversalScanCursor.decode(emptyId).getSuccess());
    }

    @Test
    public void encodeRejectsNullOrEmptyId() {
        assertFalse(UniversalScanCursor.encode(1L, null).getSuccess());
        assertFalse(UniversalScanCursor.encode(1L, "").getSuccess());
    }

    @Test
    public void isStrictlyAfterFollowsTotalOrder() {
        ProcessingResult<UniversalScanCursor> decodeResult = UniversalScanCursor.decode(UniversalScanCursor.encode(100L, "m").getData());
        UniversalScanCursor cursor = decodeResult.getData();

        // later time always resumes
        assertTrue(cursor.isStrictlyAfter(101L, "a"));
        assertTrue(cursor.isStrictlyAfter(200L, "zzz-before-m"));
        // earlier time never resumes
        assertFalse(cursor.isStrictlyAfter(99L, "zzz"));
        // same time: strictly greater _id resumes
        assertTrue(cursor.isStrictlyAfter(100L, "n"));
        assertTrue(cursor.isStrictlyAfter(100L, "m:x"));
        // same time: equal or smaller _id does not resume
        assertFalse(cursor.isStrictlyAfter(100L, "m"));
        assertFalse(cursor.isStrictlyAfter(100L, "l"));
        assertFalse(cursor.isStrictlyAfter(100L, null));
    }
}
