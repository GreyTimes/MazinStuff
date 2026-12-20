package com.greytimes.mazinstuff.view.rendering;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.Cursor;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;

import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.configuration.MazeThemeConfig;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;

public class MazeCanvas extends Canvas {

    private static final Logger LOGGER =
            Logger.getLogger(MazeCanvas.class.getName());

    // VIEWPORT CONSTANTS

    private static final double MIN_ZOOM = 0.25;
    private static final double MAX_ZOOM = 3.0;
    private static final double ZOOM_STEP = 1.15;

    private static final double PAN_DRAG_THRESHOLD = 4.0;
    private static final double PAN_EPSILON = 1.0;

    // MAZE STATE

    private MazeGrid grid;

    private final ReadOnlyObjectWrapper<MazeGrid> gridObservable =
            new ReadOnlyObjectWrapper<>(this, "grid");

    private List<Cell> solvedPath;
    private Cell currentHead;
    private Cell playerCell;

    private boolean fogOfWarActive;
    private int fogRadius = 2;

    private boolean darkMode = true;

    private List<Cell> highlightedCells = Collections.emptyList();
    private Cell hoveredCell;

    private MazeThemeConfig themeConfig =
            new MazeThemeConfig(MazeThemeConfig.ThemePreset.DEFAULT_DARK);

    private MazeRenderer renderer = new RectangularRenderer();

    // VIEWPORT STATE

    /*
     * Zoom and pan are applied to the Canvas node.
     *
     * The renderer continues using the original maze coordinates.
     * Consequently, zooming and panning never modify cell geometry,
     * topology, passages, or stored document data.
     */

    // PAN INTERACTION STATE

    private boolean panCandidate = false;
    private boolean panning = false;
    private boolean suppressNextClick = false;

    private double panStartSceneX;
    private double panStartSceneY;

    private double lastPanSceneX;
    private double lastPanSceneY;

    // BATCHED RENDERING

    /*
     * Nested update batches are supported.
     *
     * Every draw() call inside a batch marks the canvas dirty.
     * The actual rendering happens once when the outermost
     * batch finishes.
     */

    private int updateDepth = 0;
    private boolean redrawPending = false;

    /**
     * Executes several canvas changes while postponing rendering
     * until all changes have completed.
     *
     * Can safely be nested.
     */
    public void batchUpdate(Runnable updates) {

        if (updates == null) {
            return;
        }

        updateDepth++;

        try {

            updates.run();

        } finally {

            updateDepth--;

            if (updateDepth == 0 && redrawPending) {

                redrawPending = false;
                renderNow();
            }
        }
    }

    // --------------------------------------------------
    // CONSTRUCTOR
    // --------------------------------------------------

    public MazeCanvas(double width, double height) {

        super(
                validDimension(width),
                validDimension(height)
        );

        renderer.setThemeConfig(themeConfig);
        renderer.setDarkMode(darkMode);

        initializeViewportInteraction();

        draw();
    }

    private static double validDimension(double dimension) {

        if (!Double.isFinite(dimension)) {
            return 1.0;
        }

        return Math.max(1.0, dimension);
    }

    // --------------------------------------------------
    // VIEWPORT INTERACTION
    // --------------------------------------------------

    /**
     * Installs mouse event filters for viewport panning.
     *
     * Event filters are used instead of replacing the Canvas
     * mouse handlers, so existing gameplay and custom-selection
     * handlers continue to work.
     *
     * Dragging with the primary mouse button pans the maze
     * whenever the current zoom makes the maze larger than
     * the available viewport.
     */
    private void initializeViewportInteraction() {

        addEventFilter(
                MouseEvent.MOUSE_PRESSED,
                this::handlePanPressed
        );

        addEventFilter(
                MouseEvent.MOUSE_DRAGGED,
                this::handlePanDragged
        );

        addEventFilter(
                MouseEvent.MOUSE_RELEASED,
                this::handlePanReleased
        );

        addEventFilter(
                MouseEvent.MOUSE_CLICKED,
                this::handlePanClick
        );

        addEventHandler(
                MouseEvent.MOUSE_ENTERED,
                event -> updatePanCursor()
        );

        addEventHandler(
                MouseEvent.MOUSE_EXITED,
                event -> {
                    if (!panning) {
                        setCursor(Cursor.DEFAULT);
                    }
                }
        );
    }

    // PAN START

    private void handlePanPressed(MouseEvent event) {

        /*
         * Clear a potential stale click-suppression flag.
         *
         * This matters when a drag ends without JavaFX producing
         * a subsequent MOUSE_CLICKED event.
         */
        suppressNextClick = false;

        panCandidate = false;
        panning = false;

        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }

        if (!canPan()) {
            return;
        }

        panCandidate = true;

        panStartSceneX = event.getSceneX();
        panStartSceneY = event.getSceneY();

        lastPanSceneX = panStartSceneX;
        lastPanSceneY = panStartSceneY;
    }

    // PAN MOVEMENT

    private void handlePanDragged(MouseEvent event) {

        if (!panCandidate || !event.isPrimaryButtonDown()) {
            return;
        }

        double currentSceneX = event.getSceneX();
        double currentSceneY = event.getSceneY();

        /*
         * A small movement should remain an ordinary click.
         *
         * This prevents normal maze interaction and custom
         * entrance/exit selection from being interpreted as pans.
         */
        if (!panning) {

            double totalDistance = Math.hypot(
                    currentSceneX - panStartSceneX,
                    currentSceneY - panStartSceneY
            );

            if (totalDistance < PAN_DRAG_THRESHOLD) {
                return;
            }

            panning = true;
            suppressNextClick = true;

            setCursor(Cursor.CLOSED_HAND);
        }

        double deltaX = currentSceneX - lastPanSceneX;
        double deltaY = currentSceneY - lastPanSceneY;

        lastPanSceneX = currentSceneX;
        lastPanSceneY = currentSceneY;

        panBy(deltaX, deltaY);

        /*
         * Prevent other drag handlers from interpreting the
         * movement as an interaction with the maze.
         */
        event.consume();
    }

    // PAN FINISH

    private void handlePanReleased(MouseEvent event) {

        if (panning) {
            event.consume();
        }

        panCandidate = false;
        panning = false;

        updatePanCursor();
    }

    // SUPPRESS CLICK AFTER A PAN

    private void handlePanClick(MouseEvent event) {

        if (!suppressNextClick) {
            return;
        }

        suppressNextClick = false;

        event.consume();
    }

    // PAN APPLICATION

    private void panBy(double deltaX, double deltaY) {

        if (!Double.isFinite(deltaX)
                || !Double.isFinite(deltaY)) {

            return;
        }

        setTranslateX(getTranslateX() + deltaX);
        setTranslateY(getTranslateY() + deltaY);

        constrainPan();
    }

    // --------------------------------------------------
    // VIEWPORT DIMENSIONS
    // --------------------------------------------------

    /**
     * Returns the width of the parent viewport.
     *
     * MazeCanvas is displayed inside the central workspace
     * StackPane, which clips content outside its bounds.
     */
    private double getViewportWidth() {

        if (getParent() == null) {
            return Math.max(1.0, getWidth());
        }

        return Math.max(
                1.0,
                getParent().getLayoutBounds().getWidth()
        );
    }

    /**
     * Returns the height of the parent viewport.
     */
    private double getViewportHeight() {

        if (getParent() == null) {
            return Math.max(1.0, getHeight());
        }

        return Math.max(
                1.0,
                getParent().getLayoutBounds().getHeight()
        );
    }

    // --------------------------------------------------
    // PAN LIMITS
    // --------------------------------------------------

    /**
     * Maximum horizontal displacement allowed before the
     * scaled canvas would expose empty space.
     *
     * The canvas is centered by its StackPane parent.
     */
    private double getMaximumPanX() {

        double scaledWidth = getWidth() * Math.abs(getScaleX());

        return Math.max(
                0.0,
                (scaledWidth - getViewportWidth()) / 2.0
        );
    }

    /**
     * Maximum vertical displacement allowed before the
     * scaled canvas would expose empty space.
     */
    private double getMaximumPanY() {

        double scaledHeight = getHeight() * Math.abs(getScaleY());

        return Math.max(
                0.0,
                (scaledHeight - getViewportHeight()) / 2.0
        );
    }

    /**
     * Returns whether at least one axis has enough overflow
     * to make panning useful.
     */
    private boolean canPan() {

        return getMaximumPanX() > PAN_EPSILON
                || getMaximumPanY() > PAN_EPSILON;
    }

    /**
     * Keeps the translated canvas within the viewport.
     *
     * Both axes are constrained independently. For example,
     * a wide rectangular maze can be panned horizontally
     * without permitting unnecessary vertical movement.
     */
    private void constrainPan() {

        double maxX = getMaximumPanX();
        double maxY = getMaximumPanY();

        setTranslateX(
                clamp(
                        getTranslateX(),
                        maxX
                )
        );

        setTranslateY(
                clamp(
                        getTranslateY(),
                        maxY
                )
        );
    }

    private static double clamp(double value, double limit) {

        return Math.max(
                -limit,
                Math.min(limit, value)
        );
    }

    // PAN CURSOR

    private void updatePanCursor() {

        if (panning) {
            setCursor(Cursor.CLOSED_HAND);
            return;
        }

        setCursor(
                canPan()
                        ? Cursor.OPEN_HAND
                        : Cursor.DEFAULT
        );
    }

    // --------------------------------------------------
    // ZOOM
    // --------------------------------------------------

    /**
     * Increases the viewport zoom.
     */
    public void zoomIn() {

        setZoom(getScaleX() * ZOOM_STEP);
    }

    /**
     * Decreases the viewport zoom.
     */
    public void zoomOut() {

        setZoom(getScaleX() / ZOOM_STEP);
    }

    /**
     * Returns the maze to its original fitted viewport.
     *
     * The base canvas dimensions are already calculated
     * to fit the available workspace while preserving
     * the topology's aspect ratio.
     */
    public void fitToView() {

        resetZoom();
    }

    /**
     * Resets both zoom and pan.
     */
    public void resetZoom() {

        setScaleX(1.0);
        setScaleY(1.0);

        setTranslateX(0.0);
        setTranslateY(0.0);

        updatePanCursor();
    }

    /**
     * Returns the current viewport zoom factor.
     */
    public double getZoomFactor() {

        return getScaleX();
    }

    /**
     * Applies a new viewport zoom factor.
     *
     * The Canvas rendering dimensions and maze geometry
     * remain unchanged.
     */
    private void setZoom(double factor) {

        if (!Double.isFinite(factor)) {
            return;
        }

        double zoom = Math.max(
                MIN_ZOOM,
                Math.min(MAX_ZOOM, factor)
        );

        setScaleX(zoom);
        setScaleY(zoom);

        /*
         * Keep the existing viewport position where possible.
         * If the new zoom is too small to support the previous
         * pan displacement, the displacement is reduced.
         */
        constrainPan();

        updatePanCursor();
    }

    // --------------------------------------------------
    // RENDERER
    // --------------------------------------------------

    public void setRenderer(MazeRenderer renderer) {

        if (renderer == null) {

            LOGGER.warning(
                    "Attempted to set a null renderer."
            );

            return;
        }

        if (this.renderer == renderer) {
            return;
        }

        this.renderer = renderer;

        renderer.setThemeConfig(themeConfig);
        renderer.setDarkMode(darkMode);
        renderer.setHighlightedCells(highlightedCells);
        renderer.setHoveredCell(hoveredCell);
        renderer.clearPlayerScreenPosition();

        draw();
    }

    public MazeRenderer getRenderer() {
        return renderer;
    }

    // --------------------------------------------------
    // THEME CONFIGURATION
    // --------------------------------------------------

    public void setThemeConfig(MazeThemeConfig config) {

        if (config == null) {

            LOGGER.warning(
                    "Attempted to set a null theme configuration."
            );

            return;
        }

        this.themeConfig = config;
        this.darkMode = config.isDarkMode();

        if (renderer != null) {

            renderer.setThemeConfig(config);
            renderer.setDarkMode(darkMode);
        }

        draw();
    }

    public MazeThemeConfig getThemeConfig() {
        return themeConfig;
    }

    public void setDarkMode(boolean darkMode) {

        this.darkMode = darkMode;

        if (themeConfig != null) {
            themeConfig.setDarkMode(darkMode);
        }

        if (renderer != null) {
            renderer.setDarkMode(darkMode);
        }

        draw();
    }

    public boolean isDarkMode() {
        return darkMode;
    }

    // --------------------------------------------------
    // GRID
    // --------------------------------------------------

    public void setGrid(MazeGrid grid) {

        this.grid = grid;
        gridObservable.set(grid);

        /*
         * A different grid starts with a clean viewport.
         *
         * This prevents a previously zoomed or panned maze
         * from leaving a newly opened document partially hidden.
         */
        resetZoom();

        // A new grid invalidates temporary interaction state.

        highlightedCells = Collections.emptyList();
        hoveredCell = null;

        if (renderer != null) {

            renderer.setHighlightedCells(highlightedCells);
            renderer.setHoveredCell(null);
            renderer.clearPlayerScreenPosition();
        }

        draw();
    }

    public MazeGrid getGrid() {
        return grid;
    }

    public ReadOnlyObjectProperty<MazeGrid> gridProperty() {
        return gridObservable.getReadOnlyProperty();
    }

    // --------------------------------------------------
    // SOLUTION PATH
    // --------------------------------------------------

    public void setSolvedPath(List<Cell> solvedPath) {

        this.solvedPath = solvedPath;

        draw();
    }

    public List<Cell> getSolvedPath() {
        return solvedPath;
    }

    // --------------------------------------------------
    // GENERATION HEAD
    // --------------------------------------------------

    public void setCurrentHead(Cell currentHead) {

        this.currentHead = currentHead;

        draw();
    }

    public Cell getCurrentHead() {
        return currentHead;
    }

    // --------------------------------------------------
    // PLAYER
    // --------------------------------------------------

    public void setPlayerCell(Cell playerCell) {

        this.playerCell = playerCell;

        draw();
    }

    public Cell getPlayerCell() {
        return playerCell;
    }

    // --------------------------------------------------
    // FOG OF WAR
    // --------------------------------------------------

    public void setFogOfWarActive(
            boolean active,
            int radius
    ) {

        this.fogOfWarActive = active;
        this.fogRadius = Math.max(1, radius);

        draw();
    }

    public boolean isFogOfWarActive() {
        return fogOfWarActive;
    }

    public int getFogRadius() {
        return fogRadius;
    }

    // --------------------------------------------------
    // INTERACTION
    // --------------------------------------------------

    public void setHighlightedCells(Collection<Cell> cells) {

        highlightedCells = cells == null
                ? Collections.emptyList()
                : new ArrayList<>(cells);

        if (renderer != null) {
            renderer.setHighlightedCells(highlightedCells);
        }

        draw();
    }

    public void setHoveredCell(Cell cell) {

        hoveredCell = cell;

        if (renderer != null) {
            renderer.setHoveredCell(cell);
        }

        draw();
    }

    public void setPlayerScreenPosition(double x, double y) {

        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            return;
        }

        if (renderer != null) {
            renderer.setPlayerScreenPosition(x, y);
        }

        draw();
    }

    public void clearPlayerScreenPosition() {

        if (renderer != null) {
            renderer.clearPlayerScreenPosition();
        }

        draw();
    }

    // --------------------------------------------------
    // MOUSE INTERACTION
    // --------------------------------------------------

    /**
     * Finds a maze cell using coordinates in the Canvas's
     * local coordinate system.
     *
     * JavaFX converts mouse event coordinates into the
     * transformed Canvas's local coordinate system before
     * delivering them to its mouse handlers.
     *
     * Therefore, existing handlers using event.getX()
     * and event.getY() continue to work after zooming
     * and panning.
     */
    public Cell findCellAt(double x, double y) {

        if (renderer == null || grid == null
                || !Double.isFinite(x) || !Double.isFinite(y)) {

            return null;
        }

        try {

            return renderer.findCellAt(
                    x,
                    y,
                    Math.max(1.0, getWidth()),
                    Math.max(1.0, getHeight()),
                    grid
            );

        } catch (Exception ex) {

            LOGGER.log(
                    Level.WARNING,
                    "Error finding cell at coordinates ("
                            + x + ", " + y + ")",
                    ex
            );

            return null;
        }
    }

    // --------------------------------------------------
    // DRAW REQUEST
    // --------------------------------------------------

    /**
     * Requests a redraw.
     *
     * During a batch update, the request is deferred.
     * Outside a batch, rendering happens immediately.
     */
    public void draw() {

        if (updateDepth > 0) {

            redrawPending = true;
            return;
        }

        renderNow();
    }

    // --------------------------------------------------
    // ACTUAL RENDERING
    // --------------------------------------------------

    private void renderNow() {

        try {

            GraphicsContext gc = getGraphicsContext2D();

            if (gc == null || renderer == null) {
                return;
            }

            double width = Math.max(1.0, getWidth());
            double height = Math.max(1.0, getHeight());

            renderer.render(
                    gc,
                    width,
                    height,
                    grid,
                    playerCell,
                    solvedPath,
                    currentHead,
                    fogOfWarActive,
                    fogRadius
            );

        } catch (Exception ex) {

            LOGGER.log(
                    Level.SEVERE,
                    "Unexpected rendering exception in MazeCanvas",
                    ex
            );
        }
    }

    // --------------------------------------------------
    // CANVAS RESIZING
    // --------------------------------------------------

    /**
     * Resizes the underlying rendering surface.
     *
     * The application determines the new dimensions from
     * the available central workspace and the maze topology.
     *
     * Existing zoom and pan are preserved where possible.
     * Pan is clamped again because the viewport may have changed.
     */
    public void resizeCanvas(double width, double height) {

        double newWidth = validDimension(width);
        double newHeight = validDimension(height);

        boolean changed =
                Double.compare(getWidth(), newWidth) != 0
                        || Double.compare(getHeight(), newHeight) != 0;

        if (changed) {

            /*
             * Changing Canvas dimensions clears its contents.
             * Update both dimensions before requesting a redraw.
             */

            setWidth(newWidth);
            setHeight(newHeight);
        }

        /*
         * This also runs when the Canvas dimensions remain unchanged.
         * The parent viewport could still have grown or shrunk,
         * changing the available panning range.
         */
        constrainPan();

        updatePanCursor();

        if (changed) {
            draw();
        }
    }
}