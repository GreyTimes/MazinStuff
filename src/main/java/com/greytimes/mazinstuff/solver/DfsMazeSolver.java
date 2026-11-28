package com.greytimes.mazinstuff.solver;

import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Depth-first path search over open graph edges.
 *
 * Optimizations:
 * - Primitive integer stack instead of synchronized Stack<Cell>.
 * - Boolean array instead of HashSet<Cell>.
 * - Integer parent array instead of HashMap<Cell, Cell>.
 * - Identity-based cell indexing.
 */
public final class DfsMazeSolver implements MazeSolver {

    private static final Logger LOGGER =
            Logger.getLogger(DfsMazeSolver.class.getName());

    private int nodesVisited;

    // --------------------------------------------------
    // SOLVE
    // --------------------------------------------------

    @Override
    public List<Cell> solve(MazeGrid grid) {

        nodesVisited = 0;

        if (grid == null) {
            LOGGER.warning("DFS Solver received a null grid.");
            return null;
        }

        try {

            Cell start = grid.getEntranceCell();
            Cell target = grid.getExitCell();

            if (start == null || target == null) {
                LOGGER.warning(
                        "DFS Solver could not find valid entrance or exit cells."
                );
                return null;
            }

            List<Cell> cells = grid.getAllCells();

            if (cells == null || cells.isEmpty()) {
                return null;
            }

            // ------------------------------------------
            // BUILD CELL INDEX
            // ------------------------------------------

            Map<Cell, Integer> indexes =
                    new IdentityHashMap<>(cells.size());

            for (int i = 0; i < cells.size(); i++) {

                Cell cell = cells.get(i);

                if (cell != null) {
                    indexes.put(cell, i);
                }
            }

            Integer startIndex = indexes.get(start);
            Integer targetIndex = indexes.get(target);

            if (startIndex == null || targetIndex == null) {
                LOGGER.warning(
                        "Entrance or exit is not part of the maze grid."
                );
                return null;
            }

            if (startIndex.equals(targetIndex)) {
                nodesVisited = 1;
                return Collections.singletonList(start);
            }

            // ------------------------------------------
            // INITIALIZE SEARCH ARRAYS
            // ------------------------------------------

            int cellCount = cells.size();

            boolean[] visited = new boolean[cellCount];

            int[] parent = new int[cellCount];
            Arrays.fill(parent, -1);

            int[] stack = new int[cellCount];

            int stackSize = 0;

            stack[stackSize++] = startIndex;
            visited[startIndex] = true;

            // ------------------------------------------
            // DFS
            // ------------------------------------------

            while (stackSize > 0) {

                int currentIndex = stack[--stackSize];

                Cell current = cells.get(currentIndex);

                if (current == null) {
                    continue;
                }

                nodesVisited++;

                if (currentIndex == targetIndex) {

                    return reconstructPath(
                            cells,
                            parent,
                            targetIndex
                    );
                }

                Map<Cell, Boolean> neighbors =
                        current.getNeighbors();

                if (neighbors == null) {
                    continue;
                }

                for (Map.Entry<Cell, Boolean> edge
                        : neighbors.entrySet()) {

                    if (!Boolean.TRUE.equals(edge.getValue())) {
                        continue;
                    }

                    Cell neighbor = edge.getKey();

                    if (neighbor == null) {
                        continue;
                    }

                    Integer neighborIndexObject =
                            indexes.get(neighbor);

                    if (neighborIndexObject == null) {
                        continue;
                    }

                    int neighborIndex = neighborIndexObject;

                    if (visited[neighborIndex]) {
                        continue;
                    }

                    visited[neighborIndex] = true;

                    parent[neighborIndex] = currentIndex;

                    stack[stackSize++] = neighborIndex;
                }
            }

            LOGGER.info(
                    "No valid DFS path found between entrance and exit."
            );

            return null;

        } catch (Exception ex) {

            LOGGER.log(
                    Level.SEVERE,
                    "Unexpected error during DFS maze solving.",
                    ex
            );

            return null;
        }
    }

    // --------------------------------------------------
    // PATH RECONSTRUCTION
    // --------------------------------------------------

    private static List<Cell> reconstructPath(
            List<Cell> cells,
            int[] parent,
            int targetIndex
    ) {

        List<Cell> path = new ArrayList<>();

        int current = targetIndex;

        while (current != -1) {

            path.add(cells.get(current));

            current = parent[current];
        }

        Collections.reverse(path);

        return path;
    }

    // --------------------------------------------------
    // NODE COUNT
    // --------------------------------------------------

    @Override
    public int getNodesVisited() {
        return nodesVisited;
    }
}