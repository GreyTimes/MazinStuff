package com.greytimes.mazinstuff.controller;

import com.greytimes.mazinstuff.document.MazeDocument;
import com.greytimes.mazinstuff.document.MazeGenerationSettings;

import com.greytimes.mazinstuff.model.configuration.EntranceExitMode;
import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.topology.PolygonCell;
import com.greytimes.mazinstuff.model.topology.TopologyType;

import com.greytimes.mazinstuff.view.rendering.CircularRenderer;
import com.greytimes.mazinstuff.view.rendering.HexagonalRenderer;
import com.greytimes.mazinstuff.view.rendering.MazeCanvas;
import com.greytimes.mazinstuff.view.rendering.RectangularRenderer;
import com.greytimes.mazinstuff.view.rendering.TriangularRenderer;

import javafx.embed.swing.SwingFXUtils;

import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;

import javafx.scene.image.WritableImage;

import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import javax.imageio.ImageIO;

import java.io.File;
import java.io.IOException;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Objects;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * Handles maze file operations:
 * - Saving and loading .maze documents.
 * - Exporting maze images as PNG or JPG.
 *
 * Maze data and file metadata are owned by MazeDocument.
 * The file manager operates on the currently active document.
 *
 * Supports legacy file formats 1 and 2.
 * New files are saved using format version 3.
 */
public final class MazeFileManager {

    private static final double CANVAS_SIZE = 600.0;
    private static final double GEOMETRY_PADDING = 22.0;

    private static final int CURRENT_FORMAT_VERSION = 3;

    // DEPENDENCIES

    public record Dependencies(
            Stage owner,
            MazeCanvas mazeCanvas,
            Supplier<MazeDocument> documentSupplier,

            ComboBox<TopologyType> shapeCombo,
            ComboBox<EntranceExitMode> entranceExitModeCombo,
            ComboBox<String> algorithmCombo,

            TextField seedTextField,

            Slider widthSlider,
            Slider heightSlider,
            Slider complexitySlider,
            Slider fogRadiusSlider,

            ToggleButton themeToggle,
            ToggleButton fogOfWarToggle,

            IntConsumer updateStatistics,

            Button exportButton,
            Button saveMazeButton,
            Button loadMazeButton,

            Runnable beforeDocumentReplacement,
            Runnable fallbackGeneration
    ) { }

    private final Dependencies dependencies;

    /*
     * These callbacks are configured by MazeGeneratorApp.
     *
     * createDocumentForOpen:
     * Creates a new document and opens it in a new tab.
     *
     * refreshDocumentTabs:
     * Refreshes tab titles after save/load operations.
     */
    private Supplier<MazeDocument> createDocumentForOpen;
    private Runnable refreshDocumentTabs = () -> { };

    // CONSTRUCTOR

    public MazeFileManager(Dependencies dependencies) {

        this.dependencies = Objects.requireNonNull(
                dependencies,
                "File manager dependencies cannot be null."
        );

        Objects.requireNonNull(
                dependencies.documentSupplier(),
                "Document supplier cannot be null."
        );

        Objects.requireNonNull(
                dependencies.beforeDocumentReplacement(),
                "Document replacement callback cannot be null."
        );

        createDocumentForOpen = this::getActiveDocument;

        initializeActions();
    }

    /**
     * Configures the callbacks used by the tabbed document workspace.
     *
     * The original Dependencies record is intentionally unchanged
     * so existing callers and tests do not need a new constructor.
     */
    public void setDocumentTabCallbacks(
            Supplier<MazeDocument> createDocumentForOpen,
            Runnable refreshDocumentTabs
    ) {
        this.createDocumentForOpen = Objects.requireNonNull(
                createDocumentForOpen,
                "Document creation callback cannot be null."
        );

        this.refreshDocumentTabs = Objects.requireNonNull(
                refreshDocumentTabs,
                "Tab refresh callback cannot be null."
        );
    }

    // ACTIVE DOCUMENT

    private MazeDocument getActiveDocument() {
        return dependencies.documentSupplier().get();
    }

    private MazeGrid getActiveGrid() {

        MazeDocument document = getActiveDocument();

        return document == null
                ? null
                : document.getGrid();
    }

    // REGISTER BUTTON ACTIONS

    private void initializeActions() {

        dependencies.exportButton().setOnAction(
                event -> exportMazeImage()
        );

        dependencies.saveMazeButton().setOnAction(
                event -> saveLabyrinthFile(true)
        );

        dependencies.loadMazeButton().setOnAction(
                event -> loadLabyrinthFile()
        );
    }

    /**
     * Public entry point for the toolbar and menu Open command.
     */
    public void openCurrent() {
        loadLabyrinthFile();
    }

    /**
     * Saves the active document using its existing file path,
     * or asks for a path when it has not been saved before.
     */
    public void saveCurrent() {
        saveLabyrinthFile(false);
    }

    /**
     * Always asks for a destination path.
     */
    public void saveAsCurrent() {
        saveLabyrinthFile(true);
    }

    // IMAGE EXPORT

    private void exportMazeImage() {

        MazeCanvas mazeCanvas = dependencies.mazeCanvas();
        MazeGrid grid = getActiveGrid();

        if (mazeCanvas == null || grid == null) {

            new Alert(
                    Alert.AlertType.WARNING,
                    "No maze available to export.",
                    ButtonType.OK
            ).show();

            return;
        }

        try {

            // CHOOSE IMAGE FORMAT

            ChoiceDialog<String> formatDialog =
                    new ChoiceDialog<>("PNG", "PNG", "JPG");

            formatDialog.setTitle("Export Image Format");
            formatDialog.setHeaderText("Choose Image Export Format");
            formatDialog.setContentText("Format:");

            Optional<String> result = formatDialog.showAndWait();

            if (result.isEmpty()) {
                return;
            }

            String format = result.get();

            // FILE CHOOSER

            FileChooser fileChooser = new FileChooser();

            fileChooser.setTitle(
                    "Save Maze Image (" + format + ")"
            );

            if ("JPG".equalsIgnoreCase(format)) {

                fileChooser.getExtensionFilters().add(
                        new FileChooser.ExtensionFilter(
                                "JPG Image (*.jpg)",
                                "*.jpg"
                        )
                );

                fileChooser.setInitialFileName("maze.jpg");

            } else {

                fileChooser.getExtensionFilters().add(
                        new FileChooser.ExtensionFilter(
                                "PNG Image (*.png)",
                                "*.png"
                        )
                );

                fileChooser.setInitialFileName("maze.png");
            }

            File file = fileChooser.showSaveDialog(
                    dependencies.owner()
            );

            if (file == null) {
                return;
            }

            // SNAPSHOT CANVAS

            int width = Math.max(1, (int) mazeCanvas.getWidth());
            int height = Math.max(1, (int) mazeCanvas.getHeight());

            WritableImage image = new WritableImage(width, height);

            mazeCanvas.snapshot(null, image);

            BufferedImage bufferedImage =
                    SwingFXUtils.fromFXImage(image, null);

            if (bufferedImage == null) {
                throw new IOException(
                        "Failed to create image snapshot from canvas."
                );
            }

            // JPG EXPORT WITH SOLID BACKGROUND

            if ("JPG".equalsIgnoreCase(format)) {

                BufferedImage solidImage = new BufferedImage(
                        width,
                        height,
                        BufferedImage.TYPE_INT_RGB
                );

                Graphics2D graphics = solidImage.createGraphics();

                try {

                    graphics.setColor(
                            dependencies.themeToggle().isSelected()
                                    ? java.awt.Color.BLACK
                                    : java.awt.Color.WHITE
                    );

                    graphics.fillRect(0, 0, width, height);

                    graphics.drawImage(
                            bufferedImage,
                            0,
                            0,
                            null
                    );

                } finally {
                    graphics.dispose();
                }

                boolean written = ImageIO.write(
                        solidImage,
                        "jpg",
                        file
                );

                if (!written) {
                    throw new IOException(
                            "No appropriate JPG writer found."
                    );
                }

            } else {

                // PNG EXPORT

                boolean written = ImageIO.write(
                        bufferedImage,
                        "png",
                        file
                );

                if (!written) {
                    throw new IOException(
                            "No appropriate PNG writer found."
                    );
                }
            }

            new Alert(
                    Alert.AlertType.INFORMATION,
                    "Image successfully exported!",
                    ButtonType.OK
            ).show();

        } catch (Exception ex) {

            Alert alert = new Alert(Alert.AlertType.ERROR);

            alert.setTitle("Export Error");
            alert.setHeaderText("Failed to export maze image.");

            alert.setContentText(
                    "Check disk space or write permissions: "
                            + ex.getMessage()
            );

            alert.showAndWait();
        }
    }

    // SAVE LABYRINTH

    private void saveLabyrinthFile(boolean saveAs) {

        MazeDocument document = getActiveDocument();

        if (document == null || document.getGrid() == null) {

            new Alert(
                    Alert.AlertType.WARNING,
                    "No maze document available to save.",
                    ButtonType.OK
            ).show();

            return;
        }

        MazeGrid grid = document.getGrid();

        File file = saveAs
                ? null
                : document.getFilePath()
                .map(Path::toFile)
                .orElse(null);

        if (file == null) {

            FileChooser chooser = new FileChooser();

            chooser.setTitle("Save Labyrinth File");

            chooser.getExtensionFilters().add(
                    new FileChooser.ExtensionFilter(
                            "Labyrinth Files (*.maze)",
                            "*.maze"
                    )
            );

            chooser.setInitialFileName(
                    document.getDisplayName().equals("Untitled")
                            ? "labyrinth.maze"
                            : document.getDisplayName()
            );

            document.getFilePath().ifPresent(path -> {

                Path parent = path.getParent();

                if (parent != null && Files.isDirectory(parent)) {
                    chooser.setInitialDirectory(parent.toFile());
                }
            });

            file = chooser.showSaveDialog(dependencies.owner());
        }

        if (file == null) {
            return;
        }

        try {

            // JSON STRUCTURE

            com.google.gson.Gson gson =
                    new com.google.gson.GsonBuilder()
                            .setPrettyPrinting()
                            .create();

            Map<String, Object> data = new LinkedHashMap<>();

            data.put("formatVersion", CURRENT_FORMAT_VERSION);
            data.put("cols", grid.cols);
            data.put("rows", grid.rows);
            data.put("topology", grid.getTopology().name());
            data.put("polarRingCount", grid.getPolarRingCount());

            // DOCUMENT METADATA

            data.put("seed", String.valueOf(document.getSeed()));

            data.put(
                    "fogOfWarEnabled",
                    document.isFogOfWarEnabled()
            );

            data.put(
                    "fogRadius",
                    document.getFogRadius()
            );

            // GENERATION SETTINGS

            MazeGenerationSettings settings =
                    document.getGenerationSettings();

            Map<String, Object> generationData =
                    new LinkedHashMap<>();

            generationData.put("topology", settings.topology().name());
            generationData.put("width", settings.width());
            generationData.put("height", settings.height());

            generationData.put(
                    "entranceExitMode",
                    settings.entranceExitMode().name()
            );

            generationData.put("algorithm", settings.algorithm());

            generationData.put(
                    "complexityFactor",
                    settings.complexityFactor()
            );

            data.put("generationSettings", generationData);

            // SERIALIZE CELLS

            List<Cell> allCells = grid.getAllCells();

            /*
             * Stable IDs are necessary because triangular cells
             * can share the same x/y coordinates.
             */

            Map<Cell, Integer> cellIds = new IdentityHashMap<>();

            for (int i = 0; i < allCells.size(); i++) {
                cellIds.put(allCells.get(i), i);
            }

            List<Map<String, Object>> cellList = new ArrayList<>();

            for (int cellIndex = 0;
                 cellIndex < allCells.size();
                 cellIndex++) {

                Cell cell = allCells.get(cellIndex);

                Map<String, Object> cellData = new LinkedHashMap<>();

                cellData.put("id", cellIndex);
                cellData.put("x", cell.x);
                cellData.put("y", cell.y);
                cellData.put("screenX", cell.getScreenX());
                cellData.put("screenY", cell.getScreenY());
                cellData.put("discovered", cell.discovered);
                cellData.put("isEntrance", cell.isEntrance);
                cellData.put("isExit", cell.isExit);

                // SAVE NEIGHBOURS USING STABLE CELL IDS

                Map<String, Boolean> neighborsById =
                        new LinkedHashMap<>();

                // Retain legacy coordinate references for older readers.

                Map<String, Boolean> legacyNeighbors =
                        new LinkedHashMap<>();

                for (Map.Entry<Cell, Boolean> entry :
                        cell.getNeighbors().entrySet()) {

                    Cell neighbor = entry.getKey();

                    Integer neighborId = cellIds.get(neighbor);

                    boolean open = Boolean.TRUE.equals(entry.getValue());

                    if (neighborId != null) {
                        neighborsById.put(
                                String.valueOf(neighborId),
                                open
                        );
                    }

                    legacyNeighbors.put(
                            neighbor.x + "," + neighbor.y,
                            open
                    );
                }

                cellData.put("neighborsById", neighborsById);
                cellData.put("neighbors", legacyNeighbors);

                // SAVE RECTANGULAR WALLS INCLUDING EXTERIOR OPENINGS

                if (grid.getTopology() == TopologyType.RECTANGULAR) {

                    List<Boolean> savedWalls = new ArrayList<>(4);

                    for (boolean wall : cell.walls) {
                        savedWalls.add(wall);
                    }

                    cellData.put("walls", savedWalls);
                }

                // SAVE POLYGON ENTRANCE / EXIT OPENING

                if (cell instanceof PolygonCell polygon) {
                    cellData.put(
                            "openingEdgeIndex",
                            polygon.getOpeningEdgeIndex()
                    );
                }

                cellList.add(cellData);
            }

            data.put("cells", cellList);

            // WRITE FILE

            Files.writeString(
                    file.toPath(),
                    gson.toJson(data),
                    StandardCharsets.UTF_8
            );

            // UPDATE DOCUMENT FILE METADATA

            document.markSaved(file.toPath());

            refreshDocumentTabs.run();

            new Alert(
                    Alert.AlertType.INFORMATION,
                    "Labyrinth successfully saved!",
                    ButtonType.OK
            ).show();

        } catch (Exception ex) {

            Alert alert = new Alert(
                    Alert.AlertType.ERROR,
                    "Failed to save labyrinth file: " + ex.getMessage(),
                    ButtonType.OK
            );

            alert.showAndWait();
        }
    }

    // LOAD LABYRINTH

    private void loadLabyrinthFile() {

        /*
         * Keep the current document as a source of fallback metadata.
         *
         * When no tab is open, a temporary document supplies defaults
         * until the file is validated and the real document is created.
         */
        MazeDocument document = getActiveDocument();

        if (document == null) {
            document = new MazeDocument();
        }

        // FILE CHOOSER

        FileChooser fileChooser = new FileChooser();

        fileChooser.setTitle("Load Labyrinth File");

        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(
                        "Labyrinth Files (*.maze)",
                        "*.maze"
                )
        );

        File file = fileChooser.showOpenDialog(
                dependencies.owner()
        );

        if (file == null) {
            return;
        }

        try {

            // READ JSON

            String json = Files.readString(
                    file.toPath(),
                    StandardCharsets.UTF_8
            );

            com.google.gson.Gson gson = new com.google.gson.Gson();

            Map<?, ?> data = gson.fromJson(json, Map.class);

            // VALIDATE FILE STRUCTURE

            if (data == null
                    || !data.containsKey("cols")
                    || !data.containsKey("rows")
                    || !data.containsKey("topology")) {

                throw new IllegalArgumentException(
                        "Invalid or corrupt .maze file structure."
                );
            }

            int formatVersion =
                    data.get("formatVersion") instanceof Number version
                            ? version.intValue()
                            : 1;

            if (formatVersion < 1
                    || formatVersion > CURRENT_FORMAT_VERSION) {

                throw new IllegalArgumentException(
                        "Unsupported .maze format version: "
                                + formatVersion
                );
            }

            // READ DIMENSIONS AND TOPOLOGY

            int cols = requirePositiveInteger(
                    data.get("cols"),
                    "Maze columns"
            );

            int rows = requirePositiveInteger(
                    data.get("rows"),
                    "Maze rows"
            );

            TopologyType topology = TopologyType.valueOf(
                    String.valueOf(data.get("topology"))
            );

            // READ DOCUMENT METADATA

            Object savedSeed = data.get("seed");

            long loadedSeed;

            if (savedSeed instanceof String seedText) {
                try {
                    loadedSeed = Long.parseLong(seedText);
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException(
                            "Invalid saved seed: " + seedText,
                            ex
                    );
                }
            } else if (savedSeed instanceof Number seedNumber) {
                // Backward compatibility with older files that stored seeds as numbers.
                loadedSeed = seedNumber.longValue();
            } else if (savedSeed == null) {
                // Backward compatibility with files that do not contain a seed.
                loadedSeed = document.getSeed();
            } else {
                throw new IllegalArgumentException(
                        "Invalid seed value in .maze file."
                );
            }

            boolean loadedFogEnabled =
                    data.get("fogOfWarEnabled") instanceof Boolean fog
                            ? fog
                            : document.isFogOfWarEnabled();

            int loadedFogRadius =
                    data.get("fogRadius") instanceof Number radius
                            ? radius.intValue()
                            : document.getFogRadius();

            if (loadedFogRadius < 1) {
                throw new IllegalArgumentException(
                        "Saved fog radius must be positive."
                );
            }

            MazeGenerationSettings loadedSettings =
                    readGenerationSettings(
                            data,
                            topology,
                            cols,
                            rows
                    );

            // CREATE CORRECT GRID

            MazeGrid loadedGrid = switch (topology) {

                case HEXAGONAL, TRIANGULAR ->
                        new MazeGrid(cols, cols, topology);

                case RECTANGULAR, CIRCULAR ->
                        new MazeGrid(cols, rows, topology);
            };

            // RESTORE CELLS AND NEIGHBOURS

            if (!(data.get("cells") instanceof List<?> cellList)
                    || cellList.isEmpty()) {

                throw new IllegalArgumentException(
                        "The .maze file contains no cells."
                );
            }

            List<Cell> loadedCells = loadedGrid.getAllCells();

            if (cellList.size() != loadedCells.size()) {
                throw new IllegalArgumentException(
                        "Saved cell count does not match the generated grid."
                );
            }

            boolean[] restoredCellIds =
                    new boolean[loadedCells.size()];

            for (int recordIndex = 0;
                 recordIndex < cellList.size();
                 recordIndex++) {

                if (!(cellList.get(recordIndex) instanceof Map<?, ?> cellData)) {
                    throw new IllegalArgumentException(
                            "Invalid cell data at index " + recordIndex
                    );
                }

                // Version 2 and later use explicit IDs.

                int cellId =
                        cellData.get("id") instanceof Number id
                                ? id.intValue()
                                : recordIndex;

                if (cellId < 0 || cellId >= loadedCells.size()) {
                    throw new IllegalArgumentException(
                            "Invalid cell ID: " + cellId
                    );
                }

                if (restoredCellIds[cellId]) {
                    throw new IllegalArgumentException(
                            "Duplicate cell ID: " + cellId
                    );
                }

                restoredCellIds[cellId] = true;

                Cell cell = loadedCells.get(cellId);

                // RESTORE CELL STATE

                cell.discovered = Boolean.TRUE.equals(
                        cellData.get("discovered")
                );

                cell.isEntrance = Boolean.TRUE.equals(
                        cellData.get("isEntrance")
                );

                cell.isExit = Boolean.TRUE.equals(
                        cellData.get("isExit")
                );

                // RESTORE CONNECTIONS USING STABLE IDS

                Map<?, ?> savedNeighborsById =
                        cellData.get("neighborsById") instanceof Map<?, ?> neighbors
                                ? neighbors
                                : null;

                if (savedNeighborsById != null) {

                    for (Map.Entry<?, ?> entry :
                            savedNeighborsById.entrySet()) {

                        if (!Boolean.TRUE.equals(entry.getValue())) {
                            continue;
                        }

                        int neighborId;

                        try {
                            neighborId = Integer.parseInt(
                                    String.valueOf(entry.getKey())
                            );
                        } catch (NumberFormatException ex) {
                            throw new IllegalArgumentException(
                                    "Invalid neighbor ID: " + entry.getKey(),
                                    ex
                            );
                        }

                        if (neighborId < 0
                                || neighborId >= loadedCells.size()) {

                            throw new IllegalArgumentException(
                                    "Invalid neighbor ID: " + neighborId
                            );
                        }

                        Cell neighbor = loadedCells.get(neighborId);

                        loadedGrid.removeWalls(cell, neighbor);
                    }

                } else {

                    // FALLBACK FOR OLDER COORDINATE-BASED FILES

                    Map<?, ?> savedNeighbors =
                            cellData.get("neighbors") instanceof Map<?, ?> neighbors
                                    ? neighbors
                                    : null;

                    if (savedNeighbors != null) {

                        for (Map.Entry<?, ?> entry :
                                savedNeighbors.entrySet()) {

                            if (!Boolean.TRUE.equals(entry.getValue())) {
                                continue;
                            }

                            String coordinateKey =
                                    String.valueOf(entry.getKey());

                            Cell neighbor = resolveLegacyNeighbor(
                                    cell,
                                    coordinateKey,
                                    loadedCells
                            );

                            if (neighbor != null) {

                                loadedGrid.removeWalls(cell, neighbor);

                            } else {

                                System.err.println(
                                        "Could not safely resolve legacy neighbor: "
                                                + coordinateKey
                                );
                            }
                        }
                    }
                }

                // RESTORE EXACT RECTANGULAR WALL STATES

                if (cellData.get("walls") instanceof List<?> savedWalls
                        && cell.walls != null) {

                    if (savedWalls.size() != cell.walls.length) {
                        throw new IllegalArgumentException(
                                "Invalid wall data for cell " + cellId
                        );
                    }

                    for (int i = 0; i < cell.walls.length; i++) {

                        Object wallValue = savedWalls.get(i);

                        if (!(wallValue instanceof Boolean wall)) {
                            throw new IllegalArgumentException(
                                    "Invalid wall value for cell " + cellId
                            );
                        }

                        cell.walls[i] = wall;
                    }
                }

                // RESTORE POLYGON ENTRANCE / EXIT OPENING

                if (cell instanceof PolygonCell polygon
                        && cellData.get("openingEdgeIndex") instanceof Number edgeIndex) {

                    polygon.setOpeningEdgeIndex(
                            edgeIndex.intValue()
                    );
                }
            }

            // ENSURE EVERY CELL WAS RESTORED

            for (int cellId = 0;
                 cellId < restoredCellIds.length;
                 cellId++) {

                if (!restoredCellIds[cellId]) {
                    throw new IllegalArgumentException(
                            "Missing cell ID: " + cellId
                    );
                }
            }

            // RESTORE LEGACY EXTERIOR OPENINGS

            if (formatVersion < 2) {

                Cell entrance = loadedGrid.getEntranceCell();
                Cell exit = loadedGrid.getExitCell();

                if (entrance != null
                        && exit != null
                        && entrance != exit) {

                    loadedGrid.createCustomOpenings(
                            entrance,
                            exit
                    );
                }
            }

            /*
             * The file has now passed validation.
             *
             * Create a separate document instead of replacing the
             * document that was previously active.
             */
            dependencies.beforeDocumentReplacement().run();

            document = createDocumentForOpen.get();

            if (document == null) {
                throw new IllegalStateException(
                        "Could not create a document for the opened maze."
                );
            }

            // UPDATE NEW DOCUMENT

            document.setGrid(loadedGrid);

            document.setSeed(loadedSeed);

            document.setGenerationSettings(loadedSettings);

            document.setFogOfWarEnabled(loadedFogEnabled);

            document.setFogRadius(loadedFogRadius);

            // SELECT RENDERER AND APPLY GEOMETRY

            MazeCanvas canvas = dependencies.mazeCanvas();

            switch (topology) {

                case RECTANGULAR -> {

                    canvas.setRenderer(new RectangularRenderer());

                    double cellSize = CANVAS_SIZE
                            / Math.max(cols, rows);

                    double renderWidth = cols * cellSize;
                    double renderHeight = rows * cellSize;

                    canvas.resizeCanvas(
                            renderWidth,
                            renderHeight
                    );

                    double cellWidth = renderWidth / cols;
                    double cellHeight = renderHeight / rows;

                    for (Cell cell : loadedGrid.getAllCells()) {

                        cell.screenX =
                                (cell.x + 0.5) * cellWidth;

                        cell.screenY =
                                (cell.y + 0.5) * cellHeight;
                    }
                }

                case CIRCULAR -> {

                    canvas.setRenderer(new CircularRenderer());

                    canvas.resizeCanvas(
                            CANVAS_SIZE,
                            CANVAS_SIZE
                    );

                    loadedGrid.layoutCircularGrid(
                            canvas.getWidth(),
                            canvas.getHeight(),
                            GEOMETRY_PADDING
                    );
                }

                case HEXAGONAL -> {

                    canvas.setRenderer(new HexagonalRenderer());

                    canvas.resizeCanvas(
                            CANVAS_SIZE,
                            CANVAS_SIZE
                    );

                    loadedGrid.layoutHexagonalGrid(
                            canvas.getWidth(),
                            canvas.getHeight(),
                            GEOMETRY_PADDING
                    );
                }

                case TRIANGULAR -> {

                    canvas.setRenderer(new TriangularRenderer());

                    canvas.resizeCanvas(
                            CANVAS_SIZE,
                            CANVAS_SIZE
                    );

                    loadedGrid.layoutTriangularGrid(
                            canvas.getWidth(),
                            canvas.getHeight(),
                            GEOMETRY_PADDING
                    );
                }
            }

            // UPDATE CANVAS

            canvas.batchUpdate(() -> {

                canvas.setGrid(loadedGrid);

                canvas.setSolvedPath(null);

                canvas.setCurrentHead(null);

                canvas.setPlayerCell(null);

                canvas.clearPlayerScreenPosition();

                canvas.setFogOfWarActive(
                        loadedFogEnabled,
                        loadedFogRadius
                );
            });

            // SYNCHRONIZE UI CONTROLS

            synchronizeControls(
                    loadedSettings,
                    loadedSeed,
                    loadedFogEnabled,
                    loadedFogRadius
            );

            // UPDATE STATISTICS

            dependencies.updateStatistics().accept(-1);

            // RECORD SUCCESSFUL LOAD

            document.markSaved(file.toPath());

            refreshDocumentTabs.run();

            // SUCCESS

            new Alert(
                    Alert.AlertType.INFORMATION,
                    "Labyrinth loaded successfully!",
                    ButtonType.OK
            ).show();

        } catch (Exception ex) {

            Alert alert = new Alert(Alert.AlertType.ERROR);

            alert.setTitle("Load Error");

            alert.setHeaderText(
                    "Failed to load labyrinth file."
            );

            alert.setContentText(
                    "The file is corrupt or incompatible: "
                            + ex.getMessage()
                            + "\n\nFalling back to a default 20x20 maze."
            );

            alert.showAndWait();

            // FALLBACK DEFAULT GENERATION

            dependencies.shapeCombo().setValue(
                    TopologyType.RECTANGULAR
            );

            dependencies.fallbackGeneration().run();
        }
    }

    // GENERATION SETTINGS RESTORATION

    private static MazeGenerationSettings readGenerationSettings(
            Map<?, ?> data,
            TopologyType topology,
            int cols,
            int rows
    ) {

        if (!(data.get("generationSettings") instanceof Map<?, ?> savedSettings)) {

            // Legacy files did not store generation settings.

            return new MazeGenerationSettings(
                    topology,
                    cols,
                    topology == TopologyType.HEXAGONAL
                            || topology == TopologyType.TRIANGULAR
                            ? cols
                            : rows,
                    EntranceExitMode.LEFT_TO_RIGHT,
                    MazeGenerationSettings.DEFAULT_ALGORITHM,
                    0.5
            );
        }

        TopologyType savedTopology = TopologyType.valueOf(
                requiredString(
                        savedSettings.get("topology"),
                        "Generation topology"
                )
        );

        if (savedTopology != topology) {
            throw new IllegalArgumentException(
                    "Generation settings topology does not match the maze topology."
            );
        }

        int width = requirePositiveInteger(
                savedSettings.get("width"),
                "Generation width"
        );

        int height = requirePositiveInteger(
                savedSettings.get("height"),
                "Generation height"
        );

        EntranceExitMode entranceExitMode =
                EntranceExitMode.valueOf(
                        requiredString(
                                savedSettings.get("entranceExitMode"),
                                "Entrance/exit mode"
                        )
                );

        String algorithm = requiredString(
                savedSettings.get("algorithm"),
                "Generation algorithm"
        );

        if (!(savedSettings.get("complexityFactor") instanceof Number complexity)) {
            throw new IllegalArgumentException(
                    "Missing generation complexity factor."
            );
        }

        return new MazeGenerationSettings(
                savedTopology,
                width,
                height,
                entranceExitMode,
                algorithm,
                complexity.doubleValue()
        );
    }

    // UI SYNCHRONIZATION

    private void synchronizeControls(
            MazeGenerationSettings settings,
            long seed,
            boolean fogEnabled,
            int fogRadius
    ) {

        // TOPOLOGY

        dependencies.shapeCombo().setValue(
                settings.topology()
        );

        // ENTRANCE / EXIT MODE

        ComboBox<EntranceExitMode> modeCombo =
                dependencies.entranceExitModeCombo();

        if (modeCombo.getItems().contains(
                settings.entranceExitMode()
        )) {

            modeCombo.setValue(
                    settings.entranceExitMode()
            );

        } else {

            modeCombo.setValue(
                    EntranceExitMode.LEFT_TO_RIGHT
            );
        }

        // GENERATION ALGORITHM

        dependencies.algorithmCombo().setValue(
                settings.algorithm()
        );

        // DIMENSIONS

        dependencies.widthSlider().setValue(
                settings.width()
        );

        dependencies.heightSlider().setValue(
                settings.height()
        );

        // COMPLEXITY

        dependencies.complexitySlider().setValue(
                settings.complexityFactor() * 100.0
        );

        // SEED

        dependencies.seedTextField().setText(
                String.valueOf(seed)
        );

        // FOG OF WAR

        dependencies.fogOfWarToggle().setSelected(
                fogEnabled
        );

        dependencies.fogOfWarToggle().setText(
                fogEnabled
                        ? "Fog of War: ON"
                        : "Fog of War: OFF"
        );

        // FOG RADIUS

        dependencies.fogRadiusSlider().setMax(
                Math.max(
                        dependencies.fogRadiusSlider().getMax(),
                        fogRadius
                )
        );

        dependencies.fogRadiusSlider().setValue(
                fogRadius
        );
    }

    // VALIDATION HELPERS

    private static int requirePositiveInteger(
            Object value,
            String fieldName
    ) {

        if (!(value instanceof Number number)) {
            throw new IllegalArgumentException(
                    "Missing or invalid " + fieldName + "."
            );
        }

        int result = number.intValue();

        if (result < 1) {
            throw new IllegalArgumentException(
                    fieldName + " must be positive."
            );
        }

        return result;
    }

    private static String requiredString(
            Object value,
            String fieldName
    ) {

        if (!(value instanceof String text) || text.isBlank()) {
            throw new IllegalArgumentException(
                    "Missing or invalid " + fieldName + "."
            );
        }

        return text;
    }

    // LEGACY NEIGHBOUR RESOLUTION

    /**
     * Resolves neighbour references from older coordinate-based maze files.
     *
     * Uses the actual preconstructed maze adjacency to disambiguate cells
     * that share coordinates, such as triangular cells.
     *
     * Returns null if the reference is ambiguous or invalid.
     */
    private static Cell resolveLegacyNeighbor(
            Cell source,
            String coordinateKey,
            List<Cell> allCells
    ) {

        if (source == null
                || coordinateKey == null
                || allCells == null) {
            return null;
        }

        String[] coordinates = coordinateKey.split(",", 2);

        if (coordinates.length != 2) {
            return null;
        }

        try {

            int x = Integer.parseInt(coordinates[0].trim());
            int y = Integer.parseInt(coordinates[1].trim());

            Cell match = null;

            for (Cell candidate : allCells) {

                if (candidate == source
                        || candidate.x != x
                        || candidate.y != y) {
                    continue;
                }

                // Only consider actual topological neighbours.

                if (!source.getNeighbors().containsKey(candidate)) {
                    continue;
                }

                // More than one possible match is ambiguous.

                if (match != null) {
                    return null;
                }

                match = candidate;
            }

            return match;

        } catch (NumberFormatException ex) {
            return null;
        }
    }
}