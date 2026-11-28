package com.greytimes.mazinstuff.service;

import com.greytimes.mazinstuff.model.benchmark.BenchmarkResult;
import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.topology.TopologyType;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BenchmarkRunnerTest {

    @Test
    void countReachableCellsShouldIgnoreDisconnectedComponents() {

        MazeGrid grid = new MazeGrid(
                4,
                1,
                TopologyType.RECTANGULAR
        );

        Cell first = grid.getCell(0, 0);
        Cell second = grid.getCell(1, 0);
        Cell third = grid.getCell(2, 0);
        Cell fourth = grid.getCell(3, 0);

        // Create two separate connected components.

        grid.removeWalls(first, second);
        grid.removeWalls(third, fourth);

        // The first component contains the entrance.

        grid.createCustomOpenings(first, second);

        assertEquals(4, grid.getCellCount());

        assertEquals(
                2,
                BenchmarkRunner.countReachableCells(grid)
        );
    }

    @Test
    void isValidPathShouldRejectInvalidPaths() {

        MazeGrid grid = new MazeGrid(
                2,
                1,
                TopologyType.RECTANGULAR
        );

        Cell entrance = grid.getCell(0, 0);
        Cell exit = grid.getCell(1, 0);

        grid.removeWalls(entrance, exit);
        grid.createCustomOpenings(entrance, exit);

        assertTrue(
                BenchmarkRunner.isValidPath(
                        grid,
                        List.of(entrance, exit)
                )
        );

        assertFalse(
                BenchmarkRunner.isValidPath(
                        grid,
                        List.of(exit, entrance)
                )
        );

        assertFalse(
                BenchmarkRunner.isValidPath(
                        grid,
                        List.of(entrance)
                )
        );

        assertFalse(
                BenchmarkRunner.isValidPath(
                        grid,
                        null
                )
        );
    }

    @Test
    void benchmarkShouldSuccessfullyCompareAllSolvers() {

        List<BenchmarkResult> results =
                BenchmarkRunner.runBatch(
                        List.of("Recursive Backtracker (DFS)"),
                        List.of(
                                "Breadth-First Search (BFS)",
                                "Depth-First Search (DFS)",
                                "Dijkstra's Algorithm"
                        ),
                        TopologyType.RECTANGULAR,
                        1,
                        123456789L
                );

        // Three grid sizes and three solvers.

        assertEquals(9, results.size());

        for (BenchmarkResult result : results) {

            assertEquals(
                    1,
                    result.getSuccessfulGenerationIterations()
            );

            assertEquals(
                    0,
                    result.getFailedGenerationIterations()
            );

            assertEquals(
                    1,
                    result.getSuccessfulSolveIterations()
            );

            assertEquals(
                    0,
                    result.getFailedSolveIterations()
            );

            assertTrue(
                    Double.isFinite(result.getGridConstructionTimeMs())
            );

            assertTrue(
                    Double.isFinite(result.getGenerationTimeMs())
            );

            assertTrue(
                    Double.isFinite(result.getSolvingTimeMs())
            );

            assertTrue(result.getTotalReachableCells() > 0);
            assertTrue(result.getPathLength() > 0);
        }
    }

    @Test
    void solversForSameGeneratedMazeShouldShareGenerationMeasurements() {

        List<BenchmarkResult> results =
                BenchmarkRunner.runBatch(
                        List.of("Recursive Backtracker (DFS)"),
                        List.of(
                                "Breadth-First Search (BFS)",
                                "Depth-First Search (DFS)",
                                "Dijkstra's Algorithm"
                        ),
                        TopologyType.RECTANGULAR,
                        1,
                        987654321L
                );

        // The first three rows correspond to the 20x20 grid.

        assertEquals(3, results.size() - 6);

        BenchmarkResult bfs = results.get(0);
        BenchmarkResult dfs = results.get(1);
        BenchmarkResult dijkstra = results.get(2);

        assertEquals(bfs.getWidth(), dfs.getWidth());
        assertEquals(bfs.getWidth(), dijkstra.getWidth());

        assertEquals(
                bfs.getGridConstructionTimeMs(),
                dfs.getGridConstructionTimeMs()
        );

        assertEquals(
                bfs.getGenerationTimeMs(),
                dfs.getGenerationTimeMs()
        );

        assertEquals(
                bfs.getGenerationTimeMs(),
                dijkstra.getGenerationTimeMs()
        );

        assertEquals(
                bfs.getTotalReachableCells(),
                dfs.getTotalReachableCells()
        );

        assertEquals(
                bfs.getTotalReachableCells(),
                dijkstra.getTotalReachableCells()
        );
    }
}
