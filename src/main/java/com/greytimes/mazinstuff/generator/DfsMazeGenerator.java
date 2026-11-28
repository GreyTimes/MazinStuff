package com.greytimes.mazinstuff.generator;

import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Recursive Backtracker (iterative DFS).
 *
 * Optimizations:
 * - ArrayDeque instead of synchronized Stack.
 * - Direct adjacency-map iteration.
 * - No temporary unvisited-neighbour list.
 * - Uniform random neighbour selection.
 * - Explicit failure handling for step-limit violations.
 */
public class DfsMazeGenerator implements MazeGenerator {

    private static final Logger LOGGER =
            Logger.getLogger(DfsMazeGenerator.class.getName());

    private static final int MAX_STEPS = 5_000_000;

    private MazeGrid grid;

    private Deque<Cell> stack;

    private Random random;

    private Cell currentHead;

    private int totalSteps;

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

        this.stack = new ArrayDeque<>();

        this.random = random != null
                ? random
                : new Random();

        this.totalSteps = 0;
        this.currentHead = null;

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
        // INITIALIZE STARTING CELL
        // ----------------------------------------------

        Cell startCell = cells.get(0);

        startCell.visited = true;

        stack.push(startCell);

        currentHead = startCell;
    }

    // --------------------------------------------------
    // GENERATION STEP
    // --------------------------------------------------

    @Override
    public boolean step() {

        if (stack == null || stack.isEmpty()) {

            currentHead = null;
            return false;
        }

        // ----------------------------------------------
        // STEP LIMIT
        // ----------------------------------------------

        if (++totalSteps > MAX_STEPS) {

            LOGGER.warning(
                    "DFS generator exceeded maximum step limit."
            );

            currentHead = null;

            throw new IllegalStateException(
                    "DFS generator exceeded its maximum step limit."
            );
        }

        try {

            // ------------------------------------------
            // GET CURRENT CELL
            // ------------------------------------------

            Cell current = stack.peek();

            currentHead = current;

            // ------------------------------------------
            // SELECT RANDOM UNVISITED NEIGHBOUR
            // ------------------------------------------

            Cell next = selectRandomUnvisitedNeighbor(current);

            if (next != null) {

                // --------------------------------------
                // OPEN PASSAGE
                // --------------------------------------

                grid.removeWalls(current, next);

                // --------------------------------------
                // VISIT AND PUSH
                // --------------------------------------

                next.visited = true;

                stack.push(next);

            } else {

                // --------------------------------------
                // BACKTRACK
                // --------------------------------------

                stack.pop();
            }

            // ------------------------------------------
            // CHECK COMPLETION
            // ------------------------------------------

            if (stack.isEmpty()) {

                currentHead = null;
                return false;
            }

            return true;

        } catch (RuntimeException ex) {

            currentHead = null;

            LOGGER.log(
                    Level.SEVERE,
                    "Error during DFS generation step.",
                    ex
            );

            throw ex;
        }
    }

    // --------------------------------------------------
    // RANDOM UNVISITED NEIGHBOUR SELECTION
    // --------------------------------------------------

    /**
     * Selects a uniformly random unvisited topological
     * neighbour without allocating a temporary list.
     *
     * Two iterations are used:
     *
     * 1. Count unvisited neighbours.
     * 2. Select one using a random index.
     */
    private Cell selectRandomUnvisitedNeighbor(Cell current) {

        if (current == null) {
            return null;
        }

        Map<Cell, Boolean> neighbors = current.getNeighbors();

        if (neighbors == null || neighbors.isEmpty()) {
            return null;
        }

        // ----------------------------------------------
        // COUNT UNVISITED NEIGHBOURS
        // ----------------------------------------------

        int neighborCount = 0;

        for (Cell neighbor : neighbors.keySet()) {

            if (neighbor != null && !neighbor.visited) {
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

            if (neighbor == null || neighbor.visited) {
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
        return currentHead;
    }
}