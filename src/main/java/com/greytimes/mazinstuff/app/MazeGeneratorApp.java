package com.greytimes.mazinstuff.app;

import com.greytimes.mazinstuff.controller.MazeFileManager;
import com.greytimes.mazinstuff.controller.MazeGameplayController;
import com.greytimes.mazinstuff.controller.MazeGenerationController;

import com.greytimes.mazinstuff.document.MazeDocument;
import com.greytimes.mazinstuff.document.MazeGenerationSettings;

import com.greytimes.mazinstuff.model.configuration.EntranceExitMode;
import com.greytimes.mazinstuff.model.configuration.MazeThemeConfig;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.topology.TopologyType;

import com.greytimes.mazinstuff.view.dialogs.AboutDialog;
import com.greytimes.mazinstuff.view.dialogs.BenchmarkModal;
import com.greytimes.mazinstuff.view.dialogs.ThemeCustomizerModal;

import com.greytimes.mazinstuff.view.rendering.CircularRenderer;
import com.greytimes.mazinstuff.view.rendering.HexagonalRenderer;
import com.greytimes.mazinstuff.view.rendering.MazeCanvas;
import com.greytimes.mazinstuff.view.rendering.RectangularRenderer;
import com.greytimes.mazinstuff.view.rendering.TriangularRenderer;

import com.greytimes.mazinstuff.view.shell.MazeDocumentTabManager;
import com.greytimes.mazinstuff.view.shell.MazeToolbarBuilder;
import com.greytimes.mazinstuff.view.shell.MazeUIBuilder;

import com.greytimes.mazinstuff.workspace.WorkspaceManager;

import javafx.animation.PauseTransition;

import javafx.beans.property.SimpleBooleanProperty;

import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;

import javafx.scene.layout.StackPane;

import javafx.stage.Stage;

import javafx.util.Duration;

import java.io.IOException;

import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * JavaFX application for rectangular, circular, hexagonal,
 * and triangular maze generation and solving.
 *
 * The application manages maze state through WorkspaceManager
 * and MazeDocument instead of maintaining a shared global maze.
 *
 * The application uses one MazeCanvas, which is moved between
 * the content hosts of the selected document tabs.
 */
public class MazeGeneratorApp extends javafx.application.Application {

    // CONSTANTS

    private static final double CANVAS_SIZE = 600.0;

    // WORKSPACE

    private final WorkspaceManager workspaceManager =
            new WorkspaceManager();

    private MazeDocumentTabManager documentTabManager;

    // APPLICATION STATE

    private MazeFileManager fileManager;
    private MazeCanvas mazeCanvas;

    private final SimpleBooleanProperty activeDocumentAvailable =
            new SimpleBooleanProperty(false);

    private boolean synchronizingDocumentControls;

    private javafx.scene.control.Label statsLabel;

    private ComboBox<String> algorithmCombo;
    private ComboBox<String> solverCombo;

    private ComboBox<TopologyType> shapeCombo;
    private ComboBox<EntranceExitMode> entranceExitModeCombo;

    private ToggleButton playModeToggle;
    private ToggleButton fogOfWarToggle;
    private ToggleButton showSolutionToggle;
    private ToggleButton themeToggle;

    private javafx.scene.control.Label openingStatusLabel;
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

        StackPane workspaceContainer =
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

                        /*
                         * Opening a file now creates a new document.
                         * The tab manager performs the switch cleanup.
                         */
                        () -> { },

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

        fileManager.setDocumentTabCallbacks(
                this::createNewDocument,
                this::refreshDocumentTabTitles
        );

        // GENERATION SETTINGS: KEEP THE ACTIVE DOCUMENT SYNCHRONIZED

        shapeCombo.valueProperty().addListener(
                (obs, oldValue, newValue) ->
                        saveCurrentGenerationSettings(
                                widthSlider,
                                heightSlider,
                                complexitySlider
                        )
        );

        entranceExitModeCombo.valueProperty().addListener(
                (obs, oldValue, newValue) ->
                        saveCurrentGenerationSettings(
                                widthSlider,
                                heightSlider,
                                complexitySlider
                        )
        );

        algorithmCombo.valueProperty().addListener(
                (obs, oldValue, newValue) ->
                        saveCurrentGenerationSettings(
                                widthSlider,
                                heightSlider,
                                complexitySlider
                        )
        );

        widthSlider.valueProperty().addListener(
                (obs, oldValue, newValue) ->
                        saveCurrentGenerationSettings(
                                widthSlider,
                                heightSlider,
                                complexitySlider
                        )
        );

        heightSlider.valueProperty().addListener(
                (obs, oldValue, newValue) ->
                        saveCurrentGenerationSettings(
                                widthSlider,
                                heightSlider,
                                complexitySlider
                        )
        );

        complexitySlider.valueProperty().addListener(
                (obs, oldValue, newValue) ->
                        saveCurrentGenerationSettings(
                                widthSlider,
                                heightSlider,
                                complexitySlider
                        )
        );

        seedTextField.textProperty().addListener(
                (obs, oldValue, newValue) -> {

                    if (synchronizingDocumentControls) {
                        return;
                    }

                    MazeDocument document = getActiveDocument();

                    if (document == null || newValue == null) {
                        return;
                    }

                    try {

                        long seed = Long.parseLong(newValue.trim());

                        if (document.getSeed() != seed) {
                            document.setSeed(seed);
                            document.markModified();
                            refreshDocumentTabTitles();
                        }

                    } catch (NumberFormatException ignored) {
                        /*
                         * The daily challenge button also displays
                         * a date in this field. Its corresponding
                         * numeric seed is set directly by the button.
                         */
                    }
                }
        );

        fogOfWarToggle.selectedProperty().addListener(
                (obs, oldValue, newValue) -> {
                    if (!synchronizingDocumentControls) {
                        refreshDocumentTabTitles();
                    }
                }
        );

        fogRadiusSlider.valueProperty().addListener(
                (obs, oldValue, newValue) -> {
                    if (!synchronizingDocumentControls) {
                        refreshDocumentTabTitles();
                    }
                }
        );

        // TOOLBAR COMMANDS

        MazeToolbarBuilder.Commands commands = controls.commands();

        commands.newMaze().setOnAction(
                event -> createNewDocument()
        );

        commands.open().setOnAction(
                event -> fileManager.openCurrent()
        );

        commands.save().setOnAction(
                event -> fileManager.saveCurrent()
        );

        commands.saveAs().setOnAction(
                event -> fileManager.saveAsCurrent()
        );

        commands.pause().setOnAction(
                event -> generationController.pauseGeneration()
        );

        commands.resume().setOnAction(
                event -> generationController.resumeGeneration()
        );

        commands.stop().setOnAction(
                event -> generationController.stopGeneration()
        );

        commands.zoomIn().setOnAction(
                event -> mazeCanvas.zoomIn()
        );

        commands.zoomOut().setOnAction(
                event -> mazeCanvas.zoomOut()
        );

        commands.fit().setOnAction(
                event -> mazeCanvas.fitToView()
        );

        // ENABLE COMMANDS ACCORDING TO APPLICATION STATE

        var running =
                generationController.generationRunningProperty();

        var paused =
                generationController.generationPausedProperty();

        var hasMaze =
                mazeCanvas.gridProperty().isNotNull();

        commands.pause().disableProperty().bind(
                running.not().or(paused)
        );

        commands.resume().disableProperty().bind(
                running.not().or(paused.not())
        );

        commands.stop().disableProperty().bind(
                running.not()
        );

        commands.save().disableProperty().bind(
                hasMaze.not()
        );

        commands.saveAs().disableProperty().bind(
                hasMaze.not()
        );

        commands.zoomIn().disableProperty().bind(
                hasMaze.not()
        );

        commands.zoomOut().disableProperty().bind(
                hasMaze.not()
        );

        commands.fit().disableProperty().bind(
                hasMaze.not()
        );

        commands.generate().disableProperty().bind(
                running.or(activeDocumentAvailable.not())
        );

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

            long newSeed = new Random().nextLong();

            MazeDocument document = getActiveDocument();

            if (document != null) {
                document.setSeed(newSeed);
                document.markModified();
            }

            seedTextField.setText(
                    String.valueOf(newSeed)
            );

            refreshDocumentTabTitles();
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
                document.markModified();
            }

            seedTextField.setText(todayStr);

            openingStatusLabel.setText(
                    "Loaded Daily Challenge for: " + todayStr
            );

            refreshDocumentTabTitles();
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

        // RESPONSIVE CANVAS AUTO-SCALING

        PauseTransition resizeDebouncer =
                new PauseTransition(
                        Duration.millis(100)
                );

        resizeDebouncer.setOnFinished(event -> {

            double availableWidth = Math.max(
                    100,
                    workspaceContainer.getWidth() - 30
            );

            /*
             * The TabPane header consumes part of the central
             * workspace height.
             */
            double availableHeight = Math.max(
                    100,
                    workspaceContainer.getHeight() - 60
            );

            if (mazeCanvas == null) {
                return;
            }

            double renderWidth = availableWidth;
            double renderHeight = availableHeight;

            MazeGrid grid = getActiveGrid();

            // RECTANGULAR MAZE: PRESERVE ITS ASPECT RATIO

            if (grid != null
                    && grid.getTopology() == TopologyType.RECTANGULAR) {

                double gridAspect =
                        grid.cols / (double) Math.max(1, grid.rows);

                if (availableWidth / availableHeight > gridAspect) {

                    renderWidth = availableHeight * gridAspect;

                } else {

                    renderHeight = availableWidth / gridAspect;
                }

            } else {

                // GEOMETRIC MAZES: KEEP A SQUARE WORKSPACE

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

                if (grid.getTopology() == TopologyType.RECTANGULAR) {

                    double cellWidth =
                            renderWidth / Math.max(1, grid.cols);

                    double cellHeight =
                            renderHeight / Math.max(1, grid.rows);

                    for (com.greytimes.mazinstuff.model.grid.Cell cell :
                            grid.getAllCells()) {

                        cell.screenX =
                                (cell.x + 0.5) * cellWidth;

                        cell.screenY =
                                (cell.y + 0.5) * cellHeight;
                    }

                } else if (grid.isCircular()) {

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

        workspaceContainer.widthProperty().addListener(
                (obs, oldValue, newValue) ->
                        resizeDebouncer.playFromStart()
        );

        workspaceContainer.heightProperty().addListener(
                (obs, oldValue, newValue) ->
                        resizeDebouncer.playFromStart()
        );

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

        generateBtn.setOnAction(event -> {

            saveCurrentGenerationSettings(
                    widthSlider,
                    heightSlider,
                    complexitySlider
            );

            startGenerationAnimation(
                    (int) widthSlider.getValue(),
                    (int) heightSlider.getValue(),
                    speedSlider.getValue(),
                    complexitySlider.getValue() / 100.0,
                    algorithmCombo.getValue()
            );
        });

        // INITIALIZE DOCUMENT TABS

        documentTabManager = new MazeDocumentTabManager(
                workspaceManager,
                mazeCanvas,
                workspaceContainer,
                this::beforeDocumentSwitch,
                document -> displayDocument(
                        document,
                        widthSlider,
                        heightSlider,
                        complexitySlider,
                        fogRadiusSlider,
                        resizeDebouncer::playFromStart
                ),
                this::confirmDocumentClose
        );

        documentTabManager.addInitialDocument(initialDocument);

        // TAB KEYBOARD SHORTCUTS

        scene.addEventFilter(
                javafx.scene.input.KeyEvent.KEY_PRESSED,
                event -> {
                    if (documentTabManager.handleKeyboardShortcut(event)) {
                        event.consume();
                    }
                }
        );

        // SHOW WINDOW

        primaryStage.setScene(scene);

        primaryStage.show();
    }

    // DOCUMENT CREATION

    private MazeDocument createNewDocument() {

        if (documentTabManager == null) {
            return workspaceManager.createDocument();
        }

        return documentTabManager.createNewDocument();
    }

    // DOCUMENT SWITCHING

    private void beforeDocumentSwitch(MazeDocument previousDocument) {

        if (previousDocument == null) {
            return;
        }

        if (generationController != null) {
            generationController.stopGeneration();
        }

        if (gameplayController != null) {
            gameplayController.deactivateForDocumentSwitch();
        }
    }

    /**
     * Asks before closing a modified document.
     *
     * Save selects the correct document first, so Save Current
     * cannot accidentally save a different tab.
     */
    private boolean confirmDocumentClose(MazeDocument document) {

        if (document == null || !document.isModified()) {
            return true;
        }

        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);

        alert.setTitle("Unsaved Changes");

        alert.setHeaderText(
                "Save changes to " + document.getDisplayName() + "?"
        );

        alert.setContentText(
                "This document contains unsaved changes."
        );

        ButtonType saveButton =
                new ButtonType("Save");

        ButtonType discardButton =
                new ButtonType("Discard");

        ButtonType cancelButton =
                new ButtonType(
                        "Cancel",
                        ButtonBar.ButtonData.CANCEL_CLOSE
                );

        alert.getButtonTypes().setAll(
                saveButton,
                discardButton,
                cancelButton
        );

        Optional<ButtonType> result = alert.showAndWait();

        ButtonType selected = result.orElse(cancelButton);

        if (selected == saveButton) {

            documentTabManager.selectDocument(document);

            fileManager.saveCurrent();

            refreshDocumentTabTitles();

            return !document.isModified();
        }

        return selected == discardButton;
    }

    // DOCUMENT DISPLAY

    private void displayDocument(
            MazeDocument document,
            Slider widthSlider,
            Slider heightSlider,
            Slider complexitySlider,
            Slider fogRadiusSlider,
            Runnable resizeWorkspace
    ) {

        activeDocumentAvailable.set(document != null);

        if (document == null) {

            // NO OPEN DOCUMENTS

            synchronizingDocumentControls = true;

            try {

                shapeCombo.setValue(TopologyType.RECTANGULAR);

                entranceExitModeCombo.setValue(
                        EntranceExitMode.LEFT_TO_RIGHT
                );

                algorithmCombo.setValue(
                        MazeGenerationSettings.DEFAULT_ALGORITHM
                );

                widthSlider.setValue(20);
                heightSlider.setValue(20);
                complexitySlider.setValue(50);

                seedTextField.clear();

                fogOfWarToggle.setSelected(false);
                fogOfWarToggle.setText("Fog of War: OFF");

                fogRadiusSlider.setValue(2);

                playModeToggle.setSelected(false);
                playModeToggle.setText("Playable Mode: OFF");

                showSolutionToggle.setSelected(false);
                showSolutionToggle.setText("Show Solution");

            } finally {
                synchronizingDocumentControls = false;
            }

            mazeCanvas.setRenderer(
                    new RectangularRenderer()
            );

            mazeCanvas.batchUpdate(() -> {

                mazeCanvas.setGrid(null);

                mazeCanvas.setSolvedPath(null);

                mazeCanvas.setCurrentHead(null);

                mazeCanvas.setPlayerCell(null);

                mazeCanvas.setFogOfWarActive(false, 2);

                mazeCanvas.clearPlayerScreenPosition();

                mazeCanvas.setHighlightedCells(List.of());

                mazeCanvas.setHoveredCell(null);
            });

            statsLabel.setText(
                    "Statistics:\nNo maze document open."
            );

            openingStatusLabel.setText(
                    "Create a new maze or open an existing file."
            );

            refreshDocumentTabTitles();

            resizeWorkspace.run();

            return;
        }

        // RESTORE DOCUMENT SETTINGS

        synchronizeActiveDocumentControls(
                document,
                widthSlider,
                heightSlider,
                complexitySlider,
                fogRadiusSlider
        );

        // RESTORE RENDERER

        MazeGrid grid = document.getGrid();

        TopologyType topology = grid != null
                ? grid.getTopology()
                : document.getGenerationSettings().topology();

        setRendererForTopology(topology);

        // RESTORE CANVAS STATE

        mazeCanvas.batchUpdate(() -> {

            mazeCanvas.setGrid(grid);

            mazeCanvas.setSolvedPath(
                    document.getSolutionPath()
            );

            mazeCanvas.setCurrentHead(null);

            mazeCanvas.setPlayerCell(
                    document.getPlayer().getCurrentCell()
            );

            mazeCanvas.setFogOfWarActive(
                    document.isFogOfWarEnabled(),
                    document.getFogRadius()
            );

            mazeCanvas.clearPlayerScreenPosition();

            mazeCanvas.setHighlightedCells(List.of());

            mazeCanvas.setHoveredCell(null);
        });

        // RESET TEMPORARY SHARED GAMEPLAY TOGGLES

        playModeToggle.setSelected(false);
        playModeToggle.setText("Playable Mode: OFF");

        boolean hasSolution =
                document.getSolutionPath() != null;

        showSolutionToggle.setSelected(hasSolution);

        showSolutionToggle.setText(
                hasSolution ? "Hide Solution" : "Show Solution"
        );

        fogOfWarToggle.setSelected(
                document.isFogOfWarEnabled()
        );

        fogOfWarToggle.setText(
                document.isFogOfWarEnabled()
                        ? "Fog of War: ON"
                        : "Fog of War: OFF"
        );

        openingStatusLabel.setText(
                grid == null
                        ? "Generate a maze to begin."
                        : "Active document: " + document.getDisplayName()
        );

        // UPDATE STATISTICS

        updateStatistics(-1);

        refreshDocumentTabTitles();

        resizeWorkspace.run();
    }

    private void setRendererForTopology(TopologyType topology) {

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
    }

    private void synchronizeActiveDocumentControls(
            MazeDocument document,
            Slider widthSlider,
            Slider heightSlider,
            Slider complexitySlider,
            Slider fogRadiusSlider
    ) {

        MazeGenerationSettings settings =
                document.getGenerationSettings();

        synchronizingDocumentControls = true;

        try {

            shapeCombo.setValue(
                    settings.topology()
            );

            entranceExitModeCombo.setValue(
                    entranceExitModeCombo.getItems().contains(
                            settings.entranceExitMode()
                    )
                            ? settings.entranceExitMode()
                            : EntranceExitMode.LEFT_TO_RIGHT
            );

            algorithmCombo.setValue(
                    settings.algorithm()
            );

            widthSlider.setValue(
                    settings.width()
            );

            heightSlider.setValue(
                    settings.height()
            );

            complexitySlider.setValue(
                    settings.complexityFactor() * 100.0
            );

            seedTextField.setText(
                    String.valueOf(document.getSeed())
            );

            fogOfWarToggle.setSelected(
                    document.isFogOfWarEnabled()
            );

            fogOfWarToggle.setText(
                    document.isFogOfWarEnabled()
                            ? "Fog of War: ON"
                            : "Fog of War: OFF"
            );

            fogRadiusSlider.setMax(
                    Math.max(
                            fogRadiusSlider.getMax(),
                            document.getFogRadius()
                    )
            );

            fogRadiusSlider.setValue(
                    document.getFogRadius()
            );

        } finally {
            synchronizingDocumentControls = false;
        }
    }

    // GENERATION SETTINGS PERSISTENCE

    private void saveCurrentGenerationSettings(
            Slider widthSlider,
            Slider heightSlider,
            Slider complexitySlider
    ) {

        if (synchronizingDocumentControls) {
            return;
        }

        MazeDocument document = getActiveDocument();

        if (document == null) {
            return;
        }

        TopologyType topology = shapeCombo.getValue();

        EntranceExitMode entranceExitMode =
                entranceExitModeCombo.getValue();

        String algorithm = algorithmCombo.getValue();

        if (topology == null
                || entranceExitMode == null
                || algorithm == null) {
            return;
        }

        MazeGenerationSettings settings =
                new MazeGenerationSettings(
                        topology,
                        Math.max(1, (int) Math.round(widthSlider.getValue())),
                        Math.max(1, (int) Math.round(heightSlider.getValue())),
                        entranceExitMode,
                        algorithm,
                        Math.max(
                                0.0,
                                Math.min(
                                        1.0,
                                        complexitySlider.getValue() / 100.0
                                )
                        )
                );

        if (!settings.equals(document.getGenerationSettings())) {

            document.setGenerationSettings(settings);

            document.markModified();

            refreshDocumentTabTitles();
        }
    }

    // TAB TITLE REFRESH

    private void refreshDocumentTabTitles() {

        if (documentTabManager != null) {
            documentTabManager.refreshTabTitles();
        }
    }

    // WORKSPACE ACCESS

    private MazeDocument getActiveDocument() {
        return workspaceManager.getActiveDocument();
    }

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

    // GENERATION DELEGATION

    private void startGenerationAnimation(
            int width,
            int height,
            double animDelay,
            double complexityFactor,
            String algorithm
    ) {
        MazeDocument document = getActiveDocument();

        if (document != null) {
            document.markModified();
            refreshDocumentTabTitles();
        }

        if (getActiveDocument() == null) {
            return;
        }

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

            document.markModified();

            refreshDocumentTabTitles();
        }
    }

    /**
     * Clears the solution both from the document and its canvas view.
     */
    private void clearSolution() {

        MazeDocument document = getActiveDocument();

        if (document != null) {

            document.setSolutionPath(null);

            document.markModified();
        }

        mazeCanvas.setSolvedPath(null);

        refreshDocumentTabTitles();
    }

    // STATISTICS

    private void updateStatistics(int pathLength) {

        MazeGrid grid = getActiveGrid();

        if (grid == null) {

            statsLabel.setText(
                    "Statistics:\nNo maze generated."
            );

            refreshDocumentTabTitles();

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

        refreshDocumentTabTitles();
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