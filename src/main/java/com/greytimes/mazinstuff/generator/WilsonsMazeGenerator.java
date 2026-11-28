package com.greytimes.mazinstuff.generator;

import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Wilson's algorithm with optimized random-walk loop erasure.
 *
 * Uses:
 * - IdentityHashMap for constant-time unvisited-cell lookup.
 * - IdentityHashMap for constant-time random-walk loop detection.
 * - Swap-and-remove for efficient unvisited-cell removal.
 */
public class WilsonsMazeGenerator implements MazeGenerator {

    private static final Logger LOGGER =
            Logger.getLogger(WilsonsMazeGenerator.class.getName());

    private static final int MAX_STEPS = 10_000_000;

    private MazeGrid grid;

    // Unvisited cells and their current positions.
    private final List<Cell> unvisited = new ArrayList<>();

    private final Map<Cell, Integer> unvisitedIndices =
            new IdentityHashMap<>();

    // Current loop-erased random walk.
    private final List<Cell> walkPath = new ArrayList<>();

    private final Map<Cell, Integer> walkPathIndices =
            new IdentityHashMap<>();

    private Random random;

    private boolean building;

    private int totalSteps;

    // --------------------------------------------------
    // INITIALIZATION
    // --------------------------------------------------

    @Override
    public void initialize(MazeGrid grid, Random random) {

        if (grid == null
                || grid.getAllCells() == null
                || grid.getAllCells().isEmpty()) {

            throw new IllegalArgumentException(
                    "A non-empty maze grid is required."
            );
        }

        this.grid = grid;

        this.random = random != null
                ? random
                : new Random();

        unvisited.clear();
        unvisitedIndices.clear();

        walkPath.clear();
        walkPathIndices.clear();

        totalSteps = 0;
        building = false;

        // ----------------------------------------------
        // INITIALIZE UNVISITED CELLS
        // ----------------------------------------------

        List<Cell> cells = grid.getAllCells();

        for (Cell cell : cells) {

            if (cell == null) {
                throw new IllegalArgumentException(
                        "Maze grid contains a null cell."
                );
            }

            cell.visited = false;

            unvisitedIndices.put(
                    cell,
                    unvisited.size()
            );

            unvisited.add(cell);
        }

        // ----------------------------------------------
        // CHOOSE INITIAL TREE CELL
        // ----------------------------------------------

        Cell first = unvisited.get(
                this.random.nextInt(unvisited.size())
        );

        first.visited = true;

        removeUnvisited(first);
    }

    // --------------------------------------------------
    // GENERATION STEP
    // --------------------------------------------------

    @Override
    public boolean step() {

        if (unvisited.isEmpty()) {

            building = false;

            walkPath.clear();
            walkPathIndices.clear();

            return false;
        }

        if (++totalSteps > MAX_STEPS) {

            LOGGER.warning(
                    "Wilson's generator exceeded maximum step limit."
            );

            building = false;

            walkPath.clear();
            walkPathIndices.clear();

            throw new IllegalStateException(
                    "Wilson's generator exceeded its maximum step limit."
            );
        }

        try {

            // ------------------------------------------
            // START A NEW RANDOM WALK
            // ------------------------------------------

            if (!building) {

                walkPath.clear();
                walkPathIndices.clear();

                Cell start = unvisited.get(
                        random.nextInt(unvisited.size())
                );

                walkPath.add(start);
                walkPathIndices.put(start, 0);

                building = true;
            }

            // ------------------------------------------
            // CURRENT WALK POSITION
            // ------------------------------------------

            Cell current = walkPath.get(
                    walkPath.size() - 1
            );

            // ------------------------------------------
            // RANDOM WALK HAS REACHED THE TREE
            // ------------------------------------------

            if (current.visited) {

                commitWalkPath();

                walkPath.clear();
                walkPathIndices.clear();

                building = false;

                return !unvisited.isEmpty();
            }

            // ------------------------------------------
            // SELECT RANDOM NEIGHBOUR
            // ------------------------------------------

            Cell next = selectRandomNeighbor(current);

            if (next == null) {

                throw new IllegalStateException(
                        "The maze graph contains an isolated cell."
                );
            }

            // ------------------------------------------
            // LOOP ERASURE
            // ------------------------------------------

            Integer loopStart = walkPathIndices.get(next);

            if (loopStart != null) {

                /*
                 * The selected cell already exists in the path.
                 *
                 * Remove all cells after its previous occurrence.
                 * Removing from the end keeps ArrayList operations
                 * constant-time for each removed element.
                 */

                while (walkPath.size() > loopStart + 1) {

                    Cell removed = walkPath.remove(
                            walkPath.size() - 1
                    );

                    walkPathIndices.remove(removed);
                }

            } else {

                // Extend the current random walk.

                walkPathIndices.put(
                        next,
                        walkPath.size()
                );

                walkPath.add(next);
            }

            return true;

        } catch (RuntimeException ex) {

            building = false;

            walkPath.clear();
            walkPathIndices.clear();

            LOGGER.log(
                    Level.SEVERE,
                    "Error during Wilson's generation step.",
                    ex
            );

            // Let the generation controller handle the failure.
            throw ex;
        }
    }

    // --------------------------------------------------
    // RANDOM NEIGHBOUR SELECTION
    // --------------------------------------------------

    /**
     * Selects a random topological neighbour without creating
     * a temporary adjacency list.
     */
    private Cell selectRandomNeighbor(Cell cell) {

        if (cell == null
                || cell.getNeighbors() == null
                || cell.getNeighbors().isEmpty()) {

            return null;
        }

        // Count available neighbours.

        int neighborCount = 0;

        for (Cell neighbor : cell.getNeighbors().keySet()) {

            if (neighbor != null) {
                neighborCount++;
            }
        }

        if (neighborCount == 0) {
            return null;
        }

        // Choose a random neighbour index.

        int selectedIndex = random.nextInt(neighborCount);

        // Find the selected neighbour.

        for (Cell neighbor : cell.getNeighbors().keySet()) {

            if (neighbor == null) {
                continue;
            }

            if (selectedIndex == 0) {
                return neighbor;
            }

            selectedIndex--;
        }

        return null;
    }

    // --------------------------------------------------
    // COMMIT COMPLETED RANDOM WALK
    // --------------------------------------------------

    private void commitWalkPath() {

        if (walkPath.size() < 2) {
            return;
        }

        /*
         * The final cell is already visited.
         *
         * Every preceding cell belongs to the unvisited
         * portion of the random walk.
         */

        for (int i = 0; i < walkPath.size() - 1; i++) {

            Cell a = walkPath.get(i);
            Cell b = walkPath.get(i + 1);

            if (a == null || b == null) {

                throw new IllegalStateException(
                        "Random walk contains a null cell."
                );
            }

            // Open the connection along the walk.

            grid.removeWalls(a, b);

            // Add this cell to the growing spanning tree.

            a.visited = true;

            // Remove it from the unvisited collection.

            if (!removeUnvisited(a)) {

                throw new IllegalStateException(
                        "Could not remove a committed cell from the unvisited set."
                );
            }
        }
    }

    // --------------------------------------------------
    // OPTIMIZED UNVISITED REMOVAL
    // --------------------------------------------------

    /**
     * Removes a cell from the unvisited collection in O(1)
     * average time using swap-and-remove.
     *
     * The identity map is used because Cell instances represent
     * unique grid positions, regardless of coordinate equality.
     */
    private boolean removeUnvisited(Cell cell) {

        Integer indexObject = unvisitedIndices.remove(cell);

        if (indexObject == null) {
            return false;
        }

        int index = indexObject;

        int lastIndex = unvisited.size() - 1;

        Cell lastCell = unvisited.remove(lastIndex);

        if (index < lastIndex) {

            unvisited.set(index, lastCell);

            unvisitedIndices.put(
                    lastCell,
                    index
            );
        }

        return true;
    }

    // --------------------------------------------------
    // CURRENT GENERATION HEAD
    // --------------------------------------------------

    @Override
    public Cell getCurrentHead() {

        return walkPath.isEmpty()
                ? null
                : walkPath.get(walkPath.size() - 1);
    }
}