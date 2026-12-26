package com.greytimes.mazinstuff.document.history.commands;

import com.greytimes.mazinstuff.document.history.MazeEditCommand;
import com.greytimes.mazinstuff.model.configuration.EntranceExitMode;
import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.topology.PolygonCell;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Changes the entrance and exit positions.
 *
 * Only endpoint-related state is stored.
 */
public final class SetEntranceExitCommand implements MazeEditCommand {

    private final MazeGrid grid;

    private final Cell start;
    private final Cell end;

    private final EndpointState beforeState;

    private EndpointState afterState;

    private boolean initialized;

    public SetEntranceExitCommand(
            MazeGrid grid,
            Cell start,
            Cell end
    ) {

        this(
                grid,
                start,
                end,
                capturePreviousState(grid, start)
        );
    }

    public SetEntranceExitCommand(
            MazeGrid grid,
            Cell start,
            Cell end,
            EndpointState previousState
    ) {

        this.grid = Objects.requireNonNull(
                grid,
                "Maze grid cannot be null."
        );

        this.start = Objects.requireNonNull(
                start,
                "Entrance cell cannot be null."
        );

        this.end = Objects.requireNonNull(
                end,
                "Exit cell cannot be null."
        );

        if (start == end
                || !grid.getAllCells().contains(start)
                || !grid.getAllCells().contains(end)) {

            throw new IllegalArgumentException(
                    "Entrance and exit must be different cells belonging to the grid."
            );
        }

        this.beforeState = Objects.requireNonNull(
                previousState,
                "Previous endpoint state cannot be null."
        ).withAdditionalCells(grid, List.of(start, end));
    }

    /**
     * Captures endpoint state before a custom selection begins.
     *
     * Call this before setCustomEntrancePreview() modifies the grid.
     */
    public static EndpointState capturePreviousState(
            MazeGrid grid,
            Cell... additionalCells
    ) {

        return EndpointState.capture(
                grid,
                additionalCells == null
                        ? List.of()
                        : List.of(additionalCells)
        );
    }

    @Override
    public void execute() {

        if (!initialized) {

            grid.createCustomOpenings(start, end);

            afterState = EndpointState.capture(
                    grid,
                    beforeState.affectedCells()
            );

            initialized = true;

        } else {

            afterState.restore(grid);
        }
    }

    @Override
    public void undo() {

        if (!initialized || afterState == null) {
            throw new IllegalStateException(
                    "Cannot undo an entrance/exit command that was not executed."
            );
        }

        beforeState.restore(grid);
    }

    @Override
    public String description() {
        return "Change entrance and exit";
    }

    /**
     * Compact snapshot of endpoint-related state.
     */
    public static final class EndpointState {

        private final MazeGrid owner;

        private final List<CellState> states;

        private final List<Cell> affectedCells;

        private EndpointState(
                MazeGrid owner,
                List<CellState> states
        ) {

            this.owner = owner;

            this.states = List.copyOf(states);

            this.affectedCells = states.stream()
                    .map(CellState::cell)
                    .toList();
        }

        private static EndpointState capture(
                MazeGrid grid,
                Collection<Cell> additionalCells
        ) {

            Objects.requireNonNull(
                    grid,
                    "Maze grid cannot be null."
            );

            Set<Cell> affected = new LinkedHashSet<>();

            // Existing endpoint cells and polygon openings.
            for (Cell cell : grid.getAllCells()) {

                if (cell.isEntrance
                        || cell.isExit
                        || (cell instanceof PolygonCell polygon
                        && polygon.getOpeningEdgeIndex() >= 0)) {

                    affected.add(cell);
                }
            }

            // Include cells that could be modified by the operation.
            if (additionalCells != null) {

                for (Cell cell : additionalCells) {

                    if (cell == null
                            || !grid.getAllCells().contains(cell)) {

                        throw new IllegalArgumentException(
                                "Endpoint snapshot contains a cell outside the grid."
                        );
                    }

                    affected.add(cell);
                }
            }

            List<CellState> states = new ArrayList<>();

            for (Cell cell : affected) {
                states.add(new CellState(cell));
            }

            return new EndpointState(grid, states);
        }

        /**
         * Extends an existing snapshot without replacing previously
         * captured state. This is important because the START preview
         * may already have modified its cell.
         */
        private EndpointState withAdditionalCells(
                MazeGrid grid,
                Collection<Cell> additional
        ) {

            if (owner != grid) {
                throw new IllegalArgumentException(
                        "Endpoint state belongs to another maze grid."
                );
            }

            Map<Cell, CellState> combined = new LinkedHashMap<>();

            for (CellState state : states) {
                combined.put(state.cell(), state);
            }

            if (additional != null) {

                for (Cell cell : additional) {

                    if (cell == null
                            || !grid.getAllCells().contains(cell)) {

                        throw new IllegalArgumentException(
                                "Endpoint snapshot contains a cell outside the grid."
                        );
                    }

                    combined.computeIfAbsent(
                            cell,
                            CellState::new
                    );
                }
            }

            return new EndpointState(
                    grid,
                    new ArrayList<>(combined.values())
            );
        }

        private List<Cell> affectedCells() {
            return affectedCells;
        }

        /**
         * Restores endpoint state.
         *
         * The grid's own custom-opening reset clears its private
         * endpoint references. Restoring the cell flags allows its
         * getters to resolve the original endpoints again.
         */
        private void restore(MazeGrid grid) {

            if (owner != grid) {
                throw new IllegalArgumentException(
                        "Cannot restore endpoint state into another grid."
                );
            }

            grid.createOpenings(
                    EntranceExitMode.CUSTOM,
                    null
            );

            for (CellState state : states) {
                state.restore();
            }
        }
    }

    private static final class CellState {

        private final Cell cell;

        private final boolean entrance;
        private final boolean exit;
        private final boolean discovered;

        private final boolean[] walls;

        private final int openingEdgeIndex;

        private CellState(Cell cell) {

            this.cell = cell;

            entrance = cell.isEntrance;
            exit = cell.isExit;
            discovered = cell.discovered;

            walls = cell.walls.clone();

            openingEdgeIndex =
                    cell instanceof PolygonCell polygon
                            ? polygon.getOpeningEdgeIndex()
                            : -1;
        }

        private Cell cell() {
            return cell;
        }

        private void restore() {

            cell.isEntrance = entrance;
            cell.isExit = exit;
            cell.discovered = discovered;

            System.arraycopy(
                    walls,
                    0,
                    cell.walls,
                    0,
                    Math.min(walls.length, cell.walls.length)
            );

            if (cell instanceof PolygonCell polygon) {
                polygon.setOpeningEdgeIndex(openingEdgeIndex);
            }
        }
    }
}