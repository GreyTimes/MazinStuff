package com.greytimes.mazinstuff.document;

import com.greytimes.mazinstuff.model.configuration.EntranceExitMode;
import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.topology.TopologyType;
import com.greytimes.mazinstuff.workspace.WorkspaceManager;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class MazeDocumentIsolationTest {

    @Test
    void documentsOwnDifferentGridsAndPlayers() {

        MazeDocument first = new MazeDocument(100L);
        MazeDocument second = new MazeDocument(200L);

        MazeGrid firstGrid = new MazeGrid(
                5,
                5,
                TopologyType.RECTANGULAR
        );

        MazeGrid secondGrid = new MazeGrid(
                5,
                5,
                TopologyType.RECTANGULAR
        );

        first.setGrid(firstGrid);
        second.setGrid(secondGrid);

        assertNotSame(first.getGrid(), second.getGrid());

        assertNotSame(first.getPlayer(), second.getPlayer());

        first.getPlayer().spawn(firstGrid);
        second.getPlayer().spawn(secondGrid);

        assertNotSame(
                first.getPlayer().getCurrentCell(),
                second.getPlayer().getCurrentCell()
        );
    }

    @Test
    void changingOneGridDoesNotChangeTheOtherGrid() {

        MazeDocument first = new MazeDocument();
        MazeDocument second = new MazeDocument();

        MazeGrid firstGrid = new MazeGrid(
                5,
                5,
                TopologyType.RECTANGULAR
        );

        MazeGrid secondGrid = new MazeGrid(
                5,
                5,
                TopologyType.RECTANGULAR
        );

        first.setGrid(firstGrid);
        second.setGrid(secondGrid);

        Cell firstCell = firstGrid.getAllCells().get(0);

        Cell firstNeighbor = firstCell
                .getNeighbors()
                .keySet()
                .iterator()
                .next();

        int neighborIndex =
                firstGrid.getAllCells().indexOf(firstNeighbor);

        Cell secondCell = secondGrid.getAllCells().get(0);

        Cell secondNeighbor =
                secondGrid.getAllCells().get(neighborIndex);

        assertFalse(
                firstCell.isPassageOpenTo(firstNeighbor)
        );

        assertFalse(
                secondCell.isPassageOpenTo(secondNeighbor)
        );

        firstGrid.removeWalls(
                firstCell,
                firstNeighbor
        );

        assertTrue(
                firstCell.isPassageOpenTo(firstNeighbor)
        );

        assertFalse(
                secondCell.isPassageOpenTo(secondNeighbor)
        );
    }

    @Test
    void playerMovementDoesNotAffectAnotherDocument() {

        MazeDocument first = new MazeDocument();
        MazeDocument second = new MazeDocument();

        MazeGrid firstGrid = new MazeGrid(
                5,
                5,
                TopologyType.RECTANGULAR
        );

        MazeGrid secondGrid = new MazeGrid(
                5,
                5,
                TopologyType.RECTANGULAR
        );

        first.setGrid(firstGrid);
        second.setGrid(secondGrid);

        first.getPlayer().spawn(firstGrid);
        second.getPlayer().spawn(secondGrid);

        Cell secondInitialPosition =
                second.getPlayer().getCurrentCell();

        Cell firstInitialPosition =
                first.getPlayer().getCurrentCell();

        Cell target = firstInitialPosition
                .getNeighbors()
                .keySet()
                .iterator()
                .next();

        firstGrid.removeWalls(
                firstInitialPosition,
                target
        );

        assertTrue(
                first.getPlayer().moveToCell(target)
        );

        assertSame(
                target,
                first.getPlayer().getCurrentCell()
        );

        assertSame(
                secondInitialPosition,
                second.getPlayer().getCurrentCell()
        );

        assertEquals(
                1,
                first.getPlayer().getSteps()
        );

        assertEquals(
                0,
                second.getPlayer().getSteps()
        );
    }

    @Test
    void fogDiscoveryDoesNotLeakBetweenDocuments() {

        MazeDocument first = new MazeDocument();
        MazeDocument second = new MazeDocument();

        MazeGrid firstGrid = new MazeGrid(
                5,
                5,
                TopologyType.RECTANGULAR
        );

        MazeGrid secondGrid = new MazeGrid(
                5,
                5,
                TopologyType.RECTANGULAR
        );

        first.setGrid(firstGrid);
        second.setGrid(secondGrid);

        first.getPlayer().spawn(firstGrid);
        second.getPlayer().spawn(secondGrid);

        first.setFogOfWarEnabled(true);

        first.setFogRadius(1);

        first.getPlayer().updateDiscovery(
                firstGrid,
                true,
                first.getFogRadius()
        );

        assertTrue(
                first.getPlayer()
                        .getCurrentCell()
                        .discovered
        );

        assertTrue(
                firstGrid.getAllCells()
                        .stream()
                        .anyMatch(cell -> cell.discovered)
        );

        assertTrue(
                secondGrid.getAllCells()
                        .stream()
                        .noneMatch(cell -> cell.discovered)
        );

        assertFalse(second.isFogOfWarEnabled());

        assertEquals(2, second.getFogRadius());
    }

    @Test
    void solutionPathBelongsOnlyToItsDocument() {

        MazeDocument first = new MazeDocument();
        MazeDocument second = new MazeDocument();

        MazeGrid firstGrid = new MazeGrid(
                5,
                5,
                TopologyType.RECTANGULAR
        );

        MazeGrid secondGrid = new MazeGrid(
                5,
                5,
                TopologyType.RECTANGULAR
        );

        first.setGrid(firstGrid);
        second.setGrid(secondGrid);

        Cell firstCell = firstGrid.getAllCells().get(0);

        Cell firstNeighbor = firstCell
                .getNeighbors()
                .keySet()
                .iterator()
                .next();

        first.setSolutionPath(
                List.of(firstCell, firstNeighbor)
        );

        assertEquals(
                2,
                first.getSolutionPath().size()
        );

        assertTrue(
                second.getSolutionPath().isEmpty()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> second.setSolutionPath(
                        List.of(firstCell)
                )
        );
    }

    @Test
    void generationConfigurationIsIndependent() {

        MazeDocument first = new MazeDocument(111L);
        MazeDocument second = new MazeDocument(222L);

        first.setGenerationSettings(
                new MazeGenerationSettings(
                        TopologyType.RECTANGULAR,
                        10,
                        8,
                        EntranceExitMode.LEFT_TO_RIGHT,
                        "Randomized Prim's",
                        0.75
                )
        );

        second.setGenerationSettings(
                new MazeGenerationSettings(
                        TopologyType.CIRCULAR,
                        12,
                        6,
                        EntranceExitMode.CENTER_TO_OUTER,
                        "Wilson's",
                        0.25
                )
        );

        first.setSeed(111L);
        second.setSeed(222L);

        first.setSolverAlgorithm(
                "Depth-First Search (DFS)"
        );

        second.setSolverAlgorithm(
                "Dijkstra's Algorithm"
        );

        assertEquals(
                TopologyType.RECTANGULAR,
                first.getGenerationSettings().topology()
        );

        assertEquals(
                TopologyType.CIRCULAR,
                second.getGenerationSettings().topology()
        );

        assertEquals(111L, first.getSeed());

        assertEquals(222L, second.getSeed());

        assertEquals(
                "Depth-First Search (DFS)",
                first.getSolverAlgorithm()
        );

        assertEquals(
                "Dijkstra's Algorithm",
                second.getSolverAlgorithm()
        );
    }

    @Test
    void generationRuntimeStateIsIndependent() {

        MazeDocument first = new MazeDocument();
        MazeDocument second = new MazeDocument();

        MazeGrid firstGrid = new MazeGrid(
                5,
                5,
                TopologyType.RECTANGULAR
        );

        MazeGrid secondGrid = new MazeGrid(
                5,
                5,
                TopologyType.RECTANGULAR
        );

        first.setGrid(firstGrid);
        second.setGrid(secondGrid);

        first.setGenerationRunning(true);
        first.setGenerationPaused(true);
        first.setGenerationStatus("Generation paused.");
        first.setGenerationHead(
                firstGrid.getAllCells().get(0)
        );

        second.setGenerationRunning(true);
        second.setGenerationStatus("Generating maze.");

        assertTrue(first.isGenerationRunning());

        assertTrue(first.isGenerationPaused());

        assertFalse(second.isGenerationPaused());

        assertEquals(
                "Generation paused.",
                first.getGenerationStatus()
        );

        assertEquals(
                "Generating maze.",
                second.getGenerationStatus()
        );

        assertNotNull(first.getGenerationHead());

        assertNull(second.getGenerationHead());
    }

    @Test
    void workspaceKeepsMultipleDocumentsIndependent() {

        WorkspaceManager workspace = new WorkspaceManager();

        MazeDocument first = workspace.createDocument();

        MazeDocument second = workspace.createDocument();

        assertEquals(2, workspace.getOpenDocumentCount());

        assertNotSame(first, second);

        assertTrue(workspace.activateDocument(first.getId()));

        assertSame(first, workspace.getActiveDocument());

        assertTrue(workspace.activateDocument(second.getId()));

        assertSame(second, workspace.getActiveDocument());

        assertTrue(workspace.closeDocument(second.getId()));

        assertEquals(1, workspace.getOpenDocumentCount());

        assertSame(first, workspace.getActiveDocument());
    }
}