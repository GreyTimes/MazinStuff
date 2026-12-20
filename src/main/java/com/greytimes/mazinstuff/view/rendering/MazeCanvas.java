package com.greytimes.mazinstuff.view.rendering;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;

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

    // --------------------------------------------------
    // BATCHED RENDERING
    // --------------------------------------------------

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

        draw();
    }

    private static double validDimension(double dimension) {

        if (!Double.isFinite(dimension)) {
            return 1.0;
        }

        return Math.max(1.0, dimension);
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

    // ZOOM

    public void zoomIn() {
        setZoom(getScaleX() * 1.15);
    }

    public void zoomOut() {
        setZoom(getScaleX() / 1.15);
    }

    public void fitToView() {
        setZoom(1.0);
    }

    private void setZoom(double factor) {
        double zoom = Math.max(0.25, Math.min(3.0, factor));
        setScaleX(zoom);
        setScaleY(zoom);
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

    public void resizeCanvas(double width, double height) {

        double newWidth = validDimension(width);
        double newHeight = validDimension(height);

        boolean changed =
                Double.compare(getWidth(), newWidth) != 0
                        || Double.compare(getHeight(), newHeight) != 0;

        if (!changed) {
            return;
        }

        // Changing Canvas dimensions clears its contents.
        // Only redraw after both dimensions have been updated.

        setWidth(newWidth);
        setHeight(newHeight);

        draw();
    }
}