package com.greytimes.mazinstuff.view.rendering;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.configuration.MazeThemeConfig;
import com.greytimes.mazinstuff.model.topology.PolygonCell;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

/**
 * Shared renderer for triangular and hexagonal mazes.
 *
 * Polygon geometry and adjacency are created by MazeGrid.
 *
 * Rendering reuses the topology's existing edge relationships
 * instead of rebuilding physical edge indexes every frame.
 */
public abstract class PolygonMazeRenderer implements MazeRenderer {

    private static final double INTERNAL_WALL_WIDTH = 1.65;
    private static final double EXTERIOR_WALL_WIDTH = 3.5;

    private boolean darkMode = true;

    private Set<Cell> highlightedCells = Collections.emptySet();

    private Cell hoveredCell;

    private Double playerScreenX;
    private Double playerScreenY;

    private MazeThemeConfig themeConfig =
            new MazeThemeConfig(MazeThemeConfig.ThemePreset.DEFAULT_DARK);

    /*
     * GRID CACHE
     *
     * Cell order is used to ensure that each shared internal
     * edge is rendered exactly once.
     */
    private MazeGrid cachedGrid;
    private int cachedGridCellCount = -1;

    private final IdentityHashMap<Cell, Integer> cellOrder =
            new IdentityHashMap<>();

    /*
     * GEOMETRY CACHE
     *
     * Coordinate arrays are reused between rendering passes.
     * They are refreshed only when PolygonCell geometry changes.
     */
    private final IdentityHashMap<PolygonCell, PolygonRenderData> geometryCache =
            new IdentityHashMap<>();

    /*
     * SOLUTION CACHE
     *
     * The solution is converted into a Set only when its contents change.
     */
    private List<Cell> cachedSolvedPath = Collections.emptyList();

    private Set<Cell> solutionCells = Collections.emptySet();

    // THEME

    @Override
    public void setDarkMode(boolean darkMode) {
        this.darkMode = darkMode;
    }

    @Override
    public void setThemeConfig(MazeThemeConfig config) {
        if (config != null) {
            this.themeConfig = config;
        }
    }

    // INTERACTION

    @Override
    public void setHighlightedCells(Collection<Cell> cells) {

        highlightedCells = cells == null
                ? Collections.emptySet()
                : new HashSet<>(cells);
    }

    @Override
    public void setHoveredCell(Cell cell) {
        hoveredCell = cell;
    }

    @Override
    public void setPlayerScreenPosition(double x, double y) {
        playerScreenX = x;
        playerScreenY = y;
    }

    @Override
    public void clearPlayerScreenPosition() {
        playerScreenX = null;
        playerScreenY = null;
    }

    // GRID CACHE MANAGEMENT

    /**
     * Rebuilds the grid-specific lookup only when a new grid is used
     * or its cell count changes.
     *
     * IdentityHashMap is intentional: Cell instances represent
     * individual graph nodes and are compared by identity.
     */
    private void ensureGridCache(MazeGrid grid) {

        int currentCellCount = grid.getCellCount();

        if (cachedGrid == grid
                && cachedGridCellCount == currentCellCount) {
            return;
        }

        cachedGrid = grid;
        cachedGridCellCount = currentCellCount;

        cellOrder.clear();
        geometryCache.clear();

        List<Cell> cells = grid.getAllCells();

        for (int i = 0; i < cells.size(); i++) {
            cellOrder.put(cells.get(i), i);
        }

        // A newly selected grid may have entirely different cells.
        cachedSolvedPath = Collections.emptyList();
        solutionCells = Collections.emptySet();
    }

    // GEOMETRY CACHE

    /**
     * Returns cached screen-space coordinates for a polygon.
     *
     * The cache refreshes automatically after applyLayout()
     * increments the polygon's geometry version.
     */
    private PolygonRenderData getGeometryData(PolygonCell polygon) {

        PolygonRenderData data = geometryCache.get(polygon);

        if (data == null) {
            data = new PolygonRenderData(polygon.getEdgeCount());
            geometryCache.put(polygon, data);
        }

        long currentVersion = polygon.getGeometryVersion();

        if (data.geometryVersion != currentVersion) {

            polygon.copyVerticesTo(
                    data.verticesX,
                    data.verticesY
            );

            double shortestEdge = Double.POSITIVE_INFINITY;

            for (int i = 0; i < data.verticesX.length; i++) {

                int next = (i + 1) % data.verticesX.length;

                double dx = data.verticesX[next] - data.verticesX[i];
                double dy = data.verticesY[next] - data.verticesY[i];

                double length = Math.hypot(dx, dy);

                shortestEdge = Math.min(shortestEdge, length);
            }

            data.shortestEdgeLength = shortestEdge;
            data.geometryVersion = currentVersion;
        }

        return data;
    }

    private static final class PolygonRenderData {

        private final double[] verticesX;
        private final double[] verticesY;

        private long geometryVersion = Long.MIN_VALUE;

        private double shortestEdgeLength;

        private PolygonRenderData(int edgeCount) {
            verticesX = new double[edgeCount];
            verticesY = new double[edgeCount];
        }
    }

    // SOLUTION CACHE

    private void updateSolutionCache(List<Cell> solvedPath) {

        List<Cell> currentPath = solvedPath == null
                ? Collections.emptyList()
                : solvedPath;

        // Avoid rebuilding the solution set when the path is unchanged.

        if (cachedSolvedPath.equals(currentPath)) {
            return;
        }

        cachedSolvedPath = new ArrayList<>(currentPath);

        solutionCells = cachedSolvedPath.isEmpty()
                ? Collections.emptySet()
                : new HashSet<>(cachedSolvedPath);
    }

    // MOUSE HIT TESTING

    @Override
    public Cell findCellAt(
            double x,
            double y,
            double width,
            double height,
            MazeGrid grid
    ) {
        if (grid == null || !grid.isPolygonal()) {
            return null;
        }

        List<Cell> allCells = grid.getAllCells();

        for (int i = allCells.size() - 1; i >= 0; i--) {

            Cell cell = allCells.get(i);

            if (cell instanceof PolygonCell polygon
                    && polygon.containsPoint(x, y)) {

                return cell;
            }
        }

        return null;
    }

    // RENDER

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

        // COLORS

        Color background = themeConfig.getBackgroundColor();
        Color floorColor = themeConfig.getFloorColor();

        Color wallColor = themeConfig.getWallColor();
        Color exteriorWallColor = wallColor;

        Color pathColor = themeConfig.getPathColor();
        Color playerColor = themeConfig.getPlayerColor();
        Color headColor = themeConfig.getHeadColor();

        Color entranceColor = themeConfig.getEntranceColor();
        Color exitColor = themeConfig.getExitColor();

        Color fogColor = darkMode
                ? Color.web("#111111")
                : Color.web("#d0d0d0");

        Color exploredDimColor = darkMode
                ? Color.web("#2a2a2a")
                : Color.web("#e0e0e0");

        Color reachableColor = darkMode
                ? Color.web("#155c66")
                : Color.web("#b6e8ec");

        Color hoverColor = darkMode
                ? Color.web("#946018")
                : Color.web("#ffe0a3");

        // CLEAR BACKGROUND

        gc.setGlobalAlpha(1.0);
        gc.setFill(background);
        gc.fillRect(0, 0, width, height);

        if (grid == null || !grid.isPolygonal()) {
            return;
        }

        // PREPARE CACHES

        ensureGridCache(grid);
        updateSolutionCache(solvedPath);

        List<Cell> allCells = grid.getAllCells();

        // FOG DISTANCES

        Map<Cell, Integer> distances = fogOfWarActive
                ? graphDistances(playerCell, Math.max(0, fogRadius))
                : Collections.emptyMap();

        // CELL BACKGROUNDS

        for (Cell cell : allCells) {

            if (!(cell instanceof PolygonCell polygon)) {
                continue;
            }

            boolean discovered = !fogOfWarActive || cell.discovered;

            Color fill;

            if (!discovered) {
                fill = fogColor;

            } else if (cell.isEntrance) {
                fill = entranceColor;

            } else if (cell.isExit) {
                fill = exitColor;

            } else if (cell == hoveredCell) {
                fill = hoverColor;

            } else if (highlightedCells.contains(cell)) {
                fill = reachableColor;

            } else if (solutionCells.contains(cell)) {
                fill = pathColor;

            } else {
                fill = floorColor;
            }

            PolygonRenderData geometry = getGeometryData(polygon);

            fillPolygon(gc, polygon, geometry, fill);

            // EXPLORED BUT OUTSIDE PLAYER RADIUS

            if (fogOfWarActive
                    && discovered
                    && distances.getOrDefault(
                    cell,
                    Integer.MAX_VALUE
            ) > fogRadius
                    && !cell.isEntrance
                    && !cell.isExit) {

                gc.setGlobalAlpha(0.78);

                fillPolygon(
                        gc,
                        polygon,
                        geometry,
                        exploredDimColor
                );

                gc.setGlobalAlpha(1.0);
            }
        }

        // DRAW INTERNAL WALLS
        //
        // Shared edge relationships are already stored in PolygonCell.
        // No physical edge map needs to be reconstructed.
        //
        // Cell ordering ensures each shared edge is drawn only once.

        gc.setStroke(wallColor);

        MazeRenderSupport.configureWallStroke(
                gc,
                themeConfig,
                INTERNAL_WALL_WIDTH
                        * themeConfig.getWallWidthMultiplier()
        );

        for (Cell rawCell : allCells) {

            if (!(rawCell instanceof PolygonCell polygon)) {
                continue;
            }

            Integer currentOrderObject = cellOrder.get(polygon);

            if (currentOrderObject == null) {
                continue;
            }

            int currentOrder = currentOrderObject;

            for (int edge = 0;
                 edge < polygon.getEdgeCount();
                 edge++) {

                Cell neighbor = polygon.getNeighborAcrossEdge(edge);

                // Exterior boundaries are handled separately.

                if (neighbor == null) {
                    continue;
                }

                Integer neighborOrder = cellOrder.get(neighbor);

                if (neighborOrder == null) {
                    continue;
                }

                // Draw each shared physical edge once.

                if (currentOrder >= neighborOrder) {
                    continue;
                }

                // Preserve previous Fog of War wall visibility.

                if (fogOfWarActive
                        && !polygon.discovered
                        && !neighbor.discovered) {
                    continue;
                }

                if (polygon.isPassageOpenTo(neighbor)) {
                    continue;
                }

                strokePolygonEdge(gc, polygon, edge);
            }
        }

        // DRAW EXTERIOR WALLS
        //
        // Exterior walls remain visible independently of Fog of War.
        // Openings are controlled by PolygonCell.openingEdgeIndex.

        gc.setStroke(exteriorWallColor);

        MazeRenderSupport.configureWallStroke(
                gc,
                themeConfig,
                EXTERIOR_WALL_WIDTH
                        * themeConfig.getWallWidthMultiplier()
        );

        for (Cell rawCell : allCells) {

            if (!(rawCell instanceof PolygonCell polygon)) {
                continue;
            }

            for (int edge = 0;
                 edge < polygon.getEdgeCount();
                 edge++) {

                if (!polygon.isBoundaryEdge(edge)) {
                    continue;
                }

                boolean isOpening =
                        polygon.getOpeningEdgeIndex() == edge
                                && (polygon.isEntrance || polygon.isExit);

                if (isOpening) {
                    continue;
                }

                strokePolygonEdge(gc, polygon, edge);
            }
        }

        // ENTRANCE / EXIT MARKERS

        for (Cell rawCell : allCells) {

            if (!(rawCell instanceof PolygonCell polygon)) {
                continue;
            }

            if (fogOfWarActive && !polygon.discovered) {
                continue;
            }

            PolygonRenderData geometry = getGeometryData(polygon);

            double markerDiameter = Math.max(
                    5.0,
                    Math.min(
                            12.0,
                            geometry.shortestEdgeLength * 0.48
                    )
            );

            if (polygon.isEntrance) {

                EndpointMarkerRenderer.draw(
                        gc,
                        polygon.getScreenX(),
                        polygon.getScreenY(),
                        markerDiameter,
                        entranceColor,
                        "S"
                );

            } else if (polygon.isExit) {

                EndpointMarkerRenderer.draw(
                        gc,
                        polygon.getScreenX(),
                        polygon.getScreenY(),
                        markerDiameter,
                        exitColor,
                        "E"
                );
            }
        }

        // GENERATION HEAD

        if (currentHead instanceof PolygonCell headCell
                && (!fogOfWarActive || currentHead.discovered)) {

            drawMarker(
                    gc,
                    headCell.getScreenX(),
                    headCell.getScreenY(),
                    headColor,
                    0.75
            );
        }

        // PLAYER

        if (playerCell instanceof PolygonCell polygon) {

            double x = playerScreenX == null
                    ? polygon.getScreenX()
                    : playerScreenX;

            double y = playerScreenY == null
                    ? polygon.getScreenY()
                    : playerScreenY;

            drawMarker(
                    gc,
                    x,
                    y,
                    playerColor,
                    1.0
            );
        }

        gc.setGlobalAlpha(1.0);
    }

    // DRAW ONE POLYGON EDGE

    private static void strokePolygonEdge(
            GraphicsContext gc,
            PolygonCell polygon,
            int edge
    ) {
        int next = (edge + 1) % polygon.getEdgeCount();

        gc.strokeLine(
                polygon.getVertexX(edge),
                polygon.getVertexY(edge),
                polygon.getVertexX(next),
                polygon.getVertexY(next)
        );
    }

    // FILL POLYGON USING CACHED COORDINATES

    private static void fillPolygon(
            GraphicsContext gc,
            PolygonCell polygon,
            PolygonRenderData geometry,
            Color color
    ) {
        gc.setFill(color);

        gc.fillPolygon(
                geometry.verticesX,
                geometry.verticesY,
                polygon.getEdgeCount()
        );
    }

    // PLAYER / GENERATION MARKER

    private static void drawMarker(
            GraphicsContext gc,
            double x,
            double y,
            Color color,
            double opacity
    ) {
        double radius = 6.0;

        gc.setGlobalAlpha(opacity);
        gc.setFill(color);

        gc.fillOval(
                x - radius,
                y - radius,
                radius * 2.0,
                radius * 2.0
        );

        gc.setGlobalAlpha(1.0);
    }

    // FOG OF WAR GRAPH DISTANCES

    /**
     * Preserves the existing behavior of calculating visibility
     * through topological adjacency, including closed passages.
     *
     * Iterating the neighbor map directly avoids creating a temporary
     * ArrayList for every visited cell.
     */
    private static Map<Cell, Integer> graphDistances(
            Cell start,
            int maximumDistance
    ) {

        Map<Cell, Integer> distances = new HashMap<>();

        if (start == null) {
            return distances;
        }

        Queue<Cell> queue = new ArrayDeque<>();

        queue.add(start);
        distances.put(start, 0);

        while (!queue.isEmpty()) {

            Cell current = queue.remove();

            int distance = distances.get(current);

            if (distance >= maximumDistance) {
                continue;
            }

            for (Cell neighbor : current.getNeighbors().keySet()) {

                if (neighbor != null
                        && !distances.containsKey(neighbor)) {

                    distances.put(
                            neighbor,
                            distance + 1
                    );

                    queue.add(neighbor);
                }
            }
        }

        return distances;
    }
}
