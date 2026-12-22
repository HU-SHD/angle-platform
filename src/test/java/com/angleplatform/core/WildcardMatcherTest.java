package com.angleplatform.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WildcardMatcherTest {

    @Test
    void matchesFileNamesAndRelativePaths() {
        assertTrue(WildcardMatcher.matches("node_modules", "node_modules", "frontend/node_modules"));
        assertTrue(WildcardMatcher.matches("*.log", "app.log", "logs/app.log"));
        assertTrue(WildcardMatcher.matches("**/tmp", "tmp", "tmp"));
        assertTrue(WildcardMatcher.matches("**/tmp", "tmp", "a/b/tmp"));
        assertTrue(WildcardMatcher.matches("src/*/generated", "generated", "src/main/generated"));
        assertFalse(WildcardMatcher.matches("*.log", "app.txt", "app.txt"));
        assertFalse(WildcardMatcher.matches("src/*/generated", "generated",
                "src/main/java/generated"));
    }
}
