package com.greytimes.mazinstuff.document;

import com.greytimes.mazinstuff.model.configuration.EntranceExitMode;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.topology.TopologyType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MazeDocumentTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void documentsShouldHaveUniqueIdentities() {
        MazeDocument first = new MazeDocument(123L);
        MazeDocument second = new MazeDocument(123L);

        assertNotEquals(first.getId(), second.getId());
    }

    @Test
    void documentShouldInitializeWithDefaultState() {
        MazeDocument document = new MazeDocument(123L);

        assertNotNull(document.getId());

        assertNull(document.getGrid());
        assertNotNull(document.getPlayer());

        assertTrue(document.getSolutionPath().isEmpty());

        assertEquals(123L, document.getSeed());

        assertEquals(
                MazeGenerationSettings.defaults(),
                document.getGenerationSettings()
        );

        assertFalse(document.isFogOfWarEnabled());
        assertEquals(2, document.getFogRadius());

        assertTrue(document.getFilePath().isEmpty());
        assertEquals("Untitled", document.getDisplayName());

        assertFalse(document.isModified());
    }

    @Test
    void documentsShouldOwnIndependentGridAndPlayerInstances() {
        MazeDocument first = new MazeDocument(100L);
        MazeDocument second = new MazeDocument(200L);

        MazeGrid firstGrid = new MazeGrid(3, 3);
        MazeGrid secondGrid = new MazeGrid(3, 3);

        first.setGrid(firstGrid);
        second.setGrid(secondGrid);

        assertNotSame(first.getGrid(), second.getGrid());

        assertNotSame(
                first.getGrid().getCell(0, 0),
                second.getGrid().getCell(0, 0)
        );

        assertNotSame(first.getPlayer(), second.getPlayer());

        // Spawning one player must not affect the other.

        first.getPlayer().spawn(firstGrid);

        assertNotNull(first.getPlayer().getCurrentCell());
        assertNull(second.getPlayer().getCurrentCell());

        assertEquals(0, first.getPlayer().getSteps());
        assertEquals(0, second.getPlayer().getSteps());
    }

    @Test
    void documentsShouldOwnIndependentSolutionPaths() {
        MazeDocument first = new MazeDocument(100L);
        MazeDocument second = new MazeDocument(200L);

        MazeGrid firstGrid = new MazeGrid(3, 3);
        MazeGrid secondGrid = new MazeGrid(3, 3);

        first.setGrid(firstGrid);
        second.setGrid(secondGrid);

        first.setSolutionPath(
                List.of(firstGrid.getCell(0, 0))
        );

        assertEquals(
                1,
                first.getSolutionPath().size()
        );

        assertTrue(
                second.getSolutionPath().isEmpty()
        );

        // Returned solution lists must not be externally mutable.

        assertThrows(
                UnsupportedOperationException.class,
                () -> first.getSolutionPath().clear()
        );
    }

    @Test
    void documentShouldRejectSolutionFromAnotherGrid() {
        MazeDocument first = new MazeDocument(100L);
        MazeDocument second = new MazeDocument(200L);

        first.setGrid(new MazeGrid(3, 3));
        second.setGrid(new MazeGrid(3, 3));

        assertThrows(
                IllegalArgumentException.class,
                () -> first.setSolutionPath(
                        List.of(second.getGrid().getCell(0, 0))
                )
        );
    }

    @Test
    void replacingGridShouldResetPlayerAndSolution() {
        MazeDocument document = new MazeDocument(100L);

        MazeGrid firstGrid = new MazeGrid(3, 3);
        MazeGrid secondGrid = new MazeGrid(4, 4);

        document.setGrid(firstGrid);

        document.getPlayer().spawn(firstGrid);

        document.setSolutionPath(
                List.of(firstGrid.getCell(0, 0))
        );

        assertNotNull(document.getPlayer().getCurrentCell());
        assertFalse(document.getSolutionPath().isEmpty());

        document.setGrid(secondGrid);

        assertSame(secondGrid, document.getGrid());

        assertNull(document.getPlayer().getCurrentCell());

        assertTrue(document.getSolutionPath().isEmpty());
    }

    @Test
    void documentsShouldOwnIndependentGenerationSettings() {
        MazeDocument first = new MazeDocument(100L);
        MazeDocument second = new MazeDocument(200L);

        MazeGenerationSettings firstSettings =
                new MazeGenerationSettings(
                        TopologyType.HEXAGONAL,
                        4,
                        1,
                        EntranceExitMode.CUSTOM,
                        "Randomized Prim's",
                        0.8
                );

        first.setGenerationSettings(firstSettings);

        assertEquals(firstSettings, first.getGenerationSettings());

        assertEquals(
                MazeGenerationSettings.defaults(),
                second.getGenerationSettings()
        );
    }

    @Test
    void documentsShouldOwnIndependentSeedsAndFogSettings() {
        MazeDocument first = new MazeDocument(100L);
        MazeDocument second = new MazeDocument(200L);

        first.setSeed(999L);

        first.setFogOfWarEnabled(true);
        first.setFogRadius(5);

        assertEquals(999L, first.getSeed());
        assertEquals(200L, second.getSeed());

        assertTrue(first.isFogOfWarEnabled());
        assertFalse(second.isFogOfWarEnabled());

        assertEquals(5, first.getFogRadius());
        assertEquals(2, second.getFogRadius());
    }

    @Test
    void fogRadiusMustBePositive() {
        MazeDocument document = new MazeDocument();

        assertThrows(
                IllegalArgumentException.class,
                () -> document.setFogRadius(0)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> document.setFogRadius(-1)
        );
    }

    @Test
    void savingDocumentShouldUpdateItsFileMetadata() {
        MazeDocument first = new MazeDocument(100L);
        MazeDocument second = new MazeDocument(200L);

        Path file = temporaryDirectory.resolve("first.maze");

        first.setSeed(999L);
        assertTrue(first.isModified());

        first.markSaved(file);

        assertEquals(
                file.toAbsolutePath().normalize(),
                first.getFilePath().orElseThrow()
        );

        assertEquals("first.maze", first.getDisplayName());

        assertFalse(first.isModified());

        // File metadata must not be shared.

        assertTrue(second.getFilePath().isEmpty());
        assertEquals("Untitled", second.getDisplayName());
    }

    @Test
    void generationSettingsShouldRejectInvalidValues() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new MazeGenerationSettings(
                        TopologyType.RECTANGULAR,
                        0,
                        20,
                        EntranceExitMode.LEFT_TO_RIGHT,
                        "DFS",
                        0.5
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new MazeGenerationSettings(
                        TopologyType.RECTANGULAR,
                        20,
                        20,
                        EntranceExitMode.LEFT_TO_RIGHT,
                        "DFS",
                        1.5
                )
        );
    }
}