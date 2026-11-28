package com.greytimes.mazinstuff.generator;

import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Randomized Kruskal's maze generator.
 *
 * Optimizations:
 * - Primitive long array instead of individual Edge objects.
 * - IdentityHashMap for cell-to-index mapping.
 * - Fisher-Yates shuffle instead of Collections.shuffle().
 * - Direct adjacency-map iteration.
 * - Path compression and union by rank.
 */
public class KruskalsMazeGenerator implements MazeGenerator {

    private static final Logger LOGGER =
            Logger.getLogger(KruskalsMazeGenerator.class.getName());

    private MazeGrid grid;

    private Cell[] cells;

    /*
     * Each edge is encoded into one long:
     *
     * Upper 32 bits = first cell index.
     * Lower 32 bits = second cell index.
     */
    private long[] edges;

    private int edgeIndex;

    private int[] parent;
    private byte[] rank;

    private int acceptedEdges;
    private int requiredEdges;

    private Cell currentHead;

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

        List<Cell> allCells = grid.getAllCells();

        if (allCells == null || allCells.isEmpty()) {
            throw new IllegalArgumentException(
                    "A non-empty maze grid is required."
            );
        }

        this.grid = grid;
        this.random = random != null ? random : new Random();

        this.cells = allCells.toArray(new Cell[0]);

        int size = cells.length;

        this.parent = new int[size];
        this.rank = new byte[size];

        this.edgeIndex = 0;
        this.acceptedEdges = 0;
        this.requiredEdges = size - 1;
        this.currentHead = null;

        // ----------------------------------------------
        // BUILD CELL INDEX
        // ----------------------------------------------

        Map<Cell, Integer> cellIndexes = new IdentityHashMap<>();

        for (int i = 0; i < size; i++) {

            Cell cell = cells[i];

            if (cell == null) {
                throw new IllegalArgumentException(
                        "Maze grid contains a null cell."
                );
            }

            cellIndexes.put(cell, i);

            parent[i] = i;

            rank[i] = 0;

            // Preserve the original generator's visited state.

            cell.visited = true;
        }

        // ----------------------------------------------
        // COUNT UNIQUE EDGES
        // ----------------------------------------------

        int edgeCount = 0;

        for (int i = 0; i < size; i++) {

            Cell cell = cells[i];

            for (Cell neighbor : cell.getNeighbors().keySet()) {

                if (neighbor == null) {
                    continue;
                }

                Integer neighborIndex = cellIndexes.get(neighbor);

                if (neighborIndex == null) {
                    throw new IllegalStateException(
                            "A cell references a neighbour outside the maze grid."
                    );
                }

                // Count each undirected edge exactly once.

                if (i < neighborIndex) {
                    edgeCount++;
                }
            }
        }

        // ----------------------------------------------
        // ENCODE EDGES
        // ----------------------------------------------

        edges = new long[edgeCount];

        int position = 0;

        for (int i = 0; i < size; i++) {

            Cell cell = cells[i];

            for (Cell neighbor : cell.getNeighbors().keySet()) {

                if (neighbor == null) {
                    continue;
                }

                int neighborIndex = cellIndexes.get(neighbor);

                if (i < neighborIndex) {

                    edges[position++] =
                            ((long) i << 32)
                                    | (neighborIndex & 0xFFFFFFFFL);
                }
            }
        }

        // ----------------------------------------------
        // SHUFFLE EDGES
        // ----------------------------------------------

        fisherYatesShuffle(edges);

        // A single-cell grid is already complete.

        if (requiredEdges > 0 && edges.length == 0) {
            throw new IllegalStateException(
                    "The maze graph contains no edges."
            );
        }
    }

    // --------------------------------------------------
    // FISHER-YATES SHUFFLE
    // --------------------------------------------------

    /**
     * Uniformly shuffles the encoded edge array in place.
     */
    private void fisherYatesShuffle(long[] values) {

        for (int i = values.length - 1; i > 0; i--) {

            int j = random.nextInt(i + 1);

            long temporary = values[i];

            values[i] = values[j];

            values[j] = temporary;
        }
    }

    // --------------------------------------------------
    // GENERATION STEP
    // --------------------------------------------------

    @Override
    public boolean step() {

        if (acceptedEdges >= requiredEdges) {

            currentHead = null;
            return false;
        }

        if (edgeIndex >= edges.length) {

            currentHead = null;

            throw new IllegalStateException(
                    "Kruskal's algorithm exhausted all edges before "
                            + "connecting every cell. The maze graph may be disconnected."
            );
        }

        try {

            // ------------------------------------------
            // GET NEXT EDGE
            // ------------------------------------------

            long encodedEdge = edges[edgeIndex++];

            int indexA = (int) (encodedEdge >>> 32);
            int indexB = (int) encodedEdge;

            Cell a = cells[indexA];
            Cell b = cells[indexB];

            currentHead = a;

            // ------------------------------------------
            // FIND COMPONENT ROOTS
            // ------------------------------------------

            int rootA = find(indexA);
            int rootB = find(indexB);

            // ------------------------------------------
            // CONNECT DIFFERENT COMPONENTS
            // ------------------------------------------

            if (rootA != rootB) {

                grid.removeWalls(a, b);

                union(rootA, rootB);

                acceptedEdges++;
            }

            // ------------------------------------------
            // CHECK COMPLETION
            // ------------------------------------------

            if (acceptedEdges >= requiredEdges) {

                currentHead = null;
                return false;
            }

            if (edgeIndex >= edges.length) {

                currentHead = null;

                throw new IllegalStateException(
                        "Kruskal's algorithm could not connect all maze cells."
                );
            }

            return true;

        } catch (RuntimeException ex) {

            currentHead = null;

            LOGGER.log(
                    Level.SEVERE,
                    "Error during Kruskal's generation step.",
                    ex
            );

            throw ex;
        }
    }

    // --------------------------------------------------
    // FIND WITH PATH COMPRESSION
    // --------------------------------------------------

    /**
     * Iterative path compression.
     *
     * Avoids recursive calls while shortening parent chains.
     */
    private int find(int value) {

        if (value < 0 || value >= parent.length) {
            throw new IllegalArgumentException(
                    "Invalid disjoint-set index: " + value
            );
        }

        while (parent[value] != value) {

            parent[value] = parent[parent[value]];

            value = parent[value];
        }

        return value;
    }

    // --------------------------------------------------
    // UNION BY RANK
    // --------------------------------------------------

    private void union(int rootA, int rootB) {

        if (rootA == rootB) {
            return;
        }

        if (rank[rootA] < rank[rootB]) {

            parent[rootA] = rootB;

        } else if (rank[rootA] > rank[rootB]) {

            parent[rootB] = rootA;

        } else {

            parent[rootB] = rootA;

            rank[rootA]++;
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