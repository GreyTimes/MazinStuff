package com.greytimes.mazinstuff.view.rendering;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.configuration.MazeThemeConfig;
import com.greytimes.mazinstuff.model.topology.TopologyType;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class RectangularRenderer implements MazeRenderer {

    private static final Color DARK_FOG = Color.web("#111111");
    private static final Color LIGHT_FOG = Color.web("#d0d0d0");

    private static final Color DARK_EXPLORED_DIM = Color.web("#2a2a2a");
    private static final Color LIGHT_EXPLORED_DIM = Color.web("#e0e0e0");

    private boolean darkMode = true;

    private MazeThemeConfig themeConfig =
            new MazeThemeConfig(MazeThemeConfig.ThemePreset.DEFAULT_DARK);

    // --------------------------------------------------
    // RENDERER SETTINGS
    // --------------------------------------------------

    @Override
    public void setDarkMode(boolean darkMode) {
        this.darkMode = darkMode;
        themeConfig.setDarkMode(darkMode);
    }

    @Override
    public void setThemeConfig(MazeThemeConfig config) {

        if (config != null) {
            this.themeConfig = config;
        }
    }

    // --------------------------------------------------
    // HIT TESTING
    // --------------------------------------------------

    @Override
    public Cell findCellAt(
            double x,
            double y,
            double width,
            double height,
            MazeGrid grid
    ) {

        if (grid == null
                || grid.getTopology() != TopologyType.RECTANGULAR
                || grid.cols <= 0
                || grid.rows <= 0
                || width <= 0
                || height <= 0
                || x < 0
                || y < 0
                || x >= width
                || y >= height) {

            return null;
        }

        double cellWidth = width / grid.cols;
        double cellHeight = height / grid.rows;

        int column = (int) (x / cellWidth);
        int row = (int) (y / cellHeight);

        return grid.getCell(column, row);
    }

    // --------------------------------------------------
    // MAIN RENDERING
    // --------------------------------------------------

    @Override
    public void render(
            GraphicsContext gc,
            double width,
            double height,
            MazeGrid grid,
            Cell playerCell,
            List<Cell> solvedPath,
            Cell currentHead,
            boolean fogOfWarActive,
            int fogRadius
    ) {

        // ----------------------------------------------
        // COLORS
        // ----------------------------------------------

        Color backgroundColor = themeConfig.getBackgroundColor();
        Color floorColor = themeConfig.getFloorColor();
        Color wallColor = themeConfig.getWallColor();

        Color pathColor = themeConfig.getPathColor();
        Color playerColor = themeConfig.getPlayerColor();
        Color headColor = themeConfig.getHeadColor();

        Color entranceColor = themeConfig.getEntranceColor();
        Color exitColor = themeConfig.getExitColor();

        Color fogColor = darkMode
                ? DARK_FOG
                : LIGHT_FOG;

        Color exploredDimColor = darkMode
                ? DARK_EXPLORED_DIM
                : LIGHT_EXPLORED_DIM;

        // ----------------------------------------------
        // CANVAS BACKGROUND
        // ----------------------------------------------

        gc.setGlobalAlpha(1.0);
        gc.setFill(backgroundColor);
        gc.fillRect(0, 0, width, height);

        if (grid == null
                || grid.getTopology() != TopologyType.RECTANGULAR
                || grid.cols <= 0
                || grid.rows <= 0) {

            return;
        }

        double cellWidth = width / grid.cols;
        double cellHeight = height / grid.rows;

        int effectiveFogRadius = Math.max(0, fogRadius);

        // ----------------------------------------------
        // SOLUTION CACHE FOR THIS RENDER
        // ----------------------------------------------

        Set<Cell> solution = solvedPath == null
                ? Collections.emptySet()
                : new HashSet<>(solvedPath);

        // ----------------------------------------------
        // CELL BACKGROUNDS
        // ----------------------------------------------

        for (int x = 0; x < grid.cols; x++) {

            double px = x * cellWidth;

            for (int y = 0; y < grid.rows; y++) {

                Cell cell = grid.cells[x][y];

                boolean visible =
                        !fogOfWarActive || cell.discovered;

                double py = y * cellHeight;

                // --------------------------------------
                // HIDDEN CELL
                // --------------------------------------

                if (!visible) {

                    gc.setFill(fogColor);

                    gc.fillRect(
                            px,
                            py,
                            cellWidth,
                            cellHeight
                    );

                    continue;
                }

                // --------------------------------------
                // NORMAL FLOOR
                // --------------------------------------

                gc.setFill(floorColor);

                gc.fillRect(
                        px,
                        py,
                        cellWidth,
                        cellHeight
                );

                // --------------------------------------
                // SOLUTION HIGHLIGHT
                // --------------------------------------

                if (solution.contains(cell)
                        && !cell.isEntrance
                        && !cell.isExit) {

                    gc.setFill(pathColor);

                    gc.fillRect(
                            px + cellWidth * 0.2,
                            py + cellHeight * 0.2,
                            cellWidth * 0.6,
                            cellHeight * 0.6
                    );
                }

                // --------------------------------------
                // EXPLORED BUT OUTSIDE PLAYER RADIUS
                // --------------------------------------

                if (fogOfWarActive
                        && !isInsidePlayerRadius(
                        cell,
                        playerCell,
                        effectiveFogRadius
                )) {

                    gc.setFill(exploredDimColor);

                    gc.fillRect(
                            px,
                            py,
                            cellWidth,
                            cellHeight
                    );
                }

                // --------------------------------------
                // ENTRANCE / EXIT
                // --------------------------------------

                if (cell.isEntrance) {

                    gc.setFill(entranceColor);

                    gc.fillRect(
                            px,
                            py,
                            cellWidth,
                            cellHeight
                    );

                } else if (cell.isExit) {

                    gc.setFill(exitColor);

                    gc.fillRect(
                            px,
                            py,
                            cellWidth,
                            cellHeight
                    );
                }
            }
        }

        // ----------------------------------------------
        // GENERATION HEAD
        // ----------------------------------------------

        if (currentHead != null) {

            gc.setFill(headColor);

            gc.fillRect(
                    currentHead.x * cellWidth + cellWidth * 0.1,
                    currentHead.y * cellHeight + cellHeight * 0.1,
                    cellWidth * 0.8,
                    cellHeight * 0.8
            );
        }

        // ----------------------------------------------
        // PLAYER
        // ----------------------------------------------

        if (playerCell != null) {

            gc.setFill(playerColor);

            gc.fillOval(
                    playerCell.x * cellWidth + cellWidth * 0.15,
                    playerCell.y * cellHeight + cellHeight * 0.15,
                    cellWidth * 0.7,
                    cellHeight * 0.7
            );
        }

        // ----------------------------------------------
        // WALLS
        // ----------------------------------------------

        drawWalls(
                gc,
                width,
                height,
                grid,
                cellWidth,
                cellHeight,
                wallColor,
                fogOfWarActive
        );

        // ----------------------------------------------
        // ENTRANCE / EXIT MARKERS
        // ----------------------------------------------

        drawEndpointMarkers(
                gc,
                grid,
                cellWidth,
                cellHeight,
                fogOfWarActive,
                entranceColor,
                exitColor
        );

        gc.setGlobalAlpha(1.0);
    }

    // --------------------------------------------------
    // FOG OF WAR
    // --------------------------------------------------

    private static boolean isInsidePlayerRadius(
            Cell cell,
            Cell playerCell,
            int fogRadius
    ) {

        if (playerCell == null) {
            return false;
        }

        int distance =
                Math.abs(cell.x - playerCell.x)
                        + Math.abs(cell.y - playerCell.y);

        return distance <= fogRadius;
    }

    // --------------------------------------------------
    // WALL RENDERING
    // --------------------------------------------------

    private void drawWalls(
            GraphicsContext gc,
            double width,
            double height,
            MazeGrid grid,
            double cellWidth,
            double cellHeight,
            Color wallColor,
            boolean fogOfWarActive
    ) {

        gc.setStroke(wallColor);

        double baseWallWidth = Math.max(
                1.5,
                Math.min(cellWidth, cellHeight) / 10.0
        );

        MazeRenderSupport.configureWallStroke(
                gc,
                themeConfig,
                baseWallWidth * themeConfig.getWallWidthMultiplier()
        );

        /*
         * Each internal wall is drawn only once.
         *
         * Horizontal:
         *     Draw the TOP wall of each cell.
         *
         * Vertical:
         *     Draw the LEFT wall of each cell.
         *
         * Outer boundaries:
         *     Draw the BOTTOM wall of the last row.
         *     Draw the RIGHT wall of the last column.
         */

        for (int x = 0; x < grid.cols; x++) {

            double px = x * cellWidth;

            for (int y = 0; y < grid.rows; y++) {

                Cell cell = grid.cells[x][y];

                double py = y * cellHeight;

                boolean cellDiscovered =
                        !fogOfWarActive || cell.discovered;

                // --------------------------------------
                // TOP WALL
                // --------------------------------------

                boolean topNeighborDiscovered =
                        fogOfWarActive
                                && y > 0
                                && grid.cells[x][y - 1].discovered;

                boolean canDrawTopWall =
                        !fogOfWarActive
                                || cellDiscovered
                                || topNeighborDiscovered;

                if (canDrawTopWall && cell.walls[0]) {

                    gc.strokeLine(
                            px,
                            py,
                            px + cellWidth,
                            py
                    );
                }

                // --------------------------------------
                // LEFT WALL
                // --------------------------------------

                boolean leftNeighborDiscovered =
                        fogOfWarActive
                                && x > 0
                                && grid.cells[x - 1][y].discovered;

                boolean canDrawLeftWall =
                        !fogOfWarActive
                                || cellDiscovered
                                || leftNeighborDiscovered;

                if (canDrawLeftWall && cell.walls[3]) {

                    gc.strokeLine(
                            px,
                            py,
                            px,
                            py + cellHeight
                    );
                }

                // --------------------------------------
                // RIGHT OUTER BOUNDARY
                // --------------------------------------

                if (x == grid.cols - 1
                        && cellDiscovered
                        && cell.walls[1]) {

                    gc.strokeLine(
                            px + cellWidth,
                            py,
                            px + cellWidth,
                            py + cellHeight
                    );
                }

                // --------------------------------------
                // BOTTOM OUTER BOUNDARY
                // --------------------------------------

                if (y == grid.rows - 1
                        && cellDiscovered
                        && cell.walls[2]) {

                    gc.strokeLine(
                            px,
                            py + cellHeight,
                            px + cellWidth,
                            py + cellHeight
                    );
                }
            }
        }
    }

    // --------------------------------------------------
    // ENTRANCE / EXIT MARKERS
    // --------------------------------------------------

    private static void drawEndpointMarkers(
            GraphicsContext gc,
            MazeGrid grid,
            double cellWidth,
            double cellHeight,
            boolean fogOfWarActive,
            Color entranceColor,
            Color exitColor
    ) {

        double markerDiameter = Math.max(
                6.0,
                Math.min(
                        13.0,
                        Math.min(cellWidth, cellHeight) * 0.58
                )
        );

        for (int x = 0; x < grid.cols; x++) {

            for (int y = 0; y < grid.rows; y++) {

                Cell cell = grid.cells[x][y];

                if (fogOfWarActive && !cell.discovered) {
                    continue;
                }

                double centerX = (cell.x + 0.5) * cellWidth;
                double centerY = (cell.y + 0.5) * cellHeight;

                if (cell.isEntrance) {

                    EndpointMarkerRenderer.draw(
                            gc,
                            centerX,
                            centerY,
                            markerDiameter,
                            entranceColor,
                            "S"
                    );

                } else if (cell.isExit) {

                    EndpointMarkerRenderer.draw(
                            gc,
                            centerX,
                            centerY,
                            markerDiameter,
                            exitColor,
                            "E"
                    );
                }
            }
        }
    }
}