package com.greytimes.mazinstuff.document;

import com.greytimes.mazinstuff.document.history.commands.TogglePassageCommand;
import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class MazeDocumentHistoryTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void documentsShouldOwnIndependentEditHistories() {

        MazeDocument first = new MazeDocument();
        MazeDocument second = new MazeDocument();

        MazeGrid firstGrid = new MazeGrid(2, 1);
        MazeGrid secondGrid = new MazeGrid(2, 1);

        first.setGrid(firstGrid);
        second.setGrid(secondGrid);

        Cell firstCell = firstGrid.getCell(0, 0);
        Cell firstNeighbor = firstGrid.getCell(1, 0);

        first.getEditHistory().execute(
                new TogglePassageCommand(
                        firstGrid,
                        firstCell,
                        firstNeighbor
                )
        );

        assertTrue(first.getEditHistory().canUndo());
        assertFalse(second.getEditHistory().canUndo());

        assertTrue(firstCell.isPassageOpenTo(firstNeighbor));

        assertFalse(
                secondGrid.getCell(0, 0).isPassageOpenTo(
                        secondGrid.getCell(1, 0)
                )
        );
    }

    @Test
    void replacingGridShouldClearUndoAndRedoHistory() {

        MazeDocument document = new MazeDocument();

        MazeGrid firstGrid = new MazeGrid(2, 1);

        MazeGrid secondGrid = new MazeGrid(3, 3);

        document.setGrid(firstGrid);

        document.getEditHistory().execute(
                new TogglePassageCommand(
                        firstGrid,
                        firstGrid.getCell(0, 0),
                        firstGrid.getCell(1, 0)
                )
        );

        assertTrue(document.getEditHistory().canUndo());

        document.setGrid(secondGrid);

        assertSame(secondGrid, document.getGrid());

        assertFalse(document.getEditHistory().canUndo());
        assertFalse(document.getEditHistory().canRedo());
    }

    @Test
    void savingShouldPreserveUndoHistory() {

        MazeDocument document = new MazeDocument();

        MazeGrid grid = new MazeGrid(2, 1);

        document.setGrid(grid);

        document.markSaved(
                temporaryDirectory.resolve("maze.maze")
        );

        document.getEditHistory().execute(
                new TogglePassageCommand(
                        grid,
                        grid.getCell(0, 0),
                        grid.getCell(1, 0)
                )
        );

        assertTrue(document.isModified());
        assertTrue(document.getEditHistory().canUndo());

        document.markSaved(
                temporaryDirectory.resolve("maze.maze")
        );

        assertFalse(document.isModified());

        // Saving must not discard the editing history.
        assertTrue(document.getEditHistory().canUndo());

        document.getEditHistory().undo();

        assertFalse(
                grid.getCell(0, 0).isPassageOpenTo(
                        grid.getCell(1, 0)
                )
        );

        assertTrue(document.isModified());
    }

    @Test
    void gridReplacementShouldAlsoClearRedoHistory() {

        MazeDocument document = new MazeDocument();

        MazeGrid grid = new MazeGrid(2, 1);

        document.setGrid(grid);

        document.getEditHistory().execute(
                new TogglePassageCommand(
                        grid,
                        grid.getCell(0, 0),
                        grid.getCell(1, 0)
                )
        );

        document.getEditHistory().undo();

        assertTrue(document.getEditHistory().canRedo());

        document.setGrid(new MazeGrid(4, 4));

        assertFalse(document.getEditHistory().canUndo());
        assertFalse(document.getEditHistory().canRedo());
    }
}