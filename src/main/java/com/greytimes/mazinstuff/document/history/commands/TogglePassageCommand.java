package com.greytimes.mazinstuff.document.history.commands;

import com.greytimes.mazinstuff.document.history.MazeEditCommand;
import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.topology.PolarCell;
import com.greytimes.mazinstuff.model.topology.PolygonCell;

import java.util.Objects;

/**
 * Opens or closes a passage between two adjacent cells.
 */
public final class TogglePassageCommand implements MazeEditCommand {

    private final MazeGrid grid;

    private final Cell first;
    private final Cell second;

    private final boolean previousState;
    private final boolean resultingState;

    public TogglePassageCommand(
            MazeGrid grid,
            Cell first,
            Cell second
    ) {

        this.grid = Objects.requireNonNull(
                grid,
                "Maze grid cannot be null."
        );

        this.first = Objects.requireNonNull(
                first,
                "First cell cannot be null."
        );

        this.second = Objects.requireNonNull(
                second,
                "Second cell cannot be null."
        );

        if (first == second
                || !grid.getAllCells().contains(first)
                || !grid.getAllCells().contains(second)
                || !first.getNeighbors().containsKey(second)
                || !second.getNeighbors().containsKey(first)) {

            throw new IllegalArgumentException(
                    "Both cells must belong to the grid and share a connection."
            );
        }

        previousState = first.isPassageOpenTo(second);

        resultingState = !previousState;
    }

    @Override
    public void execute() {
        setPassageState(resultingState);
    }

    @Override
    public void undo() {
        setPassageState(previousState);
    }

    @Override
    public String description() {
        return resultingState
                ? "Open passage"
                : "Close passage";
    }

    private void setPassageState(boolean open) {

        first.getNeighbors().put(second, open);

        second.getNeighbors().put(first, open);

        // Polygonal and polar topologies use graph connections
        // instead of the legacy rectangular wall array.
        if (first instanceof PolygonCell
                || second instanceof PolygonCell
                || first instanceof PolarCell
                || second instanceof PolarCell) {
            return;
        }

        int dx = second.x - first.x;
        int dy = second.y - first.y;

        if (dx == 0 && dy == -1) {

            first.walls[0] = !open;
            second.walls[2] = !open;

        } else if (dx == 0 && dy == 1) {

            first.walls[2] = !open;
            second.walls[0] = !open;

        } else if (dx == 1 && dy == 0) {

            first.walls[1] = !open;
            second.walls[3] = !open;

        } else if (dx == -1 && dy == 0) {

            first.walls[3] = !open;
            second.walls[1] = !open;

        } else {

            throw new IllegalStateException(
                    "Unsupported rectangular cell connection."
            );
        }
    }
}