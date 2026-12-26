package com.greytimes.mazinstuff.document.history.commands;

import com.greytimes.mazinstuff.model.configuration.EntranceExitMode;
import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.topology.PolygonCell;
import com.greytimes.mazinstuff.model.topology.TopologyType;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class MazeEditCommandTest {

    @Test
    void togglePassageShouldUpdateRectangularWalls() {

        MazeGrid grid = new MazeGrid(2, 1);

        Cell first = grid.getCell(0, 0);
        Cell second = grid.getCell(1, 0);

        assertFalse(first.isPassageOpenTo(second));

        assertTrue(first.walls[1]);
        assertTrue(second.walls[3]);

        TogglePassageCommand command =
                new TogglePassageCommand(
                        grid,
                        first,
                        second
                );

        command.execute();

        assertTrue(first.isPassageOpenTo(second));
        assertTrue(second.isPassageOpenTo(first));

        assertFalse(first.walls[1]);
        assertFalse(second.walls[3]);

        command.undo();

        assertFalse(first.isPassageOpenTo(second));

        assertTrue(first.walls[1]);
        assertTrue(second.walls[3]);

        command.execute();

        assertTrue(first.isPassageOpenTo(second));
    }

    @Test
    void togglePassageShouldSupportEveryTopology() {

        for (TopologyType topology : TopologyType.values()) {

            MazeGrid grid = new MazeGrid(
                    6,
                    5,
                    topology
            );

            Cell first = grid.getAllCells()
                    .stream()
                    .filter(cell -> !cell.getAdjacentCells().isEmpty())
                    .findFirst()
                    .orElseThrow();

            Cell second = first.getAdjacentCells().get(0);

            boolean original =
                    first.isPassageOpenTo(second);

            TogglePassageCommand command =
                    new TogglePassageCommand(
                            grid,
                            first,
                            second
                    );

            command.execute();

            assertEquals(
                    !original,
                    first.isPassageOpenTo(second),
                    "Passage should toggle for " + topology
            );

            assertEquals(
                    !original,
                    second.isPassageOpenTo(first),
                    "Passage should remain bidirectional for " + topology
            );

            command.undo();

            assertEquals(
                    original,
                    first.isPassageOpenTo(second),
                    "Undo should restore passage for " + topology
            );

            command.execute();

            assertEquals(
                    !original,
                    first.isPassageOpenTo(second),
                    "Redo should restore edited passage for " + topology
            );
        }
    }

    @Test
    void togglePassageShouldRejectNonAdjacentCells() {

        MazeGrid grid = new MazeGrid(3, 3);

        Cell first = grid.getCell(0, 0);
        Cell second = grid.getCell(2, 2);

        assertThrows(
                IllegalArgumentException.class,
                () -> new TogglePassageCommand(
                        grid,
                        first,
                        second
                )
        );
    }

    @Test
    void endpointCommandShouldUndoAndRedoForEveryTopology() {

        for (TopologyType topology : TopologyType.values()) {

            MazeGrid grid = new MazeGrid(
                    6,
                    5,
                    topology
            );

            // Simulate completed maze generation by opening all graph connections.
            for (Cell cell : grid.getAllCells()) {
                for (Cell neighbor : cell.getAdjacentCells()) {
                    grid.removeWalls(cell, neighbor);
                }
            }

            grid.createOpenings(
                    EntranceExitMode.LEFT_TO_RIGHT,
                    new Random(42)
            );

            Cell originalEntrance =
                    grid.getEntranceCell();

            Cell originalExit =
                    grid.getExitCell();

            assertNotNull(originalEntrance);
            assertNotNull(originalExit);

            boolean[] originalEntranceWalls =
                    originalEntrance.walls.clone();

            boolean[] originalExitWalls =
                    originalExit.walls.clone();

            int originalEntranceEdge =
                    originalEntrance instanceof PolygonCell polygon
                            ? polygon.getOpeningEdgeIndex()
                            : -1;

            int originalExitEdge =
                    originalExit instanceof PolygonCell polygon
                            ? polygon.getOpeningEdgeIndex()
                            : -1;

            Cell newStart =
                    grid.getAllCells().get(0);

            Cell newEnd =
                    grid.getAllCells().get(
                            grid.getCellCount() - 1
                    );

            SetEntranceExitCommand.EndpointState before =
                    SetEntranceExitCommand.capturePreviousState(
                            grid,
                            newStart
                    );

            // Simulate the existing START preview.
            grid.setCustomEntrancePreview(newStart);

            SetEntranceExitCommand command =
                    new SetEntranceExitCommand(
                            grid,
                            newStart,
                            newEnd,
                            before
                    );

            command.execute();

            assertSame(newStart, grid.getEntranceCell());
            assertSame(newEnd, grid.getExitCell());

            command.undo();

            assertSame(
                    originalEntrance,
                    grid.getEntranceCell()
            );

            assertSame(
                    originalExit,
                    grid.getExitCell()
            );

            assertArrayEquals(
                    originalEntranceWalls,
                    originalEntrance.walls
            );

            assertArrayEquals(
                    originalExitWalls,
                    originalExit.walls
            );

            if (originalEntrance instanceof PolygonCell polygon) {
                assertEquals(
                        originalEntranceEdge,
                        polygon.getOpeningEdgeIndex()
                );
            }

            if (originalExit instanceof PolygonCell polygon) {
                assertEquals(
                        originalExitEdge,
                        polygon.getOpeningEdgeIndex()
                );
            }

            command.execute();

            assertSame(newStart, grid.getEntranceCell());
            assertSame(newEnd, grid.getExitCell());
        }
    }
}