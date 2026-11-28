package com.greytimes.mazinstuff.generator;

import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Aldous-Broder uniform spanning-tree generator.
 *
 * Optimizations:
 * - Selects random neighbours directly from the adjacency map.
 * - Avoids allocating a temporary neighbour list on every step.
 * - Uses the initialized Random instance consistently.
 * - Reports step-limit and generation failures explicitly.
 */
public class AldousBroderMazeGenerator implements MazeGenerator {

    private static final Logger LOGGER =
            Logger.getLogger(AldousBroderMazeGenerator.class.getName());

    private static final int MAX_STEPS = 5_000_000;

    private MazeGrid grid;

    private Cell current;

    private int unvisitedCount;
    private int totalSteps;

    private Random random;

    // --------------------------------------------------
    // INITIALIZATION
    // --------------------------------------------------

    @Override
    public void initialize(MazeGrid grid, Random random) {

        if (grid == null) {
            throw new IllegalArgumentException(
                    "A non-empty maze grid is required."
            );
        }

        List<Cell> cells = grid.getAllCells();

        if (cells == null || cells.isEmpty()) {
            throw new IllegalArgumentException(
                    "A non-empty maze grid is required."
            );
        }

        this.grid = grid;

        this.random = random != null
                ? random
                : new Random();

        this.current = null;
        this.totalSteps = 0;
        this.unvisitedCount = cells.size();

        // ----------------------------------------------
        // RESET VISITED STATE
        // ----------------------------------------------

        for (Cell cell : cells) {

            if (cell == null) {
                throw new IllegalArgumentException(
                        "Maze grid contains a null cell."
                );
            }

            cell.visited = false;
        }

        // ----------------------------------------------
        // SELECT INITIAL CELL
        // ----------------------------------------------

        current = cells.get(
                this.random.nextInt(cells.size())
        );

        current.visited = true;
        unvisitedCount--;
    }

    // --------------------------------------------------
    // GENERATION STEP
    // --------------------------------------------------

    @Override
    public boolean step() {

        if (unvisitedCount <= 0) {

            current = null;
            return false;
        }

        if (current == null) {

            throw new IllegalStateException(
                    "Aldous-Broder has unvisited cells but no current cell."
            );
        }

        // ----------------------------------------------
        // STEP LIMIT
        // ----------------------------------------------

        if (++totalSteps > MAX_STEPS) {

            LOGGER.warning(
                    "Aldous-Broder generator exceeded maximum step limit."
            );

            current = null;

            throw new IllegalStateException(
                    "Aldous-Broder generator exceeded its maximum step limit."
            );
        }

        try {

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
            // VISIT NEW CELL
            // ------------------------------------------

            if (!next.visited) {

                // Connect the newly discovered cell to the tree.

                grid.removeWalls(current, next);

                next.visited = true;

                unvisitedCount--;
            }

            // ------------------------------------------
            // MOVE RANDOM WALK
            // ------------------------------------------

            current = next;

            // ------------------------------------------
            // CHECK COMPLETION
            // ------------------------------------------

            if (unvisitedCount == 0) {

                current = null;
                return false;
            }

            return true;

        } catch (RuntimeException ex) {

            current = null;

            LOGGER.log(
                    Level.SEVERE,
                    "Error during Aldous-Broder generation step.",
                    ex
            );

            throw ex;
        }
    }

    // --------------------------------------------------
    // RANDOM NEIGHBOUR SELECTION
    // --------------------------------------------------

    /**
     * Selects a uniformly random topological neighbour
     * without allocating a temporary adjacency list.
     *
     * Uses two iterations over the existing adjacency map:
     * one to count neighbours and one to select the result.
     */
    private Cell selectRandomNeighbor(Cell cell) {

        if (cell == null) {
            return null;
        }

        Map<Cell, Boolean> neighbors = cell.getNeighbors();

        if (neighbors == null || neighbors.isEmpty()) {
            return null;
        }

        // ----------------------------------------------
        // COUNT NEIGHBOURS
        // ----------------------------------------------

        int neighborCount = 0;

        for (Cell neighbor : neighbors.keySet()) {

            if (neighbor != null) {
                neighborCount++;
            }
        }

        if (neighborCount == 0) {
            return null;
        }

        // ----------------------------------------------
        // SELECT RANDOM NEIGHBOUR
        // ----------------------------------------------

        int selectedIndex = random.nextInt(neighborCount);

        for (Cell neighbor : neighbors.keySet()) {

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
    // CURRENT GENERATION HEAD
    // --------------------------------------------------

    @Override
    public Cell getCurrentHead() {
        return current;
    }
}