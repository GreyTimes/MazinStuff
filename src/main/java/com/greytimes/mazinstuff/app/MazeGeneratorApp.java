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

import com.greytimes.mazinstuff.view.shell.MazeApplicationCommandManager;
import com.greytimes.mazinstuff.view.shell.MazeDocumentTabManager;
import com.greytimes.mazinstuff.view.shell.MazeFileMenuBuilder;
import com.greytimes.mazinstuff.view.shell.MazeStatusBar;
import com.greytimes.mazinstuff.view.shell.MazeToolbarBuilder;
import com.greytimes.mazinstuff.view.shell.MazeUIBuilder;

import com.greytimes.mazinstuff.workspace.WorkspaceManager;
import com.greytimes.mazinstuff.view.shell.WorkspaceAccessibilitySupport;

import javafx.animation.PauseTransition;

import javafx.beans.property.SimpleBooleanProperty;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;

import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuBar;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;

import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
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
 * Each open maze is represented by its own MazeDocument.
 *
 * One shared MazeCanvas is moved between document tab content hosts.
 * Controllers retain document-specific runtime state independently.
 *
 * Supports a complete multi-document file lifecycle:
 * New, Open, Open Recent, Save, Save As, Close, Close All and Exit.
 */
public class MazeGeneratorApp extends javafx.application.Application {

    // CONSTANTS

    private static final double CANVAS_SIZE = 600.0;

    // WORKSPACE

    private final WorkspaceManager workspaceManager =
            new WorkspaceManager();

    private MazeDocumentTabManager documentTabManager;

    private MazeFileMenuBuilder fileMenuBuilder;

    private MazeApplicationCommandManager applicationCommands;

    // APPLICATION WINDOW

    private Stage primaryStage;

    // APPLICATION STATE

    private MazeFileManager fileManager;

    private MazeCanvas mazeCanvas;

    private MazeStatusBar statusBar;

    private final SimpleBooleanProperty activeDocumentAvailable =
            new SimpleBooleanProperty(false);

    private final SimpleBooleanProperty activeDocumentHasMaze =
            new SimpleBooleanProperty(false);

    private boolean synchronizingDocumentControls;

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

        this.primaryStage = primaryStage;

        primaryStage.setTitle(
                "Customizable JavaFX Maze Generator & Solver"
        );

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

        playModeToggle = controls.playModeToggle();

        fogOfWarToggle = controls.fogOfWarToggle();

        themeToggle = controls.themeToggle();

        statsLabel = controls.statsLabel();

        // SLIDERS

        Slider widthSlider = controls.widthSlider();

        Slider heightSlider = controls.heightSlider();

        Slider speedSlider = controls.speedSlider();

        Slider complexitySlider = controls.complexitySlider();

        Slider fogRadiusSlider = controls.fogRadiusSlider();

        // BUTTONS

        Button exportBtn = controls.exportButton();

        Button saveMazeBtn = controls.saveMazeButton();

        Button loadMazeBtn = controls.loadMazeButton();

        Button benchmarkBtn = controls.benchmarkButton();

        Button themeCustomizerBtn =
                controls.themeCustomizerButton();

        Button aboutBtn = controls.aboutButton();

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
                        this::getActiveDocument,

                        playModeToggle,
                        fogOfWarToggle,
                        fogRadiusSlider,
                        showSolutionToggle,
                        openingStatusLabel,

                        this::solveAndDisplayPath,
                        this::updateStatistics
                )
        );

        // INITIALIZE GENERATION CONTROLLER

        generationController = new MazeGenerationController(
                new MazeGenerationController.Dependencies(
                        mazeCanvas,
                        this::getActiveDocument,

                        shapeCombo,
                        entranceExitModeCombo,
                        solverCombo,
                        showSolutionToggle,
                        seedTextField,
                        openingStatusLabel,

                        gameplayController::isPlayModeActive,
                        this::stopMovementAnimation,
                        this::spawnPlayerForCurrentMaze,
                        gameplayController::setCustomSelectionActive,
                        this::updateStatistics
                )
        );

        // INITIALIZE FILE MANAGER

        fileManager = new MazeFileManager(
                new MazeFileManager.Dependencies(
                        primaryStage,
                        mazeCanvas,
                        this::getActiveDocument,

                        shapeCombo,
                        entranceExitModeCombo,
                        algorithmCombo,

                        seedTextField,

                        widthSlider,
                        heightSlider,
                        complexitySlider,
                        fogRadiusSlider,

                        themeToggle,
                        fogOfWarToggle,

                        this::updateStatistics,

                        exportBtn,
                        saveMazeBtn,
                        loadMazeBtn,

                        /*
                         * Opening a file creates a new document.
                         * The tab manager performs the document switch.
                         */
                        () -> { },

                        // Retained for compatibility with the existing API.
                        () -> startGenerationAnimation(
                                20,
                                20,
                                12,
                                0.5,
                                "Recursive Backtracker (DFS)"
                        )
                )
        );

        // FILE MANAGER / TAB CALLBACKS

        fileManager.setDocumentTabCallbacks(
                this::createNewDocument,
                this::refreshDocumentTabTitles
        );

        fileManager.setOpenDocumentsSupplier(
                workspaceManager::getOpenDocuments
        );

        // GENERATION CONFIGURATION LISTENERS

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

        // SEED

        seedTextField.textProperty().addListener(
                (obs, oldValue, newValue) -> {

                    if (synchronizingDocumentControls
                            || newValue == null
                            || newValue.isBlank()) {
                        return;
                    }

                    MazeDocument document = getActiveDocument();

                    if (document == null) {
                        return;
                    }

                    try {

                        long seed = Long.parseLong(
                                newValue.trim()
                        );

                        if (document.getSeed() != seed) {

                            document.setSeed(seed);

                            refreshDocumentTabTitles();
                        }

                    } catch (NumberFormatException ignored) {
                        /*
                         * Text seeds remain supported by the generation
                         * controller. Daily Challenge also uses a date.
                         */
                    }
                }
        );

        // SOLVER SELECTION IS DOCUMENT-SPECIFIC

        solverCombo.valueProperty().addListener(
                (obs, oldValue, newValue) -> {

                    if (synchronizingDocumentControls
                            || newValue == null) {
                        return;
                    }

                    MazeDocument document = getActiveDocument();

                    if (document == null) {
                        return;
                    }

                    document.setSolverAlgorithm(newValue);

                    if (document.isSolutionVisible()
                            && document.getGrid() != null) {

                        solveAndDisplayPath();
                    }

                    refreshDocumentTabTitles();
                }
        );

        // FOG SETTINGS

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

        // SHOW SOLUTION

        showSolutionToggle.setOnAction(event -> {

            MazeDocument document = getActiveDocument();

            MazeGrid grid = getActiveGrid();

            if (document == null || grid == null) {

                showSolutionToggle.setSelected(false);

                return;
            }

            boolean visible =
                    showSolutionToggle.isSelected();

            document.setSolutionVisible(visible);

            if (visible) {

                showSolutionToggle.setText("Hide Solution");

                if (gameplayController.isCustomSelectionActive()
                        || grid.getEntranceCell() == null
                        || grid.getExitCell() == null) {

                    clearSolution();

                    // Retain the display preference.
                    document.setSolutionVisible(true);

                    updateStatistics(-1);

                } else {

                    solveAndDisplayPath();
                }

            } else {

                showSolutionToggle.setText("Show Solution");

                clearSolution();

                updateStatistics(-1);
            }

            refreshDocumentTabTitles();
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
                        "Failed to copy to clipboard: "
                                + ex.getMessage(),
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

            for (MazeCanvas canvas : getWorkspaceCanvases()) {

                MazeDocument document =
                        documentTabManager == null
                                ? getActiveDocument()
                                : documentTabManager.getDocumentForCanvas(canvas);

                if (document == null || canvas.getParent() == null) {
                    continue;
                }

                javafx.geometry.Bounds viewport =
                        canvas.getParent().getLayoutBounds();

                double availableWidth = Math.max(
                        100.0,
                        viewport.getWidth() - 30.0
                );

                double availableHeight = Math.max(
                        100.0,
                        viewport.getHeight() - 60.0
                );

                MazeGrid grid = document.getGrid();

                double renderWidth = availableWidth;
                double renderHeight = availableHeight;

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

                    double size = Math.min(availableWidth, availableHeight);
                    renderWidth = size;
                    renderHeight = size;
                }

                canvas.resizeCanvas(renderWidth, renderHeight);

                if (grid == null) {
                    continue;
                }

                if (grid.getTopology() == TopologyType.RECTANGULAR) {

                    double cellWidth = renderWidth / Math.max(1, grid.cols);
                    double cellHeight = renderHeight / Math.max(1, grid.rows);

                    for (com.greytimes.mazinstuff.model.grid.Cell cell :
                            grid.getAllCells()) {
                        cell.screenX = (cell.x + 0.5) * cellWidth;
                        cell.screenY = (cell.y + 0.5) * cellHeight;
                    }

                } else if (grid.isCircular()) {

                    grid.layoutCircularGrid(renderWidth, renderHeight, 0.0);

                } else if (grid.isPolygonal()) {

                    grid.layoutPolygonGrid(renderWidth, renderHeight, 0.0);
                }

                canvas.draw();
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

        // Every pane has its own canvas, but the application controllers
        // remain shared and resolve the target canvas by document ID.
        documentTabManager.setCanvasCreatedCallback(canvas -> {
            canvas.setThemeConfig(themeConfig);
            canvas.setDarkMode(themeConfig.isDarkMode());
            gameplayController.registerCanvas(canvas);
        });

        generationController.setCanvasResolver(
                documentTabManager::getCanvasForDocument
        );

        gameplayController.setCanvasResolver(
                documentTabManager::getCanvasForDocument
        );

        generationController.setDocumentDisplayedPredicate(
                documentTabManager::isDocumentDisplayed
        );

        gameplayController.setDocumentDisplayedPredicate(
                documentTabManager::isDocumentDisplayed
        );

        fileManager.setCanvasResolver(
                documentTabManager::getCanvasForDocument
        );

        documentTabManager.setWorkspaceResizedCallback(
                resizeDebouncer::playFromStart
        );

        // DOCUMENT RESOURCE CLEANUP

        documentTabManager.setDocumentClosingCallback(
                this::releaseDocumentResources
        );

        // INITIAL DOCUMENT

        documentTabManager.addInitialDocument(initialDocument);

        // --------------------------------------------------
        // APPLICATION STATUS BAR
        // --------------------------------------------------

        /*
         * MazeUIBuilder already creates the bottom status-bar HBox
         * and passes that same node to the View menu.
         *
         * MazeStatusBar replaces its children without replacing the
         * HBox itself. Therefore View -> Show Status Bar continues
         * controlling exactly the same node.
         */
        BorderPane applicationRoot =
                (BorderPane) scene.getRoot();

        Node statusBarNode =
                applicationRoot.getBottom();

        if (!(statusBarNode instanceof HBox statusBarHost)) {

            throw new IllegalStateException(
                    "The application status bar container could not be found."
            );
        }

        statusBar = new MazeStatusBar(
                statusBarHost,
                this::getActiveDocument,
                this::getActiveCanvas
        );

        statusBar.refresh();

        // FILE OPEN CALLBACKS

        fileManager.setDocumentOpenCallback(
                documentTabManager::openDocumentForFile
        );

        // COMPLETE FILE MENU

        fileMenuBuilder = new MazeFileMenuBuilder(
                primaryStage,
                scene,
                fileManager,
                documentTabManager,
                workspaceManager,
                this::createNewDocument,
                this::requestExit
        );

        fileManager.setRecentFilesChangedCallback(
                fileMenuBuilder::refreshRecentFiles
        );

        // CENTRALIZED APPLICATION COMMANDS / KEYBOARD SHORTCUTS

        initializeApplicationCommands(
                scene,
                controls.commands(),
                controls.generateButton(),
                controls.loadMazeButton(),
                controls.saveMazeButton(),
                widthSlider,
                heightSlider,
                speedSlider,
                complexitySlider
        );

        // WINDOW CLOSE CONFIRMATION

        primaryStage.setOnCloseRequest(event -> {

            if (documentTabManager != null
                    && !documentTabManager.closeAllDocuments()) {

                event.consume();
            }
        });

        // STOP STATUS UPDATES WHEN THE WINDOW IS HIDDEN

        primaryStage.addEventHandler(
                javafx.stage.WindowEvent.WINDOW_HIDDEN,
                event -> {

                    if (statusBar != null) {
                        statusBar.dispose();
                    }
                }
        );

        // SHOW WINDOW

        primaryStage.setScene(scene);

        // SCREEN-AWARE SIZING AND ACCESSIBILITY
        WorkspaceAccessibilitySupport.install(scene, primaryStage);

        primaryStage.show();

        refreshStatusBar();
    }

    // --------------------------------------------------
    // CENTRALIZED APPLICATION COMMANDS
    // --------------------------------------------------

    /**
     * Registers application operations once, then connects the existing
     * toolbar/menu command controls and the Scene keyboard filter to them.
     *
     * The controls passed to MazeMenuBarBuilder are the same Button instances
     * used by the toolbar. Their menu actions therefore reach these handlers
     * through the same command adapters rather than duplicating operations.
     */
    private void initializeApplicationCommands(
            Scene scene,
            MazeToolbarBuilder.Commands toolbarCommands,
            Button generateButton,
            Button loadMazeButton,
            Button saveMazeButton,
            Slider widthSlider,
            Slider heightSlider,
            Slider speedSlider,
            Slider complexitySlider
    ) {

        applicationCommands =
                new MazeApplicationCommandManager();

        applicationCommands.register(
                MazeApplicationCommandManager.CommandId.NEW_MAZE,
                "New Maze",
                this::createNewDocument
        );

        applicationCommands.register(
                MazeApplicationCommandManager.CommandId.OPEN_MAZE,
                "Open Maze",
                fileManager::openCurrent
        );

        applicationCommands.register(
                MazeApplicationCommandManager.CommandId.SAVE,
                "Save",
                fileManager::saveCurrent,
                activeDocumentHasMaze::get
        );

        applicationCommands.register(
                MazeApplicationCommandManager.CommandId.SAVE_AS,
                "Save As",
                fileManager::saveAsCurrent,
                activeDocumentHasMaze::get
        );

        applicationCommands.register(
                MazeApplicationCommandManager.CommandId.CLOSE_CURRENT_TAB,
                "Close Current Tab",
                documentTabManager::closeCurrentDocument,
                documentTabManager::canCloseCurrentDocument
        );

        applicationCommands.register(
                MazeApplicationCommandManager.CommandId.NEXT_DOCUMENT,
                "Next Document",
                documentTabManager::selectNextDocument,
                documentTabManager::canNavigateDocuments
        );

        applicationCommands.register(
                MazeApplicationCommandManager.CommandId.PREVIOUS_DOCUMENT,
                "Previous Document",
                documentTabManager::selectPreviousDocument,
                documentTabManager::canNavigateDocuments
        );

        applicationCommands.register(
                MazeApplicationCommandManager.CommandId.ZOOM_IN,
                "Zoom In",
                () -> getActiveCanvas().zoomIn(),
                activeDocumentHasMaze::get
        );

        applicationCommands.register(
                MazeApplicationCommandManager.CommandId.ZOOM_OUT,
                "Zoom Out",
                () -> getActiveCanvas().zoomOut(),
                activeDocumentHasMaze::get
        );

        applicationCommands.register(
                MazeApplicationCommandManager.CommandId.RESET_ZOOM,
                "Reset Zoom",
                () -> getActiveCanvas().resetZoom(),
                activeDocumentHasMaze::get
        );

        applicationCommands.register(
                MazeApplicationCommandManager.CommandId.FULLSCREEN,
                "Toggle Fullscreen",
                () -> primaryStage.setFullScreen(!primaryStage.isFullScreen())
        );

        applicationCommands.register(
                MazeApplicationCommandManager.CommandId.GENERATE,
                "Generate Maze",
                () -> {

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
                },
                () -> activeDocumentAvailable.get()
                        && !generationController.isGenerationRunning()
        );

        applicationCommands.register(
                MazeApplicationCommandManager.CommandId.PAUSE_GENERATION,
                "Pause Generation",
                generationController::pauseGeneration,
                () -> generationController.isGenerationRunning()
                        && !generationController.generationPausedProperty().get()
        );

        applicationCommands.register(
                MazeApplicationCommandManager.CommandId.RESUME_GENERATION,
                "Resume Generation",
                generationController::resumeGeneration,
                () -> generationController.isGenerationRunning()
                        && generationController.generationPausedProperty().get()
        );

        applicationCommands.register(
                MazeApplicationCommandManager.CommandId.STOP_GENERATION,
                "Stop Generation",
                generationController::stopGeneration,
                generationController::isGenerationRunning
        );

        // BIND TOOLBAR CONTROLS TO CENTRAL COMMANDS

        applicationCommands.bindButton(
                MazeApplicationCommandManager.CommandId.NEW_MAZE,
                toolbarCommands.newMaze()
        );

        applicationCommands.bindButton(
                MazeApplicationCommandManager.CommandId.OPEN_MAZE,
                toolbarCommands.open()
        );

        applicationCommands.bindButton(
                MazeApplicationCommandManager.CommandId.SAVE,
                toolbarCommands.save()
        );

        applicationCommands.bindButton(
                MazeApplicationCommandManager.CommandId.SAVE_AS,
                toolbarCommands.saveAs()
        );

        applicationCommands.bindButton(
                MazeApplicationCommandManager.CommandId.GENERATE,
                toolbarCommands.generate()
        );

        applicationCommands.bindButton(
                MazeApplicationCommandManager.CommandId.PAUSE_GENERATION,
                toolbarCommands.pause()
        );

        applicationCommands.bindButton(
                MazeApplicationCommandManager.CommandId.RESUME_GENERATION,
                toolbarCommands.resume()
        );

        applicationCommands.bindButton(
                MazeApplicationCommandManager.CommandId.STOP_GENERATION,
                toolbarCommands.stop()
        );

        applicationCommands.bindButton(
                MazeApplicationCommandManager.CommandId.ZOOM_IN,
                toolbarCommands.zoomIn()
        );

        applicationCommands.bindButton(
                MazeApplicationCommandManager.CommandId.ZOOM_OUT,
                toolbarCommands.zoomOut()
        );

        applicationCommands.bindButton(
                MazeApplicationCommandManager.CommandId.RESET_ZOOM,
                toolbarCommands.fit()
        );

        // BIND SIDEBAR CONTROLS TO THE SAME COMMANDS

        applicationCommands.bindButton(
                MazeApplicationCommandManager.CommandId.GENERATE,
                generateButton
        );

        applicationCommands.bindButton(
                MazeApplicationCommandManager.CommandId.OPEN_MAZE,
                loadMazeButton
        );

        applicationCommands.bindButton(
                MazeApplicationCommandManager.CommandId.SAVE,
                saveMazeButton
        );

        // ENABLE / DISABLE CONTROLS ACCORDING TO APPLICATION STATE

        var running =
                generationController.generationRunningProperty();

        var paused =
                generationController.generationPausedProperty();

        var hasMaze =
                activeDocumentHasMaze;

        toolbarCommands.pause().disableProperty().bind(
                running.not().or(paused)
        );

        toolbarCommands.resume().disableProperty().bind(
                running.not().or(paused.not())
        );

        toolbarCommands.stop().disableProperty().bind(
                running.not()
        );

        toolbarCommands.save().disableProperty().bind(
                hasMaze.not()
        );

        toolbarCommands.saveAs().disableProperty().bind(
                hasMaze.not()
        );

        toolbarCommands.zoomIn().disableProperty().bind(
                hasMaze.not()
        );

        toolbarCommands.zoomOut().disableProperty().bind(
                hasMaze.not()
        );

        toolbarCommands.fit().disableProperty().bind(
                hasMaze.not()
        );

        toolbarCommands.generate().disableProperty().bind(
                running.or(activeDocumentAvailable.not())
        );

        generateButton.disableProperty().bind(
                running.or(activeDocumentAvailable.not())
        );

        saveMazeButton.disableProperty().bind(
                hasMaze.not()
        );

        // BIND MENU ITEMS TO THE SAME COMMANDS

        MenuBar menuBar = findMenuBar(
                scene.getRoot()
        );

        if (menuBar == null) {

            throw new IllegalStateException(
                    "The application menu bar could not be found in the scene graph."
            );
        }

        applicationCommands.bindMenuBar(menuBar);

        // REGISTER AND INSTALL KEYBOARD SHORTCUTS

        applicationCommands.registerDefaultShortcuts();

        applicationCommands.install(scene);
    }

    /**
     * Finds the MenuBar in the scene graph without relying on CSS lookup.
     */
    private MenuBar findMenuBar(Node node) {

        if (node instanceof MenuBar menuBar) {
            return menuBar;
        }

        if (node instanceof Parent parent) {

            for (Node child : parent.getChildrenUnmodifiable()) {

                MenuBar found = findMenuBar(child);

                if (found != null) {
                    return found;
                }
            }
        }

        return null;
    }

    // --------------------------------------------------
    // FILE MENU EXIT
    // --------------------------------------------------

    /**
     * Exit menu action.
     *
     * The application closes only after every document has passed
     * its individual unsaved-changes confirmation.
     */
    private void requestExit() {

        if (documentTabManager == null) {
            primaryStage.close();
            return;
        }

        if (documentTabManager.closeAllDocuments()) {
            primaryStage.close();
        }
    }

    // --------------------------------------------------
    // DOCUMENT CREATION
    // --------------------------------------------------

    private MazeDocument createNewDocument() {

        if (documentTabManager == null) {
            return workspaceManager.createDocument();
        }

        return documentTabManager.createNewDocument();
    }

    // --------------------------------------------------
    // DOCUMENT SWITCHING
    // --------------------------------------------------

    /**
     * Tab switching must not stop generation or gameplay.
     *
     * Controllers keep document-specific tasks indexed by document ID.
     */
    private void beforeDocumentSwitch(
            MazeDocument previousDocument
    ) {
        // Intentionally no global animation teardown here.
    }

    /**
     * Releases resources belonging exclusively to a closing document.
     */
    private void releaseDocumentResources(
            MazeDocument document
    ) {

        if (document == null) {
            return;
        }

        generationController.closeDocument(document);

        gameplayController.closeDocument(document);
    }

    // --------------------------------------------------
    // DOCUMENT CLOSE CONFIRMATION
    // --------------------------------------------------

    private boolean confirmDocumentClose(
            MazeDocument document
    ) {

        if (document == null || !document.isModified()) {
            return true;
        }

        Alert alert = new Alert(
                Alert.AlertType.CONFIRMATION
        );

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

        Optional<ButtonType> result =
                alert.showAndWait();

        ButtonType selected =
                result.orElse(cancelButton);

        if (selected == saveButton) {

            /*
             * Select the document before invoking Save.
             * Save Current then serializes this exact document.
             */
            documentTabManager.selectDocument(document);

            fileManager.saveCurrent();

            refreshDocumentTabTitles();

            /*
             * A successful save clears modified state.
             * A cancelled Save As or a failed save leaves it modified.
             */
            return !document.isModified();
        }

        return selected == discardButton;
    }

    // --------------------------------------------------
    // DOCUMENT DISPLAY
    // --------------------------------------------------

    private void displayDocument(
            MazeDocument document,
            Slider widthSlider,
            Slider heightSlider,
            Slider complexitySlider,
            Slider fogRadiusSlider,
            Runnable resizeWorkspace
    ) {

        MazeCanvas canvas = document == null
                ? getActiveCanvas()
                : documentTabManager.getCanvasForDocument(document);

        if (canvas == null) {
            return;
        }

        activeDocumentAvailable.set(document != null);

        activeDocumentHasMaze.set(
                document != null && document.getGrid() != null
        );

        // UPDATE CONTROLLER ACTIVE-DOCUMENT PROPERTIES FIRST

        generationController.activateDocument(document);

        gameplayController.activateDocument(document);

        if (document == null) {

            // NO OPEN DOCUMENTS

            synchronizingDocumentControls = true;

            try {

                shapeCombo.setValue(
                        TopologyType.RECTANGULAR
                );

                entranceExitModeCombo.setValue(
                        EntranceExitMode.LEFT_TO_RIGHT
                );

                algorithmCombo.setValue(
                        MazeGenerationSettings.DEFAULT_ALGORITHM
                );

                solverCombo.setValue(
                        "Breadth-First Search (BFS)"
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

            canvas.setRenderer(
                    new RectangularRenderer()
            );

            canvas.batchUpdate(() -> {

                canvas.setGrid(null);

                canvas.setSolvedPath(null);

                canvas.setCurrentHead(null);

                canvas.setPlayerCell(null);

                canvas.setFogOfWarActive(false, 2);

                canvas.clearPlayerScreenPosition();

                canvas.setHighlightedCells(List.of());

                canvas.setHoveredCell(null);
            });

            statsLabel.setText(
                    "Statistics:\nNo maze document open."
            );

            openingStatusLabel.setText(
                    "Create a new maze or open an existing file."
            );

            refreshDocumentTabTitles();

            resizeWorkspace.run();

            refreshStatusBar();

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

        setRendererForTopology(canvas, topology);

        // RESTORE CANVAS STATE

        canvas.batchUpdate(() -> {

            canvas.setGrid(grid);

            canvas.setSolvedPath(
                    document.getSolutionPath()
            );

            canvas.setCurrentHead(
                    document.getGenerationHead()
            );

            canvas.setPlayerCell(
                    document.getPlayer().getCurrentCell()
            );

            canvas.setFogOfWarActive(
                    document.isFogOfWarEnabled(),
                    document.getFogRadius()
            );

            canvas.clearPlayerScreenPosition();

            canvas.setHighlightedCells(List.of());

            canvas.setHoveredCell(null);
        });

        // RESTORE SOLUTION VISIBILITY

        showSolutionToggle.setSelected(
                document.isSolutionVisible()
        );

        showSolutionToggle.setText(
                document.isSolutionVisible()
                        ? "Hide Solution"
                        : "Show Solution"
        );

        // RESTORE PLAY MODE

        playModeToggle.setSelected(
                document.isPlayModeEnabled()
        );

        playModeToggle.setText(
                document.isPlayModeEnabled()
                        ? "Playable Mode: ON"
                        : "Playable Mode: OFF"
        );

        // RESTORE GENERATION STATUS

        openingStatusLabel.setText(
                document.getGenerationStatus()
        );

        entranceExitModeCombo.setDisable(
                document.isGenerationRunning()
        );

        // RESTORE GAMEPLAY OVERLAYS AND SETTINGS

        gameplayController.activateDocument(document);

        // UPDATE STATISTICS

        updateStatistics(
                document.getSolutionPath().isEmpty()
                        ? -1
                        : document.getSolutionPath().size()
        );

        refreshDocumentTabTitles();

        resizeWorkspace.run();

        refreshStatusBar();
    }

    // --------------------------------------------------
    // DOCUMENT CONTROL SYNCHRONIZATION
    // --------------------------------------------------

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

            solverCombo.setValue(
                    solverCombo.getItems().contains(
                            document.getSolverAlgorithm()
                    )
                            ? document.getSolverAlgorithm()
                            : "Breadth-First Search (BFS)"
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

    // --------------------------------------------------
    // RENDERER
    // --------------------------------------------------

    private void setRendererForTopology(
            MazeCanvas canvas,
            TopologyType topology
    ) {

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

    // --------------------------------------------------
    // GENERATION SETTINGS PERSISTENCE
    // --------------------------------------------------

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
                        Math.max(
                                1,
                                (int) Math.round(widthSlider.getValue())
                        ),
                        Math.max(
                                1,
                                (int) Math.round(heightSlider.getValue())
                        ),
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

        document.setGenerationSettings(settings);

        refreshDocumentTabTitles();
    }

    // --------------------------------------------------
    // TAB TITLE REFRESH
    // --------------------------------------------------

    private void refreshDocumentTabTitles() {

        if (documentTabManager != null) {
            documentTabManager.refreshTabTitles();
        }

        refreshStatusBar();
    }

    // --------------------------------------------------
    // STATUS BAR
    // --------------------------------------------------

    private void refreshStatusBar() {

        if (statusBar != null) {
            statusBar.refresh();
        }
    }

    // --------------------------------------------------
    // WORKSPACE ACCESS
    // --------------------------------------------------

    private MazeDocument getActiveDocument() {

        return documentTabManager == null
                ? workspaceManager.getActiveDocument()
                : documentTabManager.getDisplayedDocument();
    }

    private MazeCanvas getActiveCanvas() {

        if (documentTabManager == null) {
            return mazeCanvas;
        }

        MazeDocument document = getActiveDocument();

        return document == null
                ? documentTabManager.getCanvasForActivePane()
                : documentTabManager.getCanvasForDocument(document);
    }

    private List<MazeCanvas> getWorkspaceCanvases() {

        return documentTabManager == null
                ? List.of(mazeCanvas)
                : documentTabManager.getCanvases();
    }

    private MazeGrid getActiveGrid() {

        MazeDocument document = getActiveDocument();

        return document == null
                ? null
                : document.getGrid();
    }

    // --------------------------------------------------
    // THEME MANAGEMENT
    // --------------------------------------------------

    private void applyThemeAppearance(
            Stage owner,
            MazeThemeConfig themeConfig
    ) {

        boolean dark = themeConfig.isDarkMode();

        themeToggle.setSelected(dark);

        themeToggle.setText(
                dark ? "Theme: Dark" : "Theme: Light"
        );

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

        for (MazeCanvas canvas : getWorkspaceCanvases()) {

            canvas.setThemeConfig(themeConfig);

            canvas.setDarkMode(dark);

            canvas.draw();
        }

        themeConfig.save();
    }

    // --------------------------------------------------
    // GENERATION DELEGATION
    // --------------------------------------------------

    private void startGenerationAnimation(
            int width,
            int height,
            double animDelay,
            double complexityFactor,
            String algorithm
    ) {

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

        refreshDocumentTabTitles();
    }

    // --------------------------------------------------
    // GAMEPLAY DELEGATION
    // --------------------------------------------------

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

    // --------------------------------------------------
    // SOLUTION MANAGEMENT
    // --------------------------------------------------

    private void solveAndDisplayPath() {

        if (generationController == null) {
            return;
        }

        generationController.solveAndDisplayPath();

        refreshDocumentTabTitles();
    }

    private void clearSolution() {

        MazeDocument document = getActiveDocument();

        if (document != null) {

            document.setSolutionPath(null);

            document.setSolutionVisible(false);
        }

        getActiveCanvas().setSolvedPath(null);

        refreshDocumentTabTitles();
    }

    // --------------------------------------------------
    // STATISTICS
    // --------------------------------------------------

    private void updateStatistics(int pathLength) {

        MazeGrid grid = getActiveGrid();

        activeDocumentHasMaze.set(grid != null);

        if (grid == null) {

            statsLabel.setText(
                    "Statistics:\nNo maze generated."
            );

            refreshDocumentTabTitles();

            return;
        }

        MazeDocument document = getActiveDocument();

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

        if (document != null) {

            document.setSolutionPath(
                    getActiveCanvas().getSolvedPath()
            );
        }

        refreshDocumentTabTitles();
    }

    // --------------------------------------------------
    // APPLICATION ENTRY POINT
    // --------------------------------------------------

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