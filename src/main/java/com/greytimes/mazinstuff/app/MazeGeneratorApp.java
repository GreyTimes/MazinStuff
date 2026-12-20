package com.greytimes.mazinstuff.app;

import com.greytimes.mazinstuff.controller.MazeFileManager;
import com.greytimes.mazinstuff.controller.MazeGameplayController;
import com.greytimes.mazinstuff.controller.MazeGenerationController;

import com.greytimes.mazinstuff.document.MazeDocument;
import com.greytimes.mazinstuff.view.dialogs.AboutDialog;
import com.greytimes.mazinstuff.view.dialogs.BenchmarkModal;
import com.greytimes.mazinstuff.view.dialogs.ThemeCustomizerModal;
import com.greytimes.mazinstuff.view.rendering.MazeCanvas;
import com.greytimes.mazinstuff.view.shell.MazeToolbarBuilder;
import com.greytimes.mazinstuff.view.shell.MazeUIBuilder;
import com.greytimes.mazinstuff.workspace.WorkspaceManager;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Stage;

import com.greytimes.mazinstuff.model.configuration.EntranceExitMode;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.configuration.MazeThemeConfig;
import com.greytimes.mazinstuff.model.topology.TopologyType;

import java.io.IOException;

/**
 * JavaFX application for rectangular, circular, hexagonal,
 * and triangular maze generation and solving.
 *
 * The application manages maze state through WorkspaceManager
 * and MazeDocument instead of maintaining a shared global maze.
 *
 * Supports configurable entrance and exit positions.
 */
public class MazeGeneratorApp extends javafx.application.Application {

    // CONSTANTS

    private static final double CANVAS_SIZE = 600.0;

    // WORKSPACE

    private final WorkspaceManager workspaceManager =
            new WorkspaceManager();

    // APPLICATION STATE

    private MazeFileManager fileManager;
    private MazeCanvas mazeCanvas;

    private Label statsLabel;

    private ComboBox<String> algorithmCombo;
    private ComboBox<String> solverCombo;

    private ComboBox<TopologyType> shapeCombo;
    private ComboBox<EntranceExitMode> entranceExitModeCombo;

    private ToggleButton playModeToggle;
    private ToggleButton fogOfWarToggle;
    private ToggleButton showSolutionToggle;
    private ToggleButton themeToggle;

    private Label openingStatusLabel;
    private TextField seedTextField;

    // APPLICATION-WIDE PREFERENCES

    private MazeThemeConfig themeConfig;

    // CONTROLLERS

    private MazeGenerationController generationController;
    private MazeGameplayController gameplayController;

    // APPLICATION START

    @Override
    public void start(Stage primaryStage) {

        primaryStage.setTitle(
                "Customizable JavaFX Maze Generator & Solver"
        );

        primaryStage.setMinWidth(900);
        primaryStage.setMinHeight(600);

        // INITIALIZE WORKSPACE

        MazeDocument initialDocument =
                workspaceManager.createDocument();

        // INITIALIZE APPLICATION COMPONENTS

        mazeCanvas = new MazeCanvas(
                CANVAS_SIZE,
                CANVAS_SIZE
        );

        themeConfig = MazeThemeConfig.load();

        mazeCanvas.setThemeConfig(themeConfig);

        // BUILD USER INTERFACE

        MazeUIBuilder uiBuilder = new MazeUIBuilder(
                mazeCanvas,
                initialDocument.getSeed(),
                themeConfig.isDarkMode(),
                primaryStage
        );

        MazeUIBuilder.Controls controls =
                uiBuilder.getControls();

        Scene scene = uiBuilder.getScene();

        javafx.scene.layout.StackPane workspaceContainer =
                uiBuilder.getWorkspaceContainer();

        // CONNECT UI CONTROLS TO APPLICATION

        // MAZE EDITOR

        shapeCombo = controls.shapeCombo();

        entranceExitModeCombo =
                controls.entranceExitModeCombo();

        openingStatusLabel =
                controls.openingStatusLabel();

        algorithmCombo = controls.algorithmCombo();

        solverCombo = controls.solverCombo();

        showSolutionToggle =
                controls.showSolutionToggle();

        seedTextField = controls.seedTextField();

        // GAMEPLAY

        playModeToggle = controls.playModeToggle();

        fogOfWarToggle = controls.fogOfWarToggle();

        // FILE / APPEARANCE

        themeToggle = controls.themeToggle();

        statsLabel = controls.statsLabel();

        // SLIDERS

        Slider widthSlider = controls.widthSlider();

        Slider heightSlider = controls.heightSlider();

        Slider speedSlider = controls.speedSlider();

        Slider complexitySlider = controls.complexitySlider();

        Slider fogRadiusSlider = controls.fogRadiusSlider();

        // GENERATION BUTTON

        Button generateBtn = controls.generateButton();

        // FILE BUTTONS

        Button exportBtn = controls.exportButton();

        Button saveMazeBtn = controls.saveMazeButton();

        Button loadMazeBtn = controls.loadMazeButton();

        Button benchmarkBtn = controls.benchmarkButton();

        Button themeCustomizerBtn =
                controls.themeCustomizerButton();

        Button aboutBtn = controls.aboutButton();

        // SEED BUTTONS

        Button randomizeSeedBtn =
                controls.randomizeSeedButton();

        Button dailyChallengeBtn =
                controls.dailyChallengeButton();

        Button copyShareCodeBtn =
                controls.copyShareCodeButton();

        // INITIALIZE GAMEPLAY CONTROLLER

        gameplayController = new MazeGameplayController(
                new MazeGameplayController.Dependencies(
                        scene,
                        mazeCanvas,

                        // Always retrieve the active document.
                        this::getActiveDocument,

                        playModeToggle,
                        fogOfWarToggle,
                        fogRadiusSlider,
                        showSolutionToggle,
                        openingStatusLabel,

                        // Solver delegation.
                        this::solveAndDisplayPath,

                        // Statistics delegation.
                        this::updateStatistics
                )
        );

        // INITIALIZE GENERATION CONTROLLER

        generationController = new MazeGenerationController(
                new MazeGenerationController.Dependencies(
                        mazeCanvas,

                        // Active document.
                        this::getActiveDocument,

                        // Configuration controls.
                        shapeCombo,
                        entranceExitModeCombo,
                        solverCombo,
                        showSolutionToggle,
                        seedTextField,
                        openingStatusLabel,

                        // Gameplay state.
                        gameplayController::isPlayModeActive,

                        // Gameplay actions.
                        this::stopMovementAnimation,
                        this::spawnPlayerForCurrentMaze,
                        gameplayController::setCustomSelectionActive,

                        // Statistics.
                        this::updateStatistics
                )
        );

        // INITIALIZE FILE MANAGER

        fileManager = new MazeFileManager(
                new MazeFileManager.Dependencies(
                        primaryStage,
                        mazeCanvas,

                        // Active document.
                        this::getActiveDocument,

                        // Generation controls.
                        shapeCombo,
                        entranceExitModeCombo,
                        algorithmCombo,

                        // Seed.
                        seedTextField,

                        // Generation sliders.
                        widthSlider,
                        heightSlider,
                        complexitySlider,

                        // Gameplay settings.
                        fogRadiusSlider,

                        // Application and gameplay toggles.
                        themeToggle,
                        fogOfWarToggle,

                        // Statistics.
                        this::updateStatistics,

                        // File buttons.
                        exportBtn,
                        saveMazeBtn,
                        loadMazeBtn,

                        // Reset gameplay before replacing document state.
                        gameplayController::resetForDocumentChange,

                        // Fallback generation.
                        () -> startGenerationAnimation(
                                20,
                                20,
                                12,
                                0.5,
                                "Recursive Backtracker (DFS)"
                        )
                )
        );

        // TOOLBAR COMMANDS
        MazeToolbarBuilder.Commands commands = controls.commands();

        commands.newMaze().setOnAction(e ->
                createNewMaze(widthSlider, heightSlider, complexitySlider, fogRadiusSlider)
        );

        commands.save().setOnAction(e -> fileManager.saveCurrent());

        commands.pause().setOnAction(e -> generationController.pauseGeneration());
        commands.resume().setOnAction(e -> generationController.resumeGeneration());
        commands.stop().setOnAction(e -> generationController.stopGeneration());

        commands.zoomIn().setOnAction(e -> mazeCanvas.zoomIn());
        commands.zoomOut().setOnAction(e -> mazeCanvas.zoomOut());
        commands.fit().setOnAction(e -> mazeCanvas.fitToView());

        // ENABLE COMMANDS ACCORDING TO APPLICATION STATE
        var running = generationController.generationRunningProperty();
        var paused = generationController.generationPausedProperty();
        var hasMaze = mazeCanvas.gridProperty().isNotNull();

        commands.pause().disableProperty().bind(running.not().or(paused));
        commands.resume().disableProperty().bind(running.not().or(paused.not()));
        commands.stop().disableProperty().bind(running.not());

        commands.save().disableProperty().bind(hasMaze.not());
        commands.saveAs().disableProperty().bind(hasMaze.not());

        commands.zoomIn().disableProperty().bind(hasMaze.not());
        commands.zoomOut().disableProperty().bind(hasMaze.not());
        commands.fit().disableProperty().bind(hasMaze.not());

        commands.generate().disableProperty().bind(running);
        commands.solve().disableProperty().bind(hasMaze.not().or(running));
        commands.playMode().disableProperty().bind(hasMaze.not().or(running));

        // SOLVER SELECTION

        solverCombo.valueProperty().addListener(
                (obs, oldValue, newValue) -> {

                    MazeGrid grid = getActiveGrid();

                    if (showSolutionToggle != null
                            && showSolutionToggle.isSelected()
                            && grid != null) {

                        solveAndDisplayPath();
                    }
                }
        );

        // SHOW SOLUTION

        showSolutionToggle.setOnAction(event -> {

            MazeGrid grid = getActiveGrid();

            if (grid == null) {

                showSolutionToggle.setSelected(false);

                return;
            }

            if (showSolutionToggle.isSelected()) {

                showSolutionToggle.setText("Hide Solution");

                if (gameplayController.isCustomSelectionActive()
                        || grid.getEntranceCell() == null
                        || grid.getExitCell() == null) {

                    clearSolution();

                    updateStatistics(-1);

                } else {

                    solveAndDisplayPath();
                }

            } else {

                showSolutionToggle.setText("Show Solution");

                clearSolution();

                updateStatistics(-1);
            }
        });

        // BENCHMARKING

        benchmarkBtn.setOnAction(
                event -> BenchmarkModal.display(primaryStage)
        );

        // THEME CUSTOMIZER

        themeCustomizerBtn.setOnAction(event ->
                ThemeCustomizerModal.display(
                        primaryStage,
                        themeConfig,
                        () -> applyThemeAppearance(
                                primaryStage,
                                themeConfig
                        )
                )
        );

        // ABOUT APPLICATION

        aboutBtn.setOnAction(event ->
                AboutDialog.display(
                        primaryStage,
                        themeConfig.isDarkMode()
                )
        );

        // RANDOMIZE SEED

        randomizeSeedBtn.setOnAction(event -> {

            long newSeed = new java.util.Random().nextLong();

            MazeDocument document = getActiveDocument();

            if (document != null) {
                document.setSeed(newSeed);
            }

            seedTextField.setText(
                    String.valueOf(newSeed)
            );
        });

        // DAILY CHALLENGE

        dailyChallengeBtn.setOnAction(event -> {

            String todayStr = java.time.LocalDate
                    .now()
                    .format(java.time.format.DateTimeFormatter.ISO_DATE);

            long dailySeed = todayStr.hashCode();

            MazeDocument document = getActiveDocument();

            if (document != null) {
                document.setSeed(dailySeed);
            }

            seedTextField.setText(todayStr);

            openingStatusLabel.setText(
                    "Loaded Daily Challenge for: " + todayStr
            );
        });

        // COPY SHARE CODE

        copyShareCodeBtn.setOnAction(event -> {

            try {

                String shareCode =
                        shapeCombo.getValue()
                                + "|"
                                + seedTextField.getText()
                                + "|"
                                + algorithmCombo.getValue();

                javafx.scene.input.ClipboardContent content =
                        new javafx.scene.input.ClipboardContent();

                content.putString(shareCode);

                javafx.scene.input.Clipboard
                        .getSystemClipboard()
                        .setContent(content);

                new Alert(
                        Alert.AlertType.INFORMATION,
                        "Share code copied to clipboard!",
                        ButtonType.OK
                ).show();

            } catch (Exception ex) {

                new Alert(
                        Alert.AlertType.ERROR,
                        "Failed to copy to clipboard: " + ex.getMessage(),
                        ButtonType.OK
                ).show();
            }
        });

        // --------------------------------------------------
        // RESPONSIVE CANVAS AUTO-SCALING
        // --------------------------------------------------

        javafx.animation.PauseTransition resizeDebouncer =
                new javafx.animation.PauseTransition(
                        javafx.util.Duration.millis(100)
                );

        resizeDebouncer.setOnFinished(event -> {

            // Measure the actual center workspace instead of relying
            // on fixed offsets for the old right-side controls panel.

            double availableWidth = Math.max(
                    100,
                    workspaceContainer.getWidth() - 30
            );

            double availableHeight = Math.max(
                    100,
                    workspaceContainer.getHeight() - 30
            );

            if (mazeCanvas == null) {
                return;
            }

            double renderWidth = availableWidth;
            double renderHeight = availableHeight;

            MazeGrid grid = getActiveGrid();

            // RECTANGULAR MAZE: Preserve its aspect ratio.

            if (grid != null
                    && grid.getTopology() == TopologyType.RECTANGULAR
                    && widthSlider != null
                    && heightSlider != null) {

                double cols = widthSlider.getValue();
                double rows = heightSlider.getValue();
                double gridAspect = cols / Math.max(1.0, rows);

                if (availableWidth / availableHeight > gridAspect) {

                    renderWidth = availableHeight * gridAspect;

                } else {

                    renderHeight = availableWidth / gridAspect;
                }

            } else {

                // GEOMETRIC MAZES: Keep a square workspace.

                double size = Math.min(
                        availableWidth,
                        availableHeight
                );

                renderWidth = size;
                renderHeight = size;
            }

            // RESIZE CANVAS

            mazeCanvas.resizeCanvas(
                    renderWidth,
                    renderHeight
            );

            // UPDATE GRID GEOMETRY

            if (grid != null) {

                if (grid.isCircular()) {

                    grid.layoutCircularGrid(
                            renderWidth,
                            renderHeight,
                            0.0
                    );

                } else if (grid.isPolygonal()) {

                    grid.layoutPolygonGrid(
                            renderWidth,
                            renderHeight,
                            0.0
                    );
                }

                mazeCanvas.draw();
            }
        });

        // Listen to the actual workspace, not the entire scene.

        workspaceContainer.widthProperty().addListener(
                (obs, oldValue, newValue) ->
                        resizeDebouncer.playFromStart()
        );

        workspaceContainer.heightProperty().addListener(
                (obs, oldValue, newValue) ->
                        resizeDebouncer.playFromStart()
        );

        // Perform the initial sizing after the window is displayed.

        primaryStage.setOnShown(
                event -> resizeDebouncer.playFromStart()
        );

        // THEME ACTION

        themeToggle.setOnAction(event -> {

            themeConfig.setDarkMode(
                    themeToggle.isSelected()
            );

            applyThemeAppearance(
                    primaryStage,
                    themeConfig
            );
        });

        // GENERATE ACTION

        generateBtn.setOnAction(event ->
                startGenerationAnimation(
                        (int) widthSlider.getValue(),
                        (int) heightSlider.getValue(),
                        speedSlider.getValue(),
                        complexitySlider.getValue() / 100.0,
                        algorithmCombo.getValue()
                )
        );

        // SHOW WINDOW

        primaryStage.setScene(scene);

        primaryStage.show();
    }

    // WORKSPACE ACCESS

    /**
     * Returns the currently active document.
     */
    private MazeDocument getActiveDocument() {
        return workspaceManager.getActiveDocument();
    }

    /**
     * Returns the grid belonging to the active document.
     */
    private MazeGrid getActiveGrid() {

        MazeDocument document = getActiveDocument();

        return document == null
                ? null
                : document.getGrid();
    }

    // THEME MANAGEMENT

    private void applyThemeAppearance(
            Stage owner,
            MazeThemeConfig themeConfig
    ) {

        boolean dark = themeConfig.isDarkMode();

        // UPDATE TOGGLE

        themeToggle.setSelected(dark);

        themeToggle.setText(
                dark ? "Theme: Dark" : "Theme: Light"
        );

        // UPDATE JAVAFX STYLESHEET

        Scene scene = owner.getScene();

        if (scene != null) {

            String stylesheet = getClass()
                    .getResource("/style.css")
                    .toExternalForm();

            if (dark) {

                if (!scene.getStylesheets().contains(stylesheet)) {
                    scene.getStylesheets().add(stylesheet);
                }

            } else {

                scene.getStylesheets().remove(stylesheet);
            }
        }

        // UPDATE CANVAS

        mazeCanvas.setThemeConfig(themeConfig);

        mazeCanvas.setDarkMode(dark);

        mazeCanvas.draw();

        // SAVE APPLICATION-WIDE PREFERENCES

        themeConfig.save();
    }

    private void createNewMaze(
            Slider widthSlider,
            Slider heightSlider,
            Slider complexitySlider,
            Slider fogRadiusSlider
    ) {
        // Stop operations belonging to the previous document.
        generationController.stopGeneration();

        // Create and activate the new document.
        MazeDocument document = workspaceManager.createDocument();

        // Reset temporary state against the newly active document.
        gameplayController.resetForDocumentChange();

        var settings = document.getGenerationSettings();

        // Restore the new document's default generation settings.
        shapeCombo.setValue(settings.topology());
        entranceExitModeCombo.setDisable(false);
        entranceExitModeCombo.setValue(settings.entranceExitMode());
        algorithmCombo.setValue(settings.algorithm());

        widthSlider.setValue(settings.width());
        heightSlider.setValue(settings.height());
        complexitySlider.setValue(settings.complexityFactor() * 100.0);

        seedTextField.setText(String.valueOf(document.getSeed()));
        fogRadiusSlider.setValue(document.getFogRadius());

        fogOfWarToggle.setSelected(document.isFogOfWarEnabled());
        fogOfWarToggle.setText(
                document.isFogOfWarEnabled() ? "Fog of War: ON" : "Fog of War: OFF"
        );

        playModeToggle.setSelected(false);
        playModeToggle.setText("Playable Mode: OFF");

        showSolutionToggle.setSelected(false);
        showSolutionToggle.setText("Show Solution");

        // Clear the previous document's visible maze.
        mazeCanvas.batchUpdate(() -> {
            mazeCanvas.setGrid(document.getGrid());
            mazeCanvas.setSolvedPath(null);
            mazeCanvas.setCurrentHead(null);
            mazeCanvas.setPlayerCell(null);
            mazeCanvas.setFogOfWarActive(
                    document.isFogOfWarEnabled(),
                    document.getFogRadius()
            );
            mazeCanvas.setHighlightedCells(java.util.List.of());
            mazeCanvas.setHoveredCell(null);
            mazeCanvas.clearPlayerScreenPosition();
            mazeCanvas.fitToView();
        });

        openingStatusLabel.setText(
                "New maze ready. Configure your settings and generate a maze."
        );

        statsLabel.setText(
                "Statistics:\nTotal Cells: -\nDead Ends: -\nPath Length: -"
        );
    }

    // GENERATION DELEGATION

    private void startGenerationAnimation(
            int width,
            int height,
            double animDelay,
            double complexityFactor,
            String algorithm
    ) {

        generationController.startGenerationAnimation(
                width,
                height,
                animDelay,
                complexityFactor,
                algorithm
        );
    }

    // GAMEPLAY DELEGATION

    private void stopMovementAnimation() {

        if (gameplayController != null) {
            gameplayController.stopMovementAnimation();
        }
    }

    private void spawnPlayerForCurrentMaze() {

        if (gameplayController != null) {
            gameplayController.spawnPlayerForCurrentMaze();
        }
    }

    // SOLUTION MANAGEMENT

    private void solveAndDisplayPath() {

        if (generationController == null) {
            return;
        }

        generationController.solveAndDisplayPath();

        MazeDocument document = getActiveDocument();

        if (document != null) {

            document.setSolutionPath(
                    mazeCanvas.getSolvedPath()
            );
        }
    }

    /**
     * Clears the solution both from the document and its canvas view.
     */
    private void clearSolution() {

        MazeDocument document = getActiveDocument();

        if (document != null) {
            document.setSolutionPath(null);
        }

        mazeCanvas.setSolvedPath(null);
    }

    // STATISTICS

    private void updateStatistics(int pathLength) {

        MazeGrid grid = getActiveGrid();

        if (grid == null) {
            return;
        }

        // Keep document solution state synchronized with the canvas.

        MazeDocument document = getActiveDocument();

        if (document != null) {

            document.setSolutionPath(
                    mazeCanvas.getSolvedPath()
            );
        }

        int totalCells = grid.getCellCount();

        int deadEnds = grid.countDeadEnds();

        String pathString = pathLength > 0
                ? pathLength + " steps"
                : "Hidden / Not solved";

        statsLabel.setText(
                String.format(
                        "Statistics:\n"
                                + "Total Cells: %d\n"
                                + "Dead Ends: %d\n"
                                + "Path Length: %s",
                        totalCells,
                        deadEnds,
                        pathString
                )
        );
    }

    // APPLICATION ENTRY POINT

    public static void main(String[] args) {

        Thread.setDefaultUncaughtExceptionHandler(
                (thread, throwable) -> {

                    System.err.println(
                            "Uncaught exception on thread "
                                    + thread.getName()
                                    + ": "
                                    + throwable
                    );

                    try {

                        java.nio.file.Files.writeString(
                                java.nio.file.Path.of("error.log"),
                                java.time.LocalDateTime.now()
                                        + " ["
                                        + thread.getName()
                                        + "] "
                                        + throwable
                                        + "\n",
                                java.nio.file.StandardOpenOption.CREATE,
                                java.nio.file.StandardOpenOption.APPEND
                        );

                    } catch (IOException ignored) {
                    }

                    // RECOVERY DIALOG

                    javafx.application.Platform.runLater(() -> {

                        Alert alert = new Alert(
                                Alert.AlertType.ERROR
                        );

                        alert.setTitle(
                                "Unexpected Application Error"
                        );

                        alert.setHeaderText(
                                "An unexpected error occurred."
                        );

                        alert.setContentText(
                                "Details have been logged to error.log.\n"
                                        + "Error: "
                                        + throwable.getMessage()
                        );

                        alert.showAndWait();
                    });
                }
        );

        launch(args);
    }
}