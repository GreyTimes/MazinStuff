
package com.greytimes.mazinstuff.service;

import com.greytimes.mazinstuff.generator.AldousBroderMazeGenerator;
import com.greytimes.mazinstuff.generator.DfsMazeGenerator;
import com.greytimes.mazinstuff.generator.KruskalsMazeGenerator;
import com.greytimes.mazinstuff.generator.MazeGenerator;
import com.greytimes.mazinstuff.generator.PrimsMazeGenerator;
import com.greytimes.mazinstuff.generator.WilsonsMazeGenerator;

import com.greytimes.mazinstuff.model.benchmark.BenchmarkResult;
import com.greytimes.mazinstuff.model.configuration.EntranceExitMode;
import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.topology.TopologyType;

import com.greytimes.mazinstuff.solver.BfsMazeSolver;
import com.greytimes.mazinstuff.solver.DfsMazeSolver;
import com.greytimes.mazinstuff.solver.DijkstraMazeSolver;
import com.greytimes.mazinstuff.solver.MazeSolver;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.Set;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Executes repeatable maze-generation and solver benchmarks.
 *
 * Every solver for a particular generator/size/iteration receives
 * the exact same generated MazeGrid.
 *
 * Grid construction, generation and solving are measured separately.
 */
public final class BenchmarkRunner {

    private static final Logger LOGGER =
            Logger.getLogger(BenchmarkRunner.class.getName());

    private static final int WARMUP_ITERATIONS = 1;

    /**
     * Additional protection against a generator that never terminates.
     * Individual generators also have their own safety limits.
     */
    private static final long MAX_GENERATION_STEPS = 12_000_000L;

    private static final double CANVAS_SIZE = 600.0;

    private BenchmarkRunner() {
    }

    public static List<BenchmarkResult> runBatch(
            List<String> generators,
            List<String> solvers,
            TopologyType topology,
            int iterations,
            long baseSeed
    ) {
        if (generators == null || solvers == null) {
            throw new IllegalArgumentException(
                    "Generator and solver selections cannot be null."
            );
        }

        if (iterations < 1) {
            throw new IllegalArgumentException(
                    "At least one measured iteration is required."
            );
        }

        if (iterations > 100) {
            throw new IllegalArgumentException(
                    "A maximum of 100 measured iterations is supported."
            );
        }

        if (generators.isEmpty() || solvers.isEmpty()) {
            return List.of();
        }

        TopologyType selectedTopology = topology != null
                ? topology
                : TopologyType.RECTANGULAR;

        List<int[]> gridSizes = getGridSizes(selectedTopology);
        List<BenchmarkResult> results = new ArrayList<>();

        for (int[] size : gridSizes) {
            int width = size[0];
            int height = size[1];

            for (String generatorName : generators) {

                // Validate the generator name before running the batch.
                createGenerator(generatorName);

                List<Long> gridConstructionTimes = new ArrayList<>();
                List<Long> generationTimes = new ArrayList<>();

                int failedGenerations = 0;

                Map<String, MazeSolver> solverInstances =
                        new LinkedHashMap<>();

                Map<String, SolverStatistics> solverStatistics =
                        new LinkedHashMap<>();

                for (String solverName : solvers) {
                    solverInstances.put(
                            solverName,
                            createSolver(solverName)
                    );

                    solverStatistics.put(
                            solverName,
                            new SolverStatistics()
                    );
                }

                //Warm-up grids are discarded and do not contribute
                // to the recorded measurements.

                for (int warmup = 0;
                     warmup < WARMUP_ITERATIONS;
                     warmup++) {

                    performWarmup(
                            selectedTopology,
                            width,
                            height,
                            generatorName,
                            solverInstances,
                            createSeed(
                                    baseSeed,
                                    selectedTopology,
                                    width,
                                    height,
                                    -1 - warmup
                            )
                    );
                }

                // MEASURED ITERATIONS

                for (int iteration = 0;
                     iteration < iterations;
                     iteration++) {

                    MazeGrid grid;

                    // GRID CONSTRUCTION

                    long gridStart = System.nanoTime();

                    try {
                        grid = createGrid(
                                selectedTopology,
                                width,
                                height
                        );

                    } catch (Exception ex) {
                        failedGenerations++;

                        LOGGER.log(
                                Level.WARNING,
                                "Grid construction failed for "
                                        + selectedTopology + " "
                                        + width + "x" + height,
                                ex
                        );

                        continue;
                    }

                    long gridConstructionNanos =
                            System.nanoTime() - gridStart;

                    // Record immediately after successful construction.
                    // Keep this measurement even if maze generation fails.

                    gridConstructionTimes.add(gridConstructionNanos);

                    long seed = createSeed(
                            baseSeed,
                            selectedTopology,
                            width,
                            height,
                            iteration
                    );

                    Random random = new Random(seed);

                    // MAZE GENERATION

                    long generationNanos;
                    int reachableCells;

                    try {
                        MazeGenerator generator =
                                createGenerator(generatorName);

                        generationNanos = generateMaze(
                                generator,
                                grid,
                                random
                        );

                        // Count reachable cells exactly once.

                        reachableCells = countReachableCells(grid);

                        if (reachableCells != grid.getCellCount()) {
                            throw new IllegalStateException(
                                    "Generated maze is disconnected. "
                                            + "Reachable cells: "
                                            + reachableCells
                                            + ", total cells: "
                                            + grid.getCellCount()
                            );
                        }

                    } catch (Exception ex) {
                        failedGenerations++;

                        LOGGER.log(
                                Level.WARNING,
                                "Generation failed for "
                                        + generatorName
                                        + " / "
                                        + selectedTopology
                                        + " / iteration "
                                        + (iteration + 1),
                                ex
                        );

                        continue;
                    }

                    // Accept the generation measurement only after
                    // validating the complete maze graph.

                    generationTimes.add(generationNanos);

                    // SOLVER COMPARISON
                    //
                    // Every solver receives the same grid.
                    // Solvers must not mutate the maze.

                    for (Map.Entry<String, MazeSolver> entry
                            : solverInstances.entrySet()) {

                        String solverName = entry.getKey();
                        MazeSolver solver = entry.getValue();

                        SolverStatistics statistics =
                                solverStatistics.get(solverName);

                        statistics.reachableCells.add(reachableCells);

                        long solveStart = System.nanoTime();

                        try {
                            List<Cell> path = solver.solve(grid);

                            long solveNanos =
                                    System.nanoTime() - solveStart;

                            statistics.solveTimes.add(solveNanos);

                            statistics.nodesVisited.add(
                                    solver.getNodesVisited()
                            );

                            if (isValidPath(grid, path)) {
                                statistics.successfulSolves++;
                                statistics.pathLengths.add(path.size());

                            } else {
                                statistics.failedSolves++;

                                LOGGER.warning(
                                        solverName
                                                + " returned an invalid path for "
                                                + generatorName
                                                + " / "
                                                + selectedTopology
                                );
                            }

                        } catch (Exception ex) {
                            long solveNanos =
                                    System.nanoTime() - solveStart;

                            statistics.solveTimes.add(solveNanos);

                            statistics.nodesVisited.add(
                                    solver.getNodesVisited()
                            );

                            statistics.failedSolves++;

                            LOGGER.log(
                                    Level.WARNING,
                                    "Solver failed: " + solverName,
                                    ex
                            );
                        }
                    }
                }

                // CREATE ONE RESULT PER SOLVER

                for (Map.Entry<String, SolverStatistics> entry
                        : solverStatistics.entrySet()) {

                    String solverName = entry.getKey();
                    SolverStatistics statistics = entry.getValue();

                    results.add(new BenchmarkResult(
                            selectedTopology.name(),
                            generatorName,
                            solverName,
                            width,
                            height,

                            medianMilliseconds(gridConstructionTimes),
                            medianMilliseconds(generationTimes),
                            medianMilliseconds(statistics.solveTimes),

                            medianInteger(statistics.nodesVisited),
                            medianInteger(statistics.pathLengths),
                            medianInteger(statistics.reachableCells),

                            generationTimes.size(),
                            failedGenerations,

                            statistics.successfulSolves,
                            statistics.failedSolves
                    ));
                }
            }
        }

        return results;
    }

    // GRID CONSTRUCTION

    private static MazeGrid createGrid(
            TopologyType topology,
            int width,
            int height
    ) {
        MazeGrid grid = switch (topology) {
            case HEXAGONAL, TRIANGULAR ->
                    new MazeGrid(width, width, topology);

            case RECTANGULAR, CIRCULAR ->
                    new MazeGrid(width, height, topology);
        };

        // Establish screen coordinates before solving.
        // Dijkstra currently uses cell screen-center distances.

        switch (topology) {
            case CIRCULAR ->
                    grid.layoutCircularGrid(
                            CANVAS_SIZE,
                            CANVAS_SIZE,
                            0.0
                    );

            case HEXAGONAL ->
                    grid.layoutHexagonalGrid(
                            CANVAS_SIZE,
                            CANVAS_SIZE,
                            0.0
                    );

            case TRIANGULAR ->
                    grid.layoutTriangularGrid(
                            CANVAS_SIZE,
                            CANVAS_SIZE,
                            0.0
                    );

            case RECTANGULAR -> {
                // Rectangular cells already have unit model coordinates.
            }
        }

        return grid;
    }

    // GENERATION

    private static long generateMaze(
            MazeGenerator generator,
            MazeGrid grid,
            Random random
    ) {
        long start = System.nanoTime();

        generator.initialize(grid, random);

        long steps = 0;

        while (generator.step()) {
            steps++;

            if (steps > MAX_GENERATION_STEPS) {
                throw new IllegalStateException(
                        "Benchmark generation exceeded its safety limit."
                );
            }
        }

        // Configure endpoints after generation.

        grid.createOpenings(
                EntranceExitMode.LEFT_TO_RIGHT,
                random
        );

        return System.nanoTime() - start;
    }

    // WARM-UP

    private static void performWarmup(
            TopologyType topology,
            int width,
            int height,
            String generatorName,
            Map<String, MazeSolver> solvers,
            long seed
    ) {
        try {
            MazeGrid grid = createGrid(
                    topology,
                    width,
                    height
            );

            MazeGenerator generator = createGenerator(generatorName);

            generateMaze(
                    generator,
                    grid,
                    new Random(seed)
            );

            if (countReachableCells(grid) != grid.getCellCount()) {
                throw new IllegalStateException(
                        "Warm-up maze was disconnected."
                );
            }

            // Warm every selected solver using the same warm-up maze.

            for (MazeSolver solver : solvers.values()) {
                solver.solve(grid);
            }

        } catch (Exception ex) {
            // Warm-up failures are logged but do not invalidate
            // subsequent measured iterations.

            LOGGER.log(
                    Level.FINE,
                    "Benchmark warm-up failed.",
                    ex
            );
        }
    }

    // GENERATOR FACTORY

    private static MazeGenerator createGenerator(String name) {
        if (name == null) {
            throw new IllegalArgumentException(
                    "Generator name cannot be null."
            );
        }

        return switch (name) {
            case "Recursive Backtracker (DFS)",
                 "Depth-First Search (DFS)",
                 "DFS" -> new DfsMazeGenerator();

            case "Randomized Prim's" ->
                    new PrimsMazeGenerator();

            case "Randomized Kruskal's" ->
                    new KruskalsMazeGenerator();

            case "Aldous-Broder" ->
                    new AldousBroderMazeGenerator();

            case "Wilson's" ->
                    new WilsonsMazeGenerator();

            default -> throw new IllegalArgumentException(
                    "Unknown maze generator: " + name
            );
        };
    }

    // SOLVER FACTORY

    private static MazeSolver createSolver(String name) {
        if (name == null) {
            throw new IllegalArgumentException(
                    "Solver name cannot be null."
            );
        }

        return switch (name) {
            case "Depth-First Search (DFS)", "DFS" ->
                    new DfsMazeSolver();

            case "Dijkstra's Algorithm" ->
                    new DijkstraMazeSolver();

            case "Breadth-First Search (BFS)", "BFS" ->
                    new BfsMazeSolver();

            default -> throw new IllegalArgumentException(
                    "Unknown maze solver: " + name
            );
        };
    }

    // CONNECTIVITY VALIDATION

    /**
     * Counts cells reachable from the entrance through open passages.
     *
     * Package-private so it can also be tested directly.
     */
    static int countReachableCells(MazeGrid grid) {
        if (grid == null) {
            return 0;
        }

        Cell entrance = grid.getEntranceCell();

        if (entrance == null) {
            return 0;
        }

        Set<Cell> visited = new HashSet<>();
        Queue<Cell> queue = new ArrayDeque<>();

        visited.add(entrance);
        queue.add(entrance);

        while (!queue.isEmpty()) {
            Cell current = queue.remove();

            for (Map.Entry<Cell, Boolean> edge
                    : current.getNeighbors().entrySet()) {

                Cell neighbor = edge.getKey();

                if (Boolean.TRUE.equals(edge.getValue())
                        && neighbor != null
                        && visited.add(neighbor)) {

                    queue.add(neighbor);
                }
            }
        }

        return visited.size();
    }

    // PATH VALIDATION

    /**
     * Verifies that a solver returned a complete path consisting
     * exclusively of open, bidirectional maze passages.
     */
    static boolean isValidPath(
            MazeGrid grid,
            List<Cell> path
    ) {
        if (grid == null
                || path == null
                || path.isEmpty()) {
            return false;
        }

        Cell entrance = grid.getEntranceCell();
        Cell exit = grid.getExitCell();

        if (entrance == null || exit == null) {
            return false;
        }

        if (path.get(0) != entrance
                || path.get(path.size() - 1) != exit) {
            return false;
        }

        for (int i = 1; i < path.size(); i++) {
            Cell previous = path.get(i - 1);
            Cell current = path.get(i);

            if (previous == null || current == null) {
                return false;
            }

            if (!previous.isPassageOpenTo(current)
                    || !current.isPassageOpenTo(previous)) {
                return false;
            }
        }

        return true;
    }

    // GRID SIZES

    private static List<int[]> getGridSizes(TopologyType topology) {
        return switch (topology) {
            case CIRCULAR -> List.of(
                    new int[]{12, 6},
                    new int[]{16, 8},
                    new int[]{20, 10}
            );

            case HEXAGONAL -> List.of(
                    new int[]{3, 3},
                    new int[]{4, 4},
                    new int[]{5, 5}
            );

            case TRIANGULAR -> List.of(
                    new int[]{6, 6},
                    new int[]{10, 10},
                    new int[]{14, 14}
            );

            case RECTANGULAR -> List.of(
                    new int[]{20, 20},
                    new int[]{35, 35},
                    new int[]{50, 50}
            );
        };
    }

    // REPRODUCIBLE SEEDS

    /**
     * Generates deterministic seeds independent of the selected
     * generator and solver ordering.
     *
     * Equivalent iterations across different generators therefore
     * begin with the same random seed.
     */
    private static long createSeed(
            long baseSeed,
            TopologyType topology,
            int width,
            int height,
            int iteration
    ) {
        long value = baseSeed;

        value ^= ((long) topology.ordinal() + 1)
                * 0x9E3779B97F4A7C15L;

        value ^= ((long) width << 32)
                ^ (height & 0xFFFFFFFFL);

        value += 0x9E3779B97F4A7C15L
                * (iteration + 2L);

        // SplitMix64 finalizer.

        value = (value ^ (value >>> 30))
                * 0xBF58476D1CE4E5B9L;

        value = (value ^ (value >>> 27))
                * 0x94D049BB133111EBL;

        return value ^ (value >>> 31);
    }

    // MEDIAN CALCULATIONS

    private static double medianMilliseconds(List<Long> nanoseconds) {
        if (nanoseconds.isEmpty()) {
            return Double.NaN;
        }

        List<Long> sorted = new ArrayList<>(nanoseconds);
        Collections.sort(sorted);

        int middle = sorted.size() / 2;

        double medianNanos;

        if (sorted.size() % 2 == 0) {
            medianNanos = (
                    sorted.get(middle - 1) / 2.0
                            + sorted.get(middle) / 2.0
            );
        } else {
            medianNanos = sorted.get(middle);
        }

        return medianNanos / 1_000_000.0;
    }

    private static int medianInteger(List<Integer> values) {
        if (values.isEmpty()) {
            return 0;
        }

        List<Integer> sorted = new ArrayList<>(values);
        Collections.sort(sorted);

        int middle = sorted.size() / 2;

        if (sorted.size() % 2 == 0) {
            return (int) Math.round(
                    (sorted.get(middle - 1) / 2.0)
                            + (sorted.get(middle) / 2.0)
            );
        }

        return sorted.get(middle);
    }

    // INTERNAL STATISTICS

    private static final class SolverStatistics {

        private final List<Long> solveTimes = new ArrayList<>();
        private final List<Integer> nodesVisited = new ArrayList<>();
        private final List<Integer> pathLengths = new ArrayList<>();
        private final List<Integer> reachableCells = new ArrayList<>();

        private int successfulSolves;
        private int failedSolves;
    }
}
