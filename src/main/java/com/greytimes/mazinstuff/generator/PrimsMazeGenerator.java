package com.greytimes.mazinstuff.generator;

import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Randomized Prim's algorithm with optimized frontier management.
 *
 * Uses:
 * - ArrayList for random frontier selection.
 * - HashSet for constant-time frontier membership checks.
 * - Swap-and-remove for efficient frontier removal.
 */
public class PrimsMazeGenerator implements MazeGenerator {

    private static final Logger LOGGER =
            Logger.getLogger(PrimsMazeGenerator.class.getName());

    private static final int MAX_STEPS = 5_000_000;

    private MazeGrid grid;

    private List<Cell> frontier;
    private Set<Cell> frontierMembership;

    private Random random;

    private Cell currentHead;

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

        this.frontier = new ArrayList<>();
        this.frontierMembership = new HashSet<>();

        this.random = random != null
                ? random
                : new Random();

        this.totalSteps = 0;
        this.currentHead = null;

        List<Cell> cells = grid.getAllCells();

        // Reset visited state.

        for (Cell cell : cells) {

            if (cell == null) {
                throw new IllegalArgumentException(
                        "Maze grid contains a null cell."
                );
            }

            cell.visited = false;
        }

        // Choose a deterministic random starting cell.

        Cell start = cells.get(
                this.random.nextInt(cells.size())
        );

        start.visited = true;

        currentHead = start;

        addFrontierCells(start);
    }

    // --------------------------------------------------
    // GENERATION STEP
    // --------------------------------------------------

    @Override
    public boolean step() {

        if (frontier == null || frontier.isEmpty()) {

            currentHead = null;
            return false;
        }

        if (++totalSteps > MAX_STEPS) {

            LOGGER.warning(
                    "Prim's generator exceeded maximum step limit."
            );

            currentHead = null;

            throw new IllegalStateException(
                    "Prim's generator exceeded its maximum step limit."
            );
        }

        try {

            // ------------------------------------------
            // REMOVE RANDOM FRONTIER CELL
            // ------------------------------------------

            int selectedIndex = random.nextInt(
                    frontier.size()
            );

            int lastIndex = frontier.size() - 1;

            Cell current = frontier.get(selectedIndex);

            /*
             * Swap-and-remove:
             *
             * Instead of shifting every remaining element,
             * move the last element into the selected position.
             */

            Cell last = frontier.remove(lastIndex);

            if (selectedIndex < lastIndex) {
                frontier.set(selectedIndex, last);
            }

            frontierMembership.remove(current);

            currentHead = current;

            // ------------------------------------------
            // COUNT VISITED NEIGHBOURS
            // ------------------------------------------

            int visitedNeighborCount = 0;

            for (Cell neighbor : current.getNeighbors().keySet()) {

                if (neighbor != null && neighbor.visited) {
                    visitedNeighborCount++;
                }
            }

            if (visitedNeighborCount == 0) {

                throw new IllegalStateException(
                        "Frontier cell has no visited neighbours."
                );
            }

            // ------------------------------------------
            // CHOOSE RANDOM VISITED NEIGHBOUR
            // ------------------------------------------

            /*
             * Select a random visited neighbour using its
             * position in the neighbour iteration.
             *
             * This avoids allocating a temporary ArrayList.
             */

            int selectedNeighborIndex = random.nextInt(
                    visitedNeighborCount
            );

            Cell connection = null;

            for (Cell neighbor : current.getNeighbors().keySet()) {

                if (neighbor == null || !neighbor.visited) {
                    continue;
                }

                if (selectedNeighborIndex == 0) {

                    connection = neighbor;
                    break;
                }

                selectedNeighborIndex--;
            }

            if (connection == null) {

                throw new IllegalStateException(
                        "Could not select a visited neighbour."
                );
            }

            // ------------------------------------------
            // OPEN PASSAGE
            // ------------------------------------------

            grid.removeWalls(
                    current,
                    connection
            );

            current.visited = true;

            // ------------------------------------------
            // ADD NEW FRONTIER CELLS
            // ------------------------------------------

            addFrontierCells(current);

            // ------------------------------------------
            // CHECK COMPLETION
            // ------------------------------------------

            if (frontier.isEmpty()) {

                currentHead = null;
                return false;
            }

            return true;

        } catch (RuntimeException ex) {

            currentHead = null;

            LOGGER.log(
                    Level.SEVERE,
                    "Error during Prim's generation step.",
                    ex
            );

            throw ex;
        }
    }

    // --------------------------------------------------
    // FRONTIER MANAGEMENT
    // --------------------------------------------------

    private void addFrontierCells(Cell cell) {

        if (cell == null) {
            return;
        }

        /*
         * The membership set prevents duplicate frontier entries.
         *
         * It is updated at the same time as the ArrayList,
         * keeping both data structures synchronized.
         */

        for (Cell neighbor : cell.getNeighbors().keySet()) {

            if (neighbor == null || neighbor.visited) {
                continue;
            }

            if (frontierMembership.add(neighbor)) {

                frontier.add(neighbor);
            }
        }
    }

    // --------------------------------------------------
    // CURRENT GENERATION HEAD
    // --------------------------------------------------

    @Override
    public Cell getCurrentHead() {
        return currentHead;
    }
}