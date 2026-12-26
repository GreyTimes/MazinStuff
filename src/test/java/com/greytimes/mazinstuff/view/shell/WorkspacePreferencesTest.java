package com.greytimes.mazinstuff.view.shell;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkspacePreferencesTest {

    @Test
    void snapshotRoundTripsWithoutChangingValues() {
        Map<String, String> original = Map.of(
                "window.width", "1280.0",
                "window.height", "840.0",
                "view.sidebar", "true",
                "view.sidebarSection", "Maze Editor",
                "documentWorkspace.orientation", "HORIZONTAL"
        );

        String encoded = WorkspacePreferences.encodeSnapshot(original);

        assertEquals(original, WorkspacePreferences.decodeSnapshot(encoded));
    }

    @Test
    void rejectsCorruptedSnapshotData() {
        assertThrows(
                IllegalArgumentException.class,
                () -> WorkspacePreferences.decodeSnapshot("not-a-valid-snapshot")
        );
    }

    @Test
    void acceptsOnlyValidDividerPositions() {
        assertArrayEquals(
                new double[]{0.3, 0.7},
                WorkspacePreferences.parseDividerPositions("0.3,0.7", 2),
                0.000001
        );

        assertNull(WorkspacePreferences.parseDividerPositions("0.7,0.3", 2));
        assertNull(WorkspacePreferences.parseDividerPositions("0.0", 1));
        assertNull(WorkspacePreferences.parseDividerPositions("0.4,0.6", 1));
    }

    @Test
    void validatesRestoredWindowDimensions() {
        assertTrue(WorkspacePreferences.isValidWindowBounds(1280, 840));
        assertFalse(WorkspacePreferences.isValidWindowBounds(400, 840));
        assertFalse(WorkspacePreferences.isValidWindowBounds(1280, 200));
        assertFalse(WorkspacePreferences.isValidWindowBounds(Double.NaN, 840));
        assertFalse(WorkspacePreferences.isValidWindowBounds(1280, 20000));
    }
}