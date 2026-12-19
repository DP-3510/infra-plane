package io.github.dp3510.infra_plane.tools;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class AuthHashSupportTest {

    @Test
    public void hashAuthClearKeyProducesKnownSha256() {
        ProcessingResult<String> result = AuthHashSupport.hashAuthClearKey("abc");

        assertTrue(result.getSuccess());
        assertNotNull(result.getData());
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", result.getData());
    }

    @Test
    public void hashAuthClearKeyIsDeterministic() {
        ProcessingResult<String> firstResult = AuthHashSupport.hashAuthClearKey("clear-key-123");
        ProcessingResult<String> secondResult = AuthHashSupport.hashAuthClearKey("clear-key-123");

        assertTrue(firstResult.getSuccess());
        assertTrue(secondResult.getSuccess());
        assertEquals(firstResult.getData(), secondResult.getData());
    }

    @Test
    public void hashAuthClearKeyProducesDifferentHashesForDifferentKeys() {
        ProcessingResult<String> firstResult = AuthHashSupport.hashAuthClearKey("key-one");
        ProcessingResult<String> secondResult = AuthHashSupport.hashAuthClearKey("key-two");

        assertTrue(firstResult.getSuccess());
        assertTrue(secondResult.getSuccess());
        assertFalse(firstResult.getData().equals(secondResult.getData()));
    }

    @Test
    public void hashAuthClearKeyRejectsNull() {
        ProcessingResult<String> result = AuthHashSupport.hashAuthClearKey(null);

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void hashAuthClearKeyRejectsEmpty() {
        ProcessingResult<String> result = AuthHashSupport.hashAuthClearKey("");

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void hashHeaderValueProducesSameHashAsAuthClearKey() {
        ProcessingResult<String> headerResult = AuthHashSupport.hashHeaderValue("same-value", "header-name");
        ProcessingResult<String> keyResult = AuthHashSupport.hashAuthClearKey("same-value");

        assertTrue(headerResult.getSuccess());
        assertTrue(keyResult.getSuccess());
        assertEquals(keyResult.getData(), headerResult.getData());
    }

    @Test
    public void hashHeaderValueProducesKnownSha256() {
        ProcessingResult<String> result = AuthHashSupport.hashHeaderValue("abc", "id");

        assertTrue(result.getSuccess());
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", result.getData());
    }

    @Test
    public void hashHeaderValueRejectsNull() {
        ProcessingResult<String> result = AuthHashSupport.hashHeaderValue(null, "id");

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void hashHeaderValueRejectsEmpty() {
        ProcessingResult<String> result = AuthHashSupport.hashHeaderValue("", "id");

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void compareAuthHashesIdenticalHashesMatch() {
        ProcessingResult<Boolean> result = AuthHashSupport.compareAuthHashes(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        );

        assertTrue(result.getSuccess());
        assertTrue(result.getData());
    }

    @Test
    public void compareAuthHashesDifferentHashesDoNotMatch() {
        ProcessingResult<String> firstResult = AuthHashSupport.hashAuthClearKey("key-one");
        ProcessingResult<String> secondResult = AuthHashSupport.hashAuthClearKey("key-two");
        ProcessingResult<Boolean> result = AuthHashSupport.compareAuthHashes(firstResult.getData(), secondResult.getData());

        assertTrue(result.getSuccess());
        assertFalse(result.getData());
    }

    @Test
    public void compareAuthHashesRejectsNullStoredHash() {
        ProcessingResult<Boolean> result = AuthHashSupport.compareAuthHashes(
            null,
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        );

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void compareAuthHashesRejectsNullRequestHash() {
        ProcessingResult<Boolean> result = AuthHashSupport.compareAuthHashes(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            null
        );

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void compareAuthHashesRejectsEmptyStoredHash() {
        ProcessingResult<Boolean> result = AuthHashSupport.compareAuthHashes(
            "",
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        );

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void compareAuthHashesRejectsEmptyRequestHash() {
        ProcessingResult<Boolean> result = AuthHashSupport.compareAuthHashes(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            ""
        );

        assertFalse(result.getSuccess());
        assertNull(result.getData());
    }

    @Test
    public void compareAuthHashesDifferentLengthsDoNotMatch() {
        ProcessingResult<Boolean> result = AuthHashSupport.compareAuthHashes(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            "abc"
        );

        assertTrue(result.getSuccess());
        assertFalse(result.getData());
    }

    @Test
    public void compareAuthHashesNonHexStringsOfEqualLengthDoNotMatch() {
        ProcessingResult<Boolean> result = AuthHashSupport.compareAuthHashes(
            "gggggggggggggggggggggggggggggggggggggggggggggggggggggggggggggggg",
            "zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz"
        );

        assertTrue(result.getSuccess());
        assertFalse(result.getData());
    }
}
