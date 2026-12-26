
package com.greytimes.mazinstuff.document;

import com.greytimes.mazinstuff.model.configuration.EntranceExitMode;
import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.topology.TopologyType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MazeDocumentLifecycleTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void constructorCreatesAnEmptyUnsavedDocument() {

        MazeDocument document = new MazeDocument(123456L);

        assertNotNull(document.getId());
        assertNull(document.getGrid());
        assertNotNull(document.getPlayer());
        assertTrue(document.getSolutionPath().isEmpty());
        assertNotNull(document.getGenerationSettings());
        assertEquals(123456L, document.getSeed());
        assertFalse(document.isFogOfWarEnabled());
        assertEquals(2, document.getFogRadius());
        assertTrue(document.getFilePath().isEmpty());
        assertEquals("Untitled", document.getDisplayName());
        assertFalse(document.isModified());
    }

    @Test
    void eachDocumentReceivesItsOwnIdentityAndPlayer() {

        MazeDocument first = new MazeDocument(10L);
        MazeDocument second = new MazeDocument(20L);

        assertNotEquals(first.getId(), second.getId());
        assertNotSame(first.getPlayer(), second.getPlayer());
    }

    @Test
    void replacingGridResetsPlayerAndInvalidatesPreviousSolution() {

        MazeDocument document = new MazeDocument(99L);

        MazeGrid firstGrid = new MazeGrid(
                5,
                5,
                TopologyType.RECTANGULAR
        );

        document.setGrid(firstGrid);
        document.getPlayer().spawn(firstGrid);

        Cell firstCell = firstGrid.getAllCells().get(0);
        Cell firstNeighbor = firstCell
                .getNeighbors()
                .keySet()
                .iterator()
                .next();

        document.setSolutionPath(
                List.of(firstCell, firstNeighbor)
        );

        assertNotNull(document.getPlayer().getCurrentCell());
        assertEquals(2, document.getSolutionPath().size());

        document.markSaved(
                temporaryDirectory.resolve("before-replacement.maze")
        );

        MazeGrid replacementGrid = new MazeGrid(
                6,
                4,
                TopologyType.RECTANGULAR
        );

        document.setGrid(replacementGrid);

        assertSame(replacementGrid, document.getGrid());
        assertNull(document.getPlayer().getCurrentCell());
        assertTrue(document.getSolutionPath().isEmpty());
        assertTrue(document.isModified());
    }

    @Test
    void solutionPathIsCopiedAndCannotBeModifiedThroughGetter() {

        MazeDocument document = new MazeDocument();
        MazeGrid grid = new MazeGrid(
                5,
                5,
                TopologyType.RECTANGULAR
        );

        document.setGrid(grid);

        Cell firstCell = grid.getAllCells().get(0);
        Cell neighbor = firstCell
                .getNeighbors()
                .keySet()
                .iterator()
                .next();

        document.markSaved(
                temporaryDirectory.resolve("solution.maze")
        );

        List<Cell> suppliedPath = new ArrayList<>(
                List.of(firstCell, neighbor)
        );

        document.setSolutionPath(suppliedPath);
        suppliedPath.clear();

        assertEquals(2, document.getSolutionPath().size());

        assertThrows(
                UnsupportedOperationException.class,
                () -> document.getSolutionPath().clear()
        );

        // A solution is derived state and does not dirty the document.
        assertFalse(document.isModified());

        document.setSolutionPath(null);

        assertTrue(document.getSolutionPath().isEmpty());
        assertFalse(document.isModified());
    }

    @Test
    void generationSettingsCanBeUpdatedAndMarkedDirty() {

        MazeDocument document = new MazeDocument(100L);

        Path savedPath = temporaryDirectory.resolve("settings.maze");

        document.markSaved(savedPath);

        MazeGenerationSettings replacementSettings =
                new MazeGenerationSettings(
                        TopologyType.HEXAGONAL,
                        12,
                        9,
                        EntranceExitMode.LEFT_TO_RIGHT,
                        "Wilson's",
                        0.65
                );

        document.setGenerationSettings(replacementSettings);

        assertEquals(
                replacementSettings,
                document.getGenerationSettings()
        );

        // Dirty-state tracking is explicitly requested by the owning workflow.
        document.markModified();

        assertTrue(document.isModified());
    }

    @Test
    void changingSeedMarksDocumentModifiedOnlyWhenValueChanges() {

        MazeDocument document = new MazeDocument(500L);

        document.markSaved(
                temporaryDirectory.resolve("seed.maze")
        );

        document.setSeed(500L);

        assertFalse(document.isModified());

        document.setSeed(501L);

        assertEquals(501L, document.getSeed());
        assertTrue(document.isModified());
    }

    @Test
    void fogSettingsRemainDocumentState() {

        MazeDocument document = new MazeDocument();

        document.markSaved(
                temporaryDirectory.resolve("fog.maze")
        );

        document.setFogOfWarEnabled(true);
        document.setFogRadius(4);

        assertTrue(document.isFogOfWarEnabled());
        assertEquals(4, document.getFogRadius());

        // The application workflow is responsible for dirty-state marking.
        document.markModified();

        assertTrue(document.isModified());
    }

    @Test
    void markSavedNormalizesPathAndClearsModifiedState() {

        MazeDocument document = new MazeDocument();

        Path requestedPath = temporaryDirectory
                .resolve("nested")
                .resolve("..")
                .resolve("saved-maze.maze");

        document.markModified();

        assertTrue(document.isModified());

        document.markSaved(requestedPath);

        assertEquals(
                requestedPath.toAbsolutePath().normalize(),
                document.getFilePath().orElseThrow()
        );

        assertEquals("saved-maze.maze", document.getDisplayName());
        assertFalse(document.isModified());
    }

    @Test
    void markModifiedCanBeClearedBySuccessfulSave() {

        MazeDocument document = new MazeDocument();

        Path savedPath = temporaryDirectory.resolve("lifecycle.maze");

        assertFalse(document.isModified());

        document.markModified();

        assertTrue(document.isModified());

        document.markSaved(savedPath);

        assertFalse(document.isModified());

        document.markModified();

        assertTrue(document.isModified());

        document.markSaved(savedPath);

        assertFalse(document.isModified());
    }
}
