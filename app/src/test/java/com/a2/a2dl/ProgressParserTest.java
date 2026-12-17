package com.a2.a2dl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ProgressParserTest {

    @Test
    public void fullProgressLine() {
        ProgressParser.Snapshot snapshot = ProgressParser.parse(
                "[download]  45.3% of  123.45MiB at    2.34MiB/s ETA 00:35 (frag 12/34)");
        assertEquals(45, snapshot.percent);
        assertEquals("123.45 MiB", snapshot.total);
        assertEquals("2.34 MiB/s", snapshot.speed);
        assertEquals("00:35", snapshot.eta);
        assertEquals("12/34", snapshot.frag);
        assertEquals("55.9 MiB", snapshot.downloaded);
    }

    @Test
    public void lineWithoutFragments() {
        ProgressParser.Snapshot snapshot = ProgressParser.parse(
                "[download]   7.1% of ~ 50.00MiB at  1.20MiB/s ETA 00:41");
        assertEquals(7, snapshot.percent);
        assertEquals("50.00 MiB", snapshot.total);
        assertTrue(snapshot.frag.isEmpty());
    }

    @Test
    public void unrelatedLineGivesNothing() {
        ProgressParser.Snapshot snapshot = ProgressParser.parse("[youtube] Extracting URL");
        assertEquals(-1, snapshot.percent);
        assertTrue(snapshot.total.isEmpty());
    }
}
