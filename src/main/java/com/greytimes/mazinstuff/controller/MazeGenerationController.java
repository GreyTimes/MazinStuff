package com.greytimes.mazinstuff.controller;

import com.greytimes.mazinstuff.document.MazeDocument;
import com.greytimes.mazinstuff.document.MazeGenerationSettings;
import com.greytimes.mazinstuff.generator.*;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.util.Duration;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;

import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.configuration.EntranceExitMode;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.topology.TopologyType;

import com.greytimes.mazinstuff.solver.BfsMazeSolver;
import com.greytimes.mazinstuff.solver.DfsMazeSolver;
import com.greytimes.mazinstuff.solver.DijkstraMazeSolver;
import com.greytimes.mazinstuff.solver.MazeSolver;

import com.greytimes.mazinstuff.view.rendering.CircularRenderer;
import com.greytimes.mazinstuff.view.rendering.HexagonalRenderer;
import com.greytimes.mazinstuff.view.rendering.MazeCanvas;
import com.greytimes.mazinstuff.view.rendering.RectangularRenderer;
import com.greytimes.mazinstuff.view.rendering.TriangularRenderer;

import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class MazeGenerationController {

    private static final Logger LOGGER =
            Logger.getLogger(MazeGenerationController.class.getName());

    private static final double CANVAS_SIZE = 600.0;
    private static final double GEOMETRY_PADDING = 22.0;

    private static final double MIN_ANIMATION_DELAY_MS = 1.0;
    private static final double DEFAULT_ANIMATION_DELAY_MS = 30.0;

    private Timeline animationTimeline;

    private final ReadOnlyBooleanWrapper generationRunning =
            new ReadOnlyBooleanWrapper(false);

    private final ReadOnlyBooleanWrapper generationPaused =
            new ReadOnlyBooleanWrapper(false);

    private final Dependencies dependencies;

    // DEPENDENCIES

    public record Dependencies(
            MazeCanvas mazeCanvas,
            Supplier<MazeDocument> documentSupplier,
            ComboBox<TopologyType> shapeCombo,
            ComboBox<EntranceExitMode> entranceExitModeCombo,
            ComboBox<String> solverCombo,
            ToggleButton showSolutionToggle,
            TextField seedTextField,
            Label openingStatusLabel,
            BooleanSupplier playMode,
            Runnable stopMovementAnimation,
            Runnable spawnPlayer,
            Consumer<Boolean> updateCustomSelection,
            IntConsumer updateStatistics
    ) { }

    // CONSTRUCTOR

    public MazeGenerationController(Dependencies dependencies) {

        this.dependencies = Objects.requireNonNull(
                dependencies,
                "Generation controller dependencies cannot be null."
        );

        Objects.requireNonNull(
                dependencies.documentSupplier(),
                "Document supplier cannot be null."
        );
    }

    public ReadOnlyBooleanProperty generationRunningProperty() {
        return generationRunning.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty generationPausedProperty() {
        return generationPaused.getReadOnlyProperty();
    }

    public boolean isGenerationRunning() {
        return generationRunning.get();
    }

    public void pauseGeneration() {
        if (animationTimeline != null &&
                animationTimeline.getStatus() == Timeline.Status.RUNNING) {
            animationTimeline.pause();
            generationPaused.set(true);
        }
    }

    public void resumeGeneration() {
        if (animationTimeline != null &&
                animationTimeline.getStatus() == Timeline.Status.PAUSED) {
            animationTimeline.play();
            generationPaused.set(false);
        }
    }

    public void stopGeneration() {
        if (animationTimeline == null) return;

        stopActiveTimeline();
        dependencies.entranceExitModeCombo().setDisable(false);
        dependencies.updateCustomSelection().accept(false);
        dependencies.mazeCanvas().setCurrentHead(null);
        dependencies.updateStatistics().accept(-1);
        dependencies.openingStatusLabel().setText("Generation stopped.");
    }

    // ACTIVE DOCUMENT ACCESS

    private MazeDocument getActiveDocument() {
        return dependencies.documentSupplier().get();
    }

    /**
     * Returns whether the supplied document is still the active document.
     *
     * Generation animations are tied to the document that started them.
     * This prevents an obsolete animation from drawing into another
     * document's canvas.
     */
    private boolean isActiveDocument(MazeDocument document) {
        return document != null
                && getActiveDocument() == document;
    }

    // GENERATE MAZE

    public void startGenerationAnimation(
            int width,
            int height,
            double animDelay,
            double complexityFactor,
            String algorithm
    ) {

        MazeDocument document = getActiveDocument();

        if (document == null) {
            LOGGER.warning("Cannot generate a maze without an active document.");

            dependencies.openingStatusLabel().setText(
                    "Generation failed: no active maze document."
            );

            return;
        }

        MazeCanvas mazeCanvas = dependencies.mazeCanvas();

        ComboBox<TopologyType> shapeCombo =
                dependencies.shapeCombo();

        ComboBox<EntranceExitMode> entranceExitModeCombo =
                dependencies.entranceExitModeCombo();

        // VALIDATE INPUT

        if (width <= 0 || height <= 0) {

            LOGGER.warning("Invalid maze dimensions.");

            dependencies.openingStatusLabel().setText(
                    "Generation failed: invalid maze dimensions."
            );

            return;
        }

        TopologyType topology = shapeCombo.getValue();

        EntranceExitMode openingMode =
                entranceExitModeCombo.getValue();

        if (topology == null || openingMode == null) {

            dependencies.openingStatusLabel().setText(
                    "Please select a topology and entrance/exit mode."
            );

            return;
        }

        // STOP PREVIOUS ANIMATIONS

        stopActiveTimeline();

        dependencies.stopMovementAnimation().run();

        dependencies.updateCustomSelection().accept(false);

        dependencies.openingStatusLabel().setText(
                "Generating maze..."
        );

        // PARSE SEED

        long seedToUse = parseSeed();

        Random seededRandom = new Random(seedToUse);

        // STORE GENERATION STATE IN THE DOCUMENT

        String savedAlgorithm =
                algorithm == null || algorithm.isBlank()
                        ? MazeGenerationSettings.DEFAULT_ALGORITHM
                        : algorithm.trim();

        int effectiveHeight =
                topology == TopologyType.HEXAGONAL
                        || topology == TopologyType.TRIANGULAR
                        ? width
                        : height;

        document.setSeed(seedToUse);

        document.setGenerationSettings(
                new MazeGenerationSettings(
                        topology,
                        width,
                        effectiveHeight,
                        openingMode,
                        savedAlgorithm,
                        complexityFactor
                )
        );

        // SELECT GENERATOR

        MazeGenerator generator = createGenerator(algorithm);

        // CREATE GRID

        MazeGrid grid = switch (topology) {

            case HEXAGONAL, TRIANGULAR ->
                    new MazeGrid(width, width, topology);

            case RECTANGULAR, CIRCULAR ->
                    new MazeGrid(width, height, topology);
        };

        // INITIALIZE CELL STATES

        boolean fogActive = document.isFogOfWarEnabled();

        for (Cell cell : grid.getAllCells()) {

            cell.visited = false;

            cell.discovered = !fogActive;
        }

        // RESPONSIVE WORKSPACE DIMENSIONS

        double[] workspace = calculateWorkspace(
                mazeCanvas,
                topology,
                width,
                height
        );

        double renderWidth = workspace[0];

        double renderHeight = workspace[1];

        // INITIALIZE GENERATION STATE

        try {

            /*
             * Group canvas changes together.
             *
             * Renderer replacement, resizing, grid assignment,
             * and visual-state resets now produce one initial draw.
             */

            mazeCanvas.batchUpdate(() -> {

                // SELECT RENDERER

                switch (topology) {

                    case RECTANGULAR ->
                            mazeCanvas.setRenderer(
                                    new RectangularRenderer()
                            );

                    case CIRCULAR ->
                            mazeCanvas.setRenderer(
                                    new CircularRenderer()
                            );

                    case HEXAGONAL ->
                            mazeCanvas.setRenderer(
                                    new HexagonalRenderer()
                            );

                    case TRIANGULAR ->
                            mazeCanvas.setRenderer(
                                    new TriangularRenderer()
                            );
                }

                // RESIZE CANVAS AND APPLY TOPOLOGY GEOMETRY

                switch (topology) {

                    case RECTANGULAR -> {

                        mazeCanvas.resizeCanvas(
                                renderWidth,
                                renderHeight
                        );

                        double cellWidth = renderWidth / width;

                        double cellHeight = renderHeight / height;

                        for (Cell cell : grid.getAllCells()) {

                            cell.screenX =
                                    (cell.x + 0.5) * cellWidth;

                            cell.screenY =
                                    (cell.y + 0.5) * cellHeight;
                        }
                    }

                    case CIRCULAR -> {

                        mazeCanvas.resizeCanvas(
                                renderWidth,
                                renderHeight
                        );

                        grid.layoutCircularGrid(
                                renderWidth,
                                renderHeight,
                                GEOMETRY_PADDING
                        );
                    }

                    case HEXAGONAL -> {

                        mazeCanvas.resizeCanvas(
                                renderWidth,
                                renderHeight
                        );

                        grid.layoutHexagonalGrid(
                                renderWidth,
                                renderHeight,
                                GEOMETRY_PADDING
                        );
                    }

                    case TRIANGULAR -> {

                        mazeCanvas.resizeCanvas(
                                renderWidth,
                                renderHeight
                        );

                        grid.layoutTriangularGrid(
                                renderWidth,
                                renderHeight,
                                GEOMETRY_PADDING
                        );
                    }
                }

                // ASSIGN GRID TO DOCUMENT

                document.setGrid(grid);

                // RESET CANVAS STATE

                mazeCanvas.setGrid(grid);

                mazeCanvas.setSolvedPath(null);

                mazeCanvas.setCurrentHead(null);

                mazeCanvas.setPlayerCell(null);

                mazeCanvas.setFogOfWarActive(
                        fogActive,
                        document.getFogRadius()
                );
            });

            // RESET GAMEPLAY AND STATISTICS

            dependencies.updateStatistics().accept(-1);

            dependencies.showSolutionToggle().setSelected(false);

            dependencies.showSolutionToggle().setText(
                    "Show Solution"
            );

            // INITIALIZE GENERATOR

            generator.initialize(
                    grid,
                    seededRandom
            );

        } catch (RuntimeException ex) {

            LOGGER.log(
                    Level.SEVERE,
                    "Failed to initialize maze generation.",
                    ex
            );

            dependencies.entranceExitModeCombo().setDisable(false);

            dependencies.openingStatusLabel().setText(
                    "Generation initialization failed: " + ex.getMessage()
            );

            return;
        }

        // GENERATION TIMELINE

        double safeDelay = Double.isFinite(animDelay)
                ? Math.max(MIN_ANIMATION_DELAY_MS, animDelay)
                : DEFAULT_ANIMATION_DELAY_MS;

        Timeline timeline = new Timeline();

        animationTimeline = timeline;

        generationRunning.set(true);
        generationPaused.set(false);

        KeyFrame keyFrame = new KeyFrame(
                Duration.millis(safeDelay),

                event -> {

                    // IGNORE OBSOLETE TIMELINES

                    if (animationTimeline != timeline) {

                        timeline.stop();

                        return;
                    }

                    // DO NOT DRAW INTO ANOTHER DOCUMENT'S CANVAS

                    if (!isActiveDocument(document)) {

                        stopActiveTimeline();

                        return;
                    }

                    try {

                        boolean running = generator.step();

                        // UPDATE GENERATION HEAD

                        mazeCanvas.setCurrentHead(
                                generator.getCurrentHead()
                        );

                        // GENERATION FINISHED

                        if (!running) {

                            finishGeneration(
                                    timeline,
                                    document,
                                    grid,
                                    seededRandom,
                                    complexityFactor,
                                    openingMode
                            );
                        }

                    } catch (RuntimeException ex) {

                        handleGenerationFailure(
                                timeline,
                                document,
                                ex
                        );
                    }
                }
        );

        timeline.getKeyFrames().add(keyFrame);

        timeline.setCycleCount(Timeline.INDEFINITE);

        entranceExitModeCombo.setDisable(true);

        timeline.play();
    }

    // STOP ACTIVE TIMELINE

    private void stopActiveTimeline() {
        if (animationTimeline != null) {
            animationTimeline.stop();
            animationTimeline = null;
        }

        generationRunning.set(false);
        generationPaused.set(false);
    }

    // SEED PARSING

    private long parseSeed() {

        try {

            String text = dependencies.seedTextField().getText();

            if (text == null || text.isBlank()) {
                return System.currentTimeMillis();
            }

            try {

                return Long.parseLong(text.trim());

            } catch (NumberFormatException ex) {

                // Text seeds remain deterministic.

                return text.hashCode();
            }

        } catch (RuntimeException ex) {

            LOGGER.log(
                    Level.WARNING,
                    "Could not read the seed. Using current time.",
                    ex
            );

            return System.currentTimeMillis();
        }
    }

    // GENERATOR FACTORY

    private static MazeGenerator createGenerator(String algorithm) {

        if (algorithm == null) {
            algorithm = "";
        }

        return switch (algorithm) {

            case "Randomized Prim's" ->
                    new PrimsMazeGenerator();

            case "Randomized Kruskal's" ->
                    new KruskalsMazeGenerator();

            case "Aldous-Broder" ->
                    new AldousBroderMazeGenerator();

            case "Wilson's" ->
                    new WilsonsMazeGenerator();

            default ->
                    new DfsMazeGenerator();
        };
    }

    // RESPONSIVE WORKSPACE

    private static double[] calculateWorkspace(
            MazeCanvas mazeCanvas,
            TopologyType topology,
            int width,
            int height
    ) {

        Scene currentScene = mazeCanvas.getScene();

        double availableWidth = currentScene != null
                ? Math.max(
                300.0,
                currentScene.getWidth() - 340.0
        )
                : CANVAS_SIZE;

        double availableHeight = currentScene != null
                ? Math.max(
                300.0,
                currentScene.getHeight() - 40.0
        )
                : CANVAS_SIZE;

        double renderWidth;

        double renderHeight;

        if (topology == TopologyType.RECTANGULAR) {

            double gridAspect = (double) width / height;

            if (availableWidth / availableHeight > gridAspect) {

                renderWidth = availableHeight * gridAspect;

                renderHeight = availableHeight;

            } else {

                renderWidth = availableWidth;

                renderHeight = availableWidth / gridAspect;
            }

        } else {

            double size = Math.min(
                    availableWidth,
                    availableHeight
            );

            renderWidth = size;

            renderHeight = size;
        }

        return new double[]{
                Math.max(1.0, renderWidth),
                Math.max(1.0, renderHeight)
        };
    }

    // GENERATION COMPLETION

    private void finishGeneration(
            Timeline timeline,
            MazeDocument document,
            MazeGrid grid,
            Random seededRandom,
            double complexityFactor,
            EntranceExitMode openingMode
    ) {

        timeline.stop();

        if (animationTimeline != timeline) return;

        animationTimeline = null;

        if (!isActiveDocument(document)) {
            generationRunning.set(false);
            generationPaused.set(false);
            return;
        }

        dependencies.entranceExitModeCombo().setDisable(false);

        try {

            // APPLY COMPLEXITY

            grid.applyComplexityFactor(
                    complexityFactor,
                    seededRandom
            );

            // CREATE ENTRANCE AND EXIT

            boolean requiresCustomSelection =
                    openingMode == EntranceExitMode.CUSTOM;

            if (requiresCustomSelection) {

                grid.createOpenings(
                        EntranceExitMode.CUSTOM,
                        seededRandom
                );

                dependencies.updateCustomSelection().accept(true);

                dependencies.openingStatusLabel().setText(
                        "Custom selection: click a cell to set START. "
                                + "Then click another cell to set END."
                );

            } else {

                dependencies.updateCustomSelection().accept(false);

                grid.createOpenings(
                        openingMode,
                        seededRandom
                );

                dependencies.openingStatusLabel().setText(
                        "Entrance and exit configured: " + openingMode
                );
            }

            // UPDATE FINAL CANVAS STATE

            boolean shouldShowSolution =
                    dependencies.showSolutionToggle().isSelected()
                            && !requiresCustomSelection;

            /*
             * The final head removal and solution update are grouped
             * into a single canvas render.
             */

            dependencies.mazeCanvas().batchUpdate(() -> {

                dependencies.mazeCanvas().setCurrentHead(null);

                if (shouldShowSolution) {

                    solveAndDisplayPath(document);

                } else {

                    document.setSolutionPath(null);

                    dependencies.mazeCanvas().setSolvedPath(null);

                    dependencies.updateStatistics().accept(-1);
                }
            });

            // SPAWN PLAYER

            if (dependencies.playMode().getAsBoolean()
                    && grid.getEntranceCell() != null
                    && grid.getExitCell() != null) {

                dependencies.spawnPlayer().run();
            }

        } catch (RuntimeException ex) {

            LOGGER.log(
                    Level.SEVERE,
                    "Failed while finalizing maze generation.",
                    ex
            );

            dependencies.updateCustomSelection().accept(false);

            dependencies.openingStatusLabel().setText(
                    "Maze generated, but finalization failed: " + ex.getMessage()
            );
        }
        finally {
            generationRunning.set(false);
            generationPaused.set(false);
        }
    }

    // GENERATION FAILURE

    private void handleGenerationFailure(
            Timeline timeline,
            MazeDocument document,
            RuntimeException exception
    ) {

        timeline.stop();

        if (animationTimeline == timeline) {
            animationTimeline = null;
            generationRunning.set(false);
            generationPaused.set(false);
        }

        LOGGER.log(
                Level.SEVERE,
                "Maze generation failed.",
                exception
        );

        // Only update the displayed controls if this document
        // is still the active document.

        if (!isActiveDocument(document)) {
            return;
        }

        dependencies.entranceExitModeCombo().setDisable(false);

        dependencies.updateCustomSelection().accept(false);

        dependencies.mazeCanvas().batchUpdate(
                () -> dependencies.mazeCanvas().setCurrentHead(null)
        );

        dependencies.updateStatistics().accept(-1);

        String message = exception.getMessage();

        if (message == null || message.isBlank()) {
            message = exception.getClass().getSimpleName();
        }

        dependencies.openingStatusLabel().setText(
                "Maze generation failed: " + message
        );
    }

    // SOLVE AND DISPLAY PATH

    /**
     * Solves the maze belonging to the currently active document.
     */
    public void solveAndDisplayPath() {

        MazeDocument document = getActiveDocument();

        if (document == null) {
            return;
        }

        solveAndDisplayPath(document);
    }

    /**
     * Solves a particular document and stores the result in that document.
     */
    private void solveAndDisplayPath(MazeDocument document) {

        if (!isActiveDocument(document)) {
            return;
        }

        MazeGrid grid = document.getGrid();

        MazeCanvas mazeCanvas = dependencies.mazeCanvas();

        if (grid == null
                || grid.getEntranceCell() == null
                || grid.getExitCell() == null) {

            document.setSolutionPath(null);

            mazeCanvas.setSolvedPath(null);

            dependencies.updateStatistics().accept(-1);

            return;
        }

        String selectedSolverName = Objects.requireNonNullElse(
                dependencies.solverCombo().getValue(),
                ""
        );

        MazeSolver solver = switch (selectedSolverName) {

            case "Depth-First Search (DFS)" ->
                    new DfsMazeSolver();

            case "Dijkstra's Algorithm" ->
                    new DijkstraMazeSolver();

            default ->
                    new BfsMazeSolver();
        };

        List<Cell> path = solver.solve(grid);

        if (path != null && !path.isEmpty()) {

            document.setSolutionPath(path);

            mazeCanvas.setSolvedPath(
                    document.getSolutionPath()
            );

            dependencies.updateStatistics().accept(
                    path.size()
            );

        } else {

            document.setSolutionPath(null);

            mazeCanvas.setSolvedPath(null);

            dependencies.updateStatistics().accept(-1);
        }
    }
}
