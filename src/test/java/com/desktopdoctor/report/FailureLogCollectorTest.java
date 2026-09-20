package com.desktopdoctor.report;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class FailureLogCollectorTest {

    @Test
    void parsesWellFormedLine() {
        String line = "2026-09-20T10:15:30.0000000+00:00~~Disk~~7~~Error~~The device had a bad block.";
        Optional<FailureLogEntry> parsed = FailureLogCollector.parseLine(line);

        assertTrue(parsed.isPresent());
        assertEquals("Disk", parsed.get().source());
        assertEquals("7", parsed.get().eventId());
        assertEquals("Error", parsed.get().level());
        assertEquals("The device had a bad block.", parsed.get().message());
    }

    @Test
    void keepsDelimiterLookalikesInsideMessageIntact() {
        String line = "2026-09-20T10:15:30.0000000+00:00~~Kernel-Power~~41~~Critical~~Path was C:~~temp~~x, retrying.";
        Optional<FailureLogEntry> parsed = FailureLogCollector.parseLine(line);

        assertTrue(parsed.isPresent());
        assertEquals("Path was C:~~temp~~x, retrying.", parsed.get().message());
    }

    @Test
    void rejectsMalformedLine() {
        assertTrue(FailureLogCollector.parseLine("not a valid line").isEmpty());
        assertTrue(FailureLogCollector.parseLine("").isEmpty());
        assertTrue(FailureLogCollector.parseLine(null).isEmpty());
    }
}
