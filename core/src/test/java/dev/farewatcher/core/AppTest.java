package dev.farewatcher.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AppTest {

    @Test
    void versionIsSnapshot() {
        assertEquals("0.0.1-SNAPSHOT", App.version());
    }
}
