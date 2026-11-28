package com.greytimes.mazinstuff.model.benchmark;

import java.util.Locale;

public class BenchmarkResult {

    private final String topology;
    private final String generatorName;
    private final String solverName;

    private final int width;
    private final int height;

    private final double gridConstructionTimeMs;
    private final double generationTimeMs;
    private final double solvingTimeMs;

    private final int nodesVisited;
    private final int pathLength;
    private final int totalReachableCells;
    private final double pathEfficiencyRatio;

    private final int successfulGenerationIterations;
    private final int failedGenerationIterations;
    private final int successfulSolveIterations;
    private final int failedSolveIterations;

    public BenchmarkResult(
            String topology,
            String generatorName,
            String solverName,
            int width,
            int height,
            double gridConstructionTimeMs,
            double generationTimeMs,
            double solvingTimeMs,
            int nodesVisited,
            int pathLength,
            int totalReachableCells,
            int successfulGenerationIterations,
            int failedGenerationIterations,
            int successfulSolveIterations,
            int failedSolveIterations
    ) {
        this.topology = topology;
        this.generatorName = generatorName;
        this.solverName = solverName;

        this.width = width;
        this.height = height;

        this.gridConstructionTimeMs = gridConstructionTimeMs;
        this.generationTimeMs = generationTimeMs;
        this.solvingTimeMs = solvingTimeMs;

        this.nodesVisited = nodesVisited;
        this.pathLength = pathLength;
        this.totalReachableCells = totalReachableCells;

        this.pathEfficiencyRatio = totalReachableCells > 0
                ? (double) pathLength / totalReachableCells
                : 0.0;

        this.successfulGenerationIterations = successfulGenerationIterations;
        this.failedGenerationIterations = failedGenerationIterations;
        this.successfulSolveIterations = successfulSolveIterations;
        this.failedSolveIterations = failedSolveIterations;
    }

    /**
     * Backward-compatible constructor.
     */
    public BenchmarkResult(
            String topology,
            String generatorName,
            String solverName,
            int width,
            int height,
            long generationTimeMs,
            long solvingTimeMs,
            int nodesVisited,
            int pathLength,
            int totalReachableCells
    ) {
        this(
                topology,
                generatorName,
                solverName,
                width,
                height,
                0.0,
                generationTimeMs,
                solvingTimeMs,
                nodesVisited,
                pathLength,
                totalReachableCells,
                1,
                0,
                pathLength > 0 ? 1 : 0,
                pathLength > 0 ? 0 : 1
        );
    }

    public String getTopology() {
        return topology;
    }

    public String getGeneratorName() {
        return generatorName;
    }

    public String getSolverName() {
        return solverName;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public double getGridConstructionTimeMs() {
        return gridConstructionTimeMs;
    }

    public double getGenerationTimeMs() {
        return generationTimeMs;
    }

    public double getSolvingTimeMs() {
        return solvingTimeMs;
    }

    public int getNodesVisited() {
        return nodesVisited;
    }

    public int getPathLength() {
        return pathLength;
    }

    public int getTotalReachableCells() {
        return totalReachableCells;
    }

    public double getPathEfficiencyRatio() {
        return pathEfficiencyRatio;
    }

    public int getSuccessfulGenerationIterations() {
        return successfulGenerationIterations;
    }

    public int getFailedGenerationIterations() {
        return failedGenerationIterations;
    }

    public int getSuccessfulSolveIterations() {
        return successfulSolveIterations;
    }

    public int getFailedSolveIterations() {
        return failedSolveIterations;
    }

    public String toCsvRow() {
        return String.join(",",
                csv(topology),
                csv(generatorName),
                csv(solverName),
                Integer.toString(width),
                Integer.toString(height),
                number(gridConstructionTimeMs),
                number(generationTimeMs),
                number(solvingTimeMs),
                Integer.toString(nodesVisited),
                Integer.toString(pathLength),
                Integer.toString(totalReachableCells),
                number(pathEfficiencyRatio),
                Integer.toString(successfulGenerationIterations),
                Integer.toString(failedGenerationIterations),
                Integer.toString(successfulSolveIterations),
                Integer.toString(failedSolveIterations)
        );
    }

    public static String getCsvHeader() {
        return "Topology,Generator,Solver,Width,Height,"
                + "GridConstructionTimeMs,GenerationTimeMs,SolvingTimeMs,"
                + "NodesVisited,PathLength,TotalReachableCells,"
                + "PathEfficiencyRatio,SuccessfulGenerations,FailedGenerations,"
                + "SuccessfulSolves,FailedSolves";
    }

    private static String csv(String value) {
        if (value == null) {
            return "\"\"";
        }

        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static String number(double value) {
        if (!Double.isFinite(value)) {
            return "";
        }

        return String.format(Locale.ROOT, "%.3f", value);
    }
}
