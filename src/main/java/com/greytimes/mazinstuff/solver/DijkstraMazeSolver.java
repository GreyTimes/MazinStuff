package com.greytimes.mazinstuff.solver;

import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Dijkstra shortest path weighted by Euclidean distance
 * between neighboring cell centers.
 *
 * Optimizations:
 * - Primitive distance array instead of HashMap<Cell, Double>.
 * - Primitive parent array instead of HashMap<Cell, Cell>.
 * - Boolean settled array instead of HashSet<Cell>.
 * - Cached cell screen coordinates.
 * - Integer-indexed priority queue entries.
 * - Identity-based cell indexing.
 */
public final class DijkstraMazeSolver implements MazeSolver {

    private static final Logger LOGGER =
            Logger.getLogger(DijkstraMazeSolver.class.getName());

    private int nodesVisited;

    // --------------------------------------------------
    // PRIORITY QUEUE NODE
    // --------------------------------------------------

    private static final class QueueNode {

        private final int cellIndex;
        private final double distance;

        private QueueNode(int cellIndex, double distance) {

            this.cellIndex = cellIndex;
            this.distance = distance;
        }
    }

    // --------------------------------------------------
    // SOLVE
    // --------------------------------------------------

    @Override
    public List<Cell> solve(MazeGrid grid) {

        nodesVisited = 0;

        if (grid == null) {
            LOGGER.warning("Dijkstra Solver received a null grid.");
            return null;
        }

        try {

            Cell start = grid.getEntranceCell();
            Cell target = grid.getExitCell();

            if (start == null || target == null) {
                LOGGER.warning(
                        "Dijkstra Solver could not find valid entrance or exit cells."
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

            int cellCount = cells.size();

            // ------------------------------------------
            // INITIALIZE ARRAYS
            // ------------------------------------------

            double[] distances = new double[cellCount];

            Arrays.fill(
                    distances,
                    Double.POSITIVE_INFINITY
            );

            int[] parent = new int[cellCount];

            Arrays.fill(parent, -1);

            boolean[] settled = new boolean[cellCount];

            // ------------------------------------------
            // CACHE CELL COORDINATES
            // ------------------------------------------

            double[] screenX = new double[cellCount];
            double[] screenY = new double[cellCount];

            boolean[] validCoordinates = new boolean[cellCount];

            for (int i = 0; i < cellCount; i++) {

                Cell cell = cells.get(i);

                if (cell == null) {
                    continue;
                }

                try {

                    double x = cell.getScreenX();
                    double y = cell.getScreenY();

                    if (Double.isFinite(x) && Double.isFinite(y)) {

                        screenX[i] = x;
                        screenY[i] = y;

                        validCoordinates[i] = true;
                    }

                } catch (RuntimeException ex) {

                    // Invalid/uninitialized coordinates use unit edge cost.

                    validCoordinates[i] = false;
                }
            }

            // ------------------------------------------
            // PRIORITY QUEUE
            // ------------------------------------------

            PriorityQueue<QueueNode> queue =
                    new PriorityQueue<>(
                            Comparator.comparingDouble(
                                    node -> node.distance
                            )
                    );

            distances[startIndex] = 0.0;

            queue.add(
                    new QueueNode(startIndex, 0.0)
            );

            // ------------------------------------------
            // DIJKSTRA
            // ------------------------------------------

            while (!queue.isEmpty()) {

                QueueNode node = queue.poll();

                int currentIndex = node.cellIndex;

                // Ignore outdated queue entries.

                if (node.distance > distances[currentIndex]) {
                    continue;
                }

                if (settled[currentIndex]) {
                    continue;
                }

                settled[currentIndex] = true;

                nodesVisited++;

                // --------------------------------------
                // TARGET REACHED
                // --------------------------------------

                if (currentIndex == targetIndex) {
                    break;
                }

                Cell current = cells.get(currentIndex);

                if (current == null) {
                    continue;
                }

                Map<Cell, Boolean> neighbors =
                        current.getNeighbors();

                if (neighbors == null) {
                    continue;
                }

                // --------------------------------------
                // RELAX NEIGHBOURING EDGES
                // --------------------------------------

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

                    if (settled[neighborIndex]) {
                        continue;
                    }

                    double stepCost = centerDistance(
                            currentIndex,
                            neighborIndex,
                            screenX,
                            screenY,
                            validCoordinates
                    );

                    double candidate =
                            distances[currentIndex] + stepCost;

                    if (candidate < distances[neighborIndex]) {

                        distances[neighborIndex] = candidate;

                        parent[neighborIndex] = currentIndex;

                        queue.add(
                                new QueueNode(
                                        neighborIndex,
                                        candidate
                                )
                        );
                    }
                }
            }

            // ------------------------------------------
            // CHECK REACHABILITY
            // ------------------------------------------

            if (!settled[targetIndex]) {

                LOGGER.info(
                        "No valid Dijkstra path found between entrance and exit."
                );

                return null;
            }

            // ------------------------------------------
            // RECONSTRUCT PATH
            // ------------------------------------------

            return reconstructPath(
                    cells,
                    parent,
                    targetIndex
            );

        } catch (Exception ex) {

            LOGGER.log(
                    Level.SEVERE,
                    "Unexpected error during Dijkstra maze solving.",
                    ex
            );

            return null;
        }
    }

    // --------------------------------------------------
    // EUCLIDEAN EDGE COST
    // --------------------------------------------------

    private static double centerDistance(
            int indexA,
            int indexB,
            double[] screenX,
            double[] screenY,
            boolean[] validCoordinates
    ) {

        if (!validCoordinates[indexA]
                || !validCoordinates[indexB]) {

            return 1.0;
        }

        double distance = Math.hypot(
                screenX[indexA] - screenX[indexB],
                screenY[indexA] - screenY[indexB]
        );

        return Double.isFinite(distance) && distance > 1.0e-9
                ? distance
                : 1.0;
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