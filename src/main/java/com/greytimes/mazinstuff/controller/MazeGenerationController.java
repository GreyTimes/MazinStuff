package com.greytimes.mazinstuff.controller;

import com.greytimes.mazinstuff.document.MazeDocument;
import com.greytimes.mazinstuff.document.MazeGenerationSettings;

import com.greytimes.mazinstuff.generator.*;

import com.greytimes.mazinstuff.model.configuration.EntranceExitMode;
import com.greytimes.mazinstuff.model.grid.Cell;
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

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;

import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;

import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;

import javafx.util.Duration;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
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

    // ACTIVE DOCUMENT PROPERTIES

    private final ReadOnlyBooleanWrapper generationRunning =
            new ReadOnlyBooleanWrapper(false);

    private final ReadOnlyBooleanWrapper generationPaused =
            new ReadOnlyBooleanWrapper(false);

    // ONE TASK PER DOCUMENT

    private final Map<UUID, GenerationTask> generationTasks =
            new HashMap<>();

    private final Dependencies dependencies;

    private Function<MazeDocument, MazeCanvas> canvasResolver;
    private Predicate<MazeDocument> documentDisplayedPredicate;

    private MazeDocument displayedDocument;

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

    /**
     * Mutable state belonging to one document's generation operation.
     */
    private static final class GenerationTask {

        private final MazeDocument document;
        private final MazeGrid grid;
        private final MazeGenerator generator;
        private final Random seededRandom;

        private final double complexityFactor;
        private final EntranceExitMode openingMode;

        private Timeline timeline;

        private GenerationTask(
                MazeDocument document,
                MazeGrid grid,
                MazeGenerator generator,
                Random seededRandom,
                double complexityFactor,
                EntranceExitMode openingMode
        ) {
            this.document = document;
            this.grid = grid;
            this.generator = generator;
            this.seededRandom = seededRandom;
            this.complexityFactor = complexityFactor;
            this.openingMode = openingMode;
        }
    }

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

        canvasResolver = ignored -> dependencies.mazeCanvas();
        documentDisplayedPredicate = document ->
                document != null && document == dependencies.documentSupplier().get();
    }

    /**
     * Allows a document to keep rendering in the canvas belonging to its
     * current workspace pane. The original constructor remains compatible.
     */
    public void setCanvasResolver(Function<MazeDocument, MazeCanvas> resolver) {
        canvasResolver = Objects.requireNonNull(
                resolver,
                "Canvas resolver cannot be null."
        );
    }

    /**
     * Identifies documents whose tabs are currently selected in either pane.
     * This prevents a hidden tab from drawing into the pane's shared canvas.
     */
    public void setDocumentDisplayedPredicate(Predicate<MazeDocument> predicate) {
        documentDisplayedPredicate = Objects.requireNonNull(
                predicate,
                "Document-displayed predicate cannot be null."
        );
    }

    private boolean isDocumentDisplayed(MazeDocument document) {
        return document != null && documentDisplayedPredicate.test(document);
    }

    private MazeCanvas canvasFor(MazeDocument document) {
        MazeCanvas canvas = canvasResolver.apply(document);
        return canvas != null ? canvas : dependencies.mazeCanvas();
    }

    // ACTIVE DOCUMENT STATE

    public ReadOnlyBooleanProperty generationRunningProperty() {
        return generationRunning.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty generationPausedProperty() {
        return generationPaused.getReadOnlyProperty();
    }

    public boolean isGenerationRunning() {
        return generationRunning.get();
    }

    /**
     * Call whenever the selected tab changes.
     *
     * The generation task itself is not stopped or paused. Only the
     * toolbar and active-document controls are synchronized.
     */
    public void activateDocument(MazeDocument document) {

        displayedDocument = document;

        generationRunning.set(
                document != null && document.isGenerationRunning()
        );

        generationPaused.set(
                document != null && document.isGenerationPaused()
        );

        dependencies.entranceExitModeCombo().setDisable(
                document != null && document.isGenerationRunning()
        );
    }

    private MazeDocument getActiveDocument() {
        return dependencies.documentSupplier().get();
    }

    private boolean isActiveDocument(MazeDocument document) {
        return document != null
                && getActiveDocument() == document;
    }

    // PAUSE / RESUME / STOP

    public void pauseGeneration() {

        MazeDocument document = getActiveDocument();

        if (document == null) {
            return;
        }

        GenerationTask task =
                generationTasks.get(document.getId());

        if (task == null
                || task.timeline == null
                || task.timeline.getStatus() != Timeline.Status.RUNNING) {
            return;
        }

        task.timeline.pause();

        document.setGenerationPaused(true);

        document.setGenerationStatus("Generation paused.");

        updateActiveProperties(document);
    }

    public void resumeGeneration() {

        MazeDocument document = getActiveDocument();

        if (document == null) {
            return;
        }

        GenerationTask task =
                generationTasks.get(document.getId());

        if (task == null
                || task.timeline == null
                || task.timeline.getStatus() != Timeline.Status.PAUSED) {
            return;
        }

        task.timeline.play();

        document.setGenerationPaused(false);

        document.setGenerationStatus("Generating maze...");

        updateActiveProperties(document);
    }

    public void stopGeneration() {

        MazeDocument document = getActiveDocument();

        if (document == null) {
            return;
        }

        stopGeneration(document, "Generation stopped.");
    }

    /**
     * Stops only the supplied document's generation task.
     */
    public void stopGeneration(
            MazeDocument document,
            String status
    ) {

        if (document == null) {
            return;
        }

        GenerationTask task =
                generationTasks.remove(document.getId());

        if (task != null && task.timeline != null) {
            task.timeline.stop();
        }

        document.setGenerationRunning(false);
        document.setGenerationPaused(false);
        document.setGenerationHead(null);
        document.setGenerationStatus(status);

        if (isDocumentDisplayed(document)) {
            canvasFor(document).setCurrentHead(null);
        }

        if (!isActiveDocument(document)) {
            return;
        }

        dependencies.entranceExitModeCombo().setDisable(false);

        dependencies.updateCustomSelection().accept(false);

        dependencies.updateStatistics().accept(-1);

        dependencies.openingStatusLabel().setText(status);

        updateActiveProperties(document);
    }

    /**
     * Releases only the resources owned by the closing document.
     */
    public void closeDocument(MazeDocument document) {

        if (document == null) {
            return;
        }

        GenerationTask task =
                generationTasks.remove(document.getId());

        if (task != null && task.timeline != null) {
            task.timeline.stop();
        }

        document.setGenerationRunning(false);
        document.setGenerationPaused(false);
        document.setGenerationHead(null);
        document.setGenerationStatus("Generation stopped.");

        if (isActiveDocument(document)) {
            canvasFor(document).setCurrentHead(null);
            updateActiveProperties(document);
        }
    }

    private void updateActiveProperties(MazeDocument document) {

        if (!isActiveDocument(document)) {
            return;
        }

        generationRunning.set(
                document.isGenerationRunning()
        );

        generationPaused.set(
                document.isGenerationPaused()
        );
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

            LOGGER.warning(
                    "Cannot generate a maze without an active document."
            );

            dependencies.openingStatusLabel().setText(
                    "Generation failed: no active maze document."
            );

            return;
        }

        MazeCanvas mazeCanvas = canvasFor(document);

        ComboBox<TopologyType> shapeCombo =
                dependencies.shapeCombo();

        ComboBox<EntranceExitMode> entranceExitModeCombo =
                dependencies.entranceExitModeCombo();

        // VALIDATE INPUT

        if (width <= 0 || height <= 0) {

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

        if (!Double.isFinite(complexityFactor)
                || complexityFactor < 0.0
                || complexityFactor > 1.0) {

            dependencies.openingStatusLabel().setText(
                    "Generation failed: complexity must be between 0 and 1."
            );

            return;
        }

        // STOP ONLY THIS DOCUMENT'S PREVIOUS GENERATION

        stopGeneration(
                document,
                "Previous generation replaced."
        );

        // STOP ONLY THIS DOCUMENT'S PLAYER MOVEMENT

        dependencies.stopMovementAnimation().run();

        dependencies.updateCustomSelection().accept(false);

        document.setCustomSelectionPending(false);

        document.setPlayModeEnabled(
                dependencies.playMode().getAsBoolean()
        );

        // PARSE AND STORE SEED

        long seedToUse = parseSeed();

        Random seededRandom = new Random(seedToUse);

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

        document.setSolutionPath(null);

        document.setSolutionVisible(false);

        dependencies.showSolutionToggle().setSelected(false);

        dependencies.showSolutionToggle().setText(
                "Show Solution"
        );

        // CREATE GENERATOR AND GRID

        MazeGenerator generator =
                createGenerator(savedAlgorithm);

        MazeGrid grid = switch (topology) {

            case HEXAGONAL, TRIANGULAR ->
                    new MazeGrid(width, width, topology);

            case RECTANGULAR, CIRCULAR ->
                    new MazeGrid(width, height, topology);
        };

        // INITIALIZE CELL STATE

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
                effectiveHeight
        );

        double renderWidth = workspace[0];

        double renderHeight = workspace[1];

        // INITIALIZE DOCUMENT AND CANVAS

        try {

            generator.initialize(
                    grid,
                    seededRandom
            );

            document.setGrid(grid);

            document.setGenerationHead(
                    generator.getCurrentHead()
            );

            document.setGenerationRunning(true);

            document.setGenerationPaused(false);

            document.setGenerationStatus("Generating maze...");

            mazeCanvas.batchUpdate(() -> {

                setRenderer(mazeCanvas, topology);

                mazeCanvas.resizeCanvas(
                        renderWidth,
                        renderHeight
                );

                layoutGrid(
                        grid,
                        topology,
                        renderWidth,
                        renderHeight,
                        width,
                        effectiveHeight
                );

                mazeCanvas.setGrid(grid);

                mazeCanvas.setSolvedPath(null);

                mazeCanvas.setCurrentHead(
                        generator.getCurrentHead()
                );

                mazeCanvas.setPlayerCell(null);

                mazeCanvas.setFogOfWarActive(
                        fogActive,
                        document.getFogRadius()
                );
            });

            dependencies.updateStatistics().accept(-1);

            dependencies.showSolutionToggle().setSelected(false);

            dependencies.showSolutionToggle().setText(
                    "Show Solution"
            );

        } catch (RuntimeException ex) {

            LOGGER.log(
                    Level.SEVERE,
                    "Failed to initialize maze generation.",
                    ex
            );

            document.setGenerationRunning(false);

            document.setGenerationPaused(false);

            document.setGenerationHead(null);

            document.setGenerationStatus(
                    "Generation initialization failed: "
                            + readableMessage(ex)
            );

            dependencies.entranceExitModeCombo().setDisable(false);

            dependencies.openingStatusLabel().setText(
                    document.getGenerationStatus()
            );

            updateActiveProperties(document);

            return;
        }

        // CREATE A DOCUMENT-SPECIFIC TASK

        GenerationTask task = new GenerationTask(
                document,
                grid,
                generator,
                seededRandom,
                complexityFactor,
                openingMode
        );

        double safeDelay = Double.isFinite(animDelay)
                ? Math.max(MIN_ANIMATION_DELAY_MS, animDelay)
                : DEFAULT_ANIMATION_DELAY_MS;

        Timeline timeline = new Timeline();

        task.timeline = timeline;

        generationTasks.put(
                document.getId(),
                task
        );

        // GENERATION TIMELINE

        KeyFrame keyFrame = new KeyFrame(
                Duration.millis(safeDelay),
                event -> advanceGeneration(task)
        );

        timeline.getKeyFrames().add(keyFrame);

        timeline.setCycleCount(Timeline.INDEFINITE);

        entranceExitModeCombo.setDisable(true);

        dependencies.openingStatusLabel().setText(
                document.getGenerationStatus()
        );

        updateActiveProperties(document);

        timeline.play();
    }

    private void advanceGeneration(GenerationTask task) {

        MazeDocument document = task.document;

        UUID documentId = document.getId();

        // IGNORE OBSOLETE TASKS

        if (generationTasks.get(documentId) != task) {

            task.timeline.stop();

            return;
        }

        try {

            boolean running = task.generator.step();

            Cell head = task.generator.getCurrentHead();

            document.setGenerationHead(head);

            // Each pane shares its canvas across its tabs. Render only when
            // this document is selected in its pane; hidden tabs retain their
            // model state and are redrawn when selected again.
            if (isDocumentDisplayed(document)) {
                canvasFor(document).setCurrentHead(head);
            }

            if (!running) {
                finishGeneration(task);
            }

        } catch (RuntimeException ex) {
            handleGenerationFailure(task, ex);
        }
    }

    // GENERATION COMPLETION

    private void finishGeneration(GenerationTask task) {

        MazeDocument document = task.document;

        MazeGrid grid = task.grid;

        task.timeline.stop();

        generationTasks.remove(
                document.getId(),
                task
        );

        document.setGenerationRunning(false);

        document.setGenerationPaused(false);

        document.setGenerationHead(null);

        try {

            // APPLY COMPLEXITY

            grid.applyComplexityFactor(
                    task.complexityFactor,
                    task.seededRandom
            );

            // CREATE ENTRANCE AND EXIT

            boolean requiresCustomSelection =
                    task.openingMode == EntranceExitMode.CUSTOM;

            if (requiresCustomSelection) {

                grid.createOpenings(
                        EntranceExitMode.CUSTOM,
                        task.seededRandom
                );

                document.setCustomSelectionPending(true);

                document.setGenerationStatus(
                        "Custom selection: click a cell to set START, "
                                + "then another cell to set END."
                );

            } else {

                grid.createOpenings(
                        task.openingMode,
                        task.seededRandom
                );

                document.setCustomSelectionPending(false);

                document.setGenerationStatus(
                        "Generation complete. Entrance and exit configured: "
                                + task.openingMode
                );
            }

            // SOLVE THIS DOCUMENT INDEPENDENTLY

            if (document.isSolutionVisible()
                    && !requiresCustomSelection) {

                document.setSolutionPath(
                        calculateSolution(document)
                );

            } else {

                document.setSolutionPath(null);
            }

            // INITIALIZE THE DOCUMENT'S PLAYER IF PLAY MODE IS ENABLED

            if (document.isPlayModeEnabled()
                    && !requiresCustomSelection
                    && grid.getEntranceCell() != null
                    && grid.getExitCell() != null) {

                document.getPlayer().spawn(grid);

                document.getPlayer().updateDiscovery(
                        grid,
                        document.isFogOfWarEnabled(),
                        document.getFogRadius()
                );
            }

            // A selected document in the other pane is still visible and
            // should keep rendering. A hidden tab must not overwrite the
            // canvas currently displaying another document in the same pane.
            if (isDocumentDisplayed(document)) {
                MazeCanvas documentCanvas = canvasFor(document);
                documentCanvas.batchUpdate(() -> {
                    documentCanvas.setCurrentHead(null);
                    documentCanvas.setGrid(grid);
                    documentCanvas.setSolvedPath(document.getSolutionPath());
                    documentCanvas.setPlayerCell(
                            document.getPlayer().getCurrentCell()
                    );
                    documentCanvas.setFogOfWarActive(
                            document.isFogOfWarEnabled(),
                            document.getFogRadius()
                    );
                });
            }

            if (isActiveDocument(document)) {
                dependencies.entranceExitModeCombo().setDisable(false);
                dependencies.updateCustomSelection().accept(requiresCustomSelection);

                if (document.isPlayModeEnabled() && !requiresCustomSelection) {
                    dependencies.spawnPlayer().run();
                }

                dependencies.openingStatusLabel().setText(
                        document.getGenerationStatus()
                );
                dependencies.updateStatistics().accept(
                        document.getSolutionPath().size()
                );
            }

        } catch (RuntimeException ex) {

            LOGGER.log(
                    Level.SEVERE,
                    "Failed while finalizing maze generation.",
                    ex
            );

            document.setCustomSelectionPending(false);

            document.setGenerationStatus(
                    "Maze generated, but finalization failed: "
                            + readableMessage(ex)
            );

            if (isActiveDocument(document)) {

                dependencies.entranceExitModeCombo().setDisable(false);

                dependencies.updateCustomSelection().accept(false);

                if (isDocumentDisplayed(document)) {
                    canvasFor(document).setCurrentHead(null);
                }

                dependencies.openingStatusLabel().setText(
                        document.getGenerationStatus()
                );

                dependencies.updateStatistics().accept(-1);
            }

        } finally {

            document.setGenerationRunning(false);

            document.setGenerationPaused(false);

            updateActiveProperties(document);
        }
    }

    // GENERATION FAILURE

    private void handleGenerationFailure(
            GenerationTask task,
            RuntimeException exception
    ) {

        MazeDocument document = task.document;

        task.timeline.stop();

        generationTasks.remove(
                document.getId(),
                task
        );

        document.setGenerationRunning(false);

        document.setGenerationPaused(false);

        document.setGenerationHead(null);

        document.setCustomSelectionPending(false);

        document.setGenerationStatus(
                "Maze generation failed: " + readableMessage(exception)
        );

        LOGGER.log(
                Level.SEVERE,
                "Maze generation failed for document " + document.getId(),
                exception
        );

        if (isDocumentDisplayed(document)) {
            canvasFor(document).setCurrentHead(null);
        }

        if (!isActiveDocument(document)) {
            return;
        }

        dependencies.entranceExitModeCombo().setDisable(false);

        dependencies.updateCustomSelection().accept(false);

        dependencies.updateStatistics().accept(-1);

        dependencies.openingStatusLabel().setText(
                document.getGenerationStatus()
        );

        updateActiveProperties(document);
    }

    // SOLVING

    /**
     * Solves the currently active document.
     */
    public void solveAndDisplayPath() {

        MazeDocument document = getActiveDocument();

        if (document == null) {
            return;
        }

        document.setSolutionVisible(true);

        List<Cell> path = calculateSolution(document);

        document.setSolutionPath(path);

        if (isActiveDocument(document)) {

            canvasFor(document).setSolvedPath(path);

            dependencies.updateStatistics().accept(
                    path.size()
            );
        }
    }

    /**
     * Calculates a solution without touching the shared canvas.
     *
     * This is also used when a document finishes generation while
     * another tab is currently selected.
     */
    private List<Cell> calculateSolution(MazeDocument document) {

        MazeGrid grid = document.getGrid();

        if (grid == null
                || grid.getEntranceCell() == null
                || grid.getExitCell() == null) {
            return List.of();
        }

        String solverName = Objects.requireNonNullElse(
                document.getSolverAlgorithm(),
                "Breadth-First Search (BFS)"
        );

        if (solverName.isBlank()) {
            solverName = "Breadth-First Search (BFS)";
        }

        MazeSolver solver = switch (solverName) {

            case "Breadth-First Search (BFS)" ->
                    new BfsMazeSolver();

            case "Depth-First Search (DFS)" ->
                    new DfsMazeSolver();

            case "Dijkstra's Algorithm" ->
                    new DijkstraMazeSolver();

            default -> throw new IllegalArgumentException(
                    "Unsupported solver algorithm: " + solverName
            );
        };

        List<Cell> path = solver.solve(grid);

        return path == null || path.isEmpty()
                ? List.of()
                : List.copyOf(path);
    }

    // SEED PARSING

    private long parseSeed() {

        try {

            String text =
                    dependencies.seedTextField().getText();

            if (text == null || text.isBlank()) {
                return System.currentTimeMillis();
            }

            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException ex) {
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

        String selectedAlgorithm = Objects.requireNonNullElse(
                algorithm,
                MazeGenerationSettings.DEFAULT_ALGORITHM
        );

        if (selectedAlgorithm.isBlank()) {
            selectedAlgorithm = MazeGenerationSettings.DEFAULT_ALGORITHM;
        }

        return switch (selectedAlgorithm) {

            case "Recursive Backtracker (DFS)" ->
                    new DfsMazeGenerator();

            case "Randomized Prim's" ->
                    new PrimsMazeGenerator();

            case "Randomized Kruskal's" ->
                    new KruskalsMazeGenerator();

            case "Aldous-Broder" ->
                    new AldousBroderMazeGenerator();

            case "Wilson's" ->
                    new WilsonsMazeGenerator();

            default -> throw new IllegalArgumentException(
                    "Unsupported generation algorithm: " + selectedAlgorithm
            );
        };
    }

    // RENDERER AND GRID LAYOUT

    private void setRenderer(MazeCanvas canvas, TopologyType topology) {

        switch (topology) {

            case RECTANGULAR ->
                    canvas.setRenderer(new RectangularRenderer());

            case CIRCULAR ->
                    canvas.setRenderer(new CircularRenderer());

            case HEXAGONAL ->
                    canvas.setRenderer(new HexagonalRenderer());

            case TRIANGULAR ->
                    canvas.setRenderer(new TriangularRenderer());
        }
    }

    private static void layoutGrid(
            MazeGrid grid,
            TopologyType topology,
            double renderWidth,
            double renderHeight,
            int width,
            int height
    ) {

        switch (topology) {

            case RECTANGULAR -> {

                double cellWidth = renderWidth / width;

                double cellHeight = renderHeight / height;

                for (Cell cell : grid.getAllCells()) {

                    cell.screenX =
                            (cell.x + 0.5) * cellWidth;

                    cell.screenY =
                            (cell.y + 0.5) * cellHeight;
                }
            }

            case CIRCULAR ->
                    grid.layoutCircularGrid(
                            renderWidth,
                            renderHeight,
                            GEOMETRY_PADDING
                    );

            case HEXAGONAL ->
                    grid.layoutHexagonalGrid(
                            renderWidth,
                            renderHeight,
                            GEOMETRY_PADDING
                    );

            case TRIANGULAR ->
                    grid.layoutTriangularGrid(
                            renderWidth,
                            renderHeight,
                            GEOMETRY_PADDING
                    );
        }
    }

    private static double[] calculateWorkspace(
            MazeCanvas mazeCanvas,
            TopologyType topology,
            int width,
            int height
    ) {

        Scene currentScene = mazeCanvas.getScene();

        // The canvas may occupy only half of the central workspace when
        // split. Use its actual pane viewport instead of the full scene.
        double viewportWidth = mazeCanvas.getParent() != null
                ? mazeCanvas.getParent().getLayoutBounds().getWidth()
                : currentScene != null ? currentScene.getWidth() - 340.0 : CANVAS_SIZE;

        double viewportHeight = mazeCanvas.getParent() != null
                ? mazeCanvas.getParent().getLayoutBounds().getHeight()
                : currentScene != null ? currentScene.getHeight() - 100.0 : CANVAS_SIZE;

        double availableWidth = Math.max(100.0, viewportWidth - 30.0);
        double availableHeight = Math.max(100.0, viewportHeight - 60.0);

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

    // HELPERS

    private static String readableMessage(Throwable throwable) {

        String message = throwable.getMessage();

        if (message == null || message.isBlank()) {
            return throwable.getClass().getSimpleName();
        }

        return message;
    }
}