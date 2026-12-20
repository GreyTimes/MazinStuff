package com.greytimes.mazinstuff.view.rendering;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.topology.PolarCell;
import com.greytimes.mazinstuff.model.configuration.MazeThemeConfig;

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

public class CircularRenderer implements MazeRenderer {

    private static final double PADDING = 18.0;
    private static final double START_ANGLE = -Math.PI / 2.0;
    private static final double TWO_PI = Math.PI * 2.0;

    private boolean darkMode = true;

    private Set<Cell> highlightedCells = Collections.emptySet();

    private Cell hoveredCell;

    private Double playerScreenX;
    private Double playerScreenY;

    private MazeThemeConfig themeConfig =
            new MazeThemeConfig(MazeThemeConfig.ThemePreset.DEFAULT_DARK);

    // --------------------------------------------------
    // GEOMETRY CACHE
    // --------------------------------------------------

    /*
     * Geometry is expensive to calculate but does not normally
     * change between frames.
     *
     * The cache is rebuilt when:
     * - A different grid is supplied.
     * - The canvas dimensions change.
     * - A PolarCell's geometric properties change.
     */

    private MazeGrid cachedGrid;

    private double cachedWidth = Double.NaN;
    private double cachedHeight = Double.NaN;

    private double cachedScale;

    private List<PolarCell> cachedPolarCells = Collections.emptyList();

    private final Map<PolarCell, PolarRenderData> geometryCache =
            new IdentityHashMap<>();

    // --------------------------------------------------
    // CACHED GEOMETRY DATA
    // --------------------------------------------------

    private static final class PolarRenderData {

        private final PolarCell cell;

        private final boolean core;

        private final double innerRadius;
        private final double outerRadius;

        private final double startAngle;
        private final double endAngle;

        private final int ringIndex;
        private final int sectorIndex;
        private final int sectorsInRing;

        // Cached cell-fill polygon.

        private final double[] fillX;
        private final double[] fillY;
        private final int fillPointCount;

        // Cached core circle.

        private final double coreX;
        private final double coreY;
        private final double coreDiameter;

        // Cached radial wall coordinates.

        private final double radialX1;
        private final double radialY1;
        private final double radialX2;
        private final double radialY2;

        // The neighbour immediately preceding this sector.

        private final PolarCell previousSectorNeighbor;

        // Cached outer wall arcs.

        private final List<OuterArc> outerArcs;

        // Used for cells in the outermost ring.

        private final ArcGeometry outermostArc;

        private PolarRenderData(
                PolarCell cell,
                double centerX,
                double centerY,
                double scale,
                int lastRing
        ) {

            this.cell = cell;

            this.core = cell.isCore();

            this.innerRadius = cell.getInnerRadius();
            this.outerRadius = cell.getOuterRadius();

            this.startAngle = cell.getStartAngle();
            this.endAngle = cell.getEndAngle();

            this.ringIndex = cell.getRingIndex();
            this.sectorIndex = cell.getSectorIndex();
            this.sectorsInRing = cell.getSectorsInRing();

            // ------------------------------------------
            // CACHE FILL GEOMETRY
            // ------------------------------------------

            if (core) {

                fillX = null;
                fillY = null;
                fillPointCount = 0;

                double radius = outerRadius * scale;

                coreX = centerX - radius;
                coreY = centerY - radius;
                coreDiameter = radius * 2.0;

            } else {

                coreX = 0.0;
                coreY = 0.0;
                coreDiameter = 0.0;

                int samples = Math.max(
                        3,
                        Math.min(
                                48,
                                (int) Math.ceil(
                                        (endAngle - startAngle)
                                                * outerRadius
                                                * scale / 5.0
                                )
                        )
                );

                fillPointCount = (samples + 1) * 2;

                fillX = new double[fillPointCount];
                fillY = new double[fillPointCount];

                int index = 0;

                // Outer arc.

                for (int i = 0; i <= samples; i++) {

                    double angle = startAngle
                            + (endAngle - startAngle) * i / samples;

                    fillX[index] = centerX
                            + Math.cos(angle) * outerRadius * scale;

                    fillY[index] = centerY
                            + Math.sin(angle) * outerRadius * scale;

                    index++;
                }

                // Inner arc, in reverse order.

                for (int i = samples; i >= 0; i--) {

                    double angle = startAngle
                            + (endAngle - startAngle) * i / samples;

                    fillX[index] = centerX
                            + Math.cos(angle) * innerRadius * scale;

                    fillY[index] = centerY
                            + Math.sin(angle) * innerRadius * scale;

                    index++;
                }
            }

            // ------------------------------------------
            // CACHE RADIAL WALL COORDINATES
            // ------------------------------------------

            double cos = Math.cos(startAngle);
            double sin = Math.sin(startAngle);

            radialX1 = centerX + cos * innerRadius * scale;
            radialY1 = centerY + sin * innerRadius * scale;

            radialX2 = centerX + cos * outerRadius * scale;
            radialY2 = centerY + sin * outerRadius * scale;

            // ------------------------------------------
            // FIND PREVIOUS SECTOR NEIGHBOUR
            // ------------------------------------------

            int previousSector =
                    (sectorIndex - 1 + sectorsInRing) % sectorsInRing;

            PolarCell previous = null;

            for (Cell neighbor : cell.getNeighbors().keySet()) {

                if (neighbor instanceof PolarCell polar
                        && polar.getRingIndex() == ringIndex
                        && polar.getSectorIndex() == previousSector) {

                    previous = polar;
                    break;
                }
            }

            previousSectorNeighbor = previous;

            // ------------------------------------------
            // CACHE OUTER WALL ARCS
            // ------------------------------------------

            if (ringIndex == lastRing) {

                // The outermost ring has no outer-ring neighbours.
                // Its arc is drawn unless this cell is an endpoint.

                outermostArc = buildArc(
                        centerX,
                        centerY,
                        outerRadius * scale,
                        startAngle,
                        endAngle
                );

                outerArcs = Collections.emptyList();

            } else {

                outermostArc = null;

                List<OuterArc> arcs = new ArrayList<>();

                for (Cell neighbor : cell.getNeighbors().keySet()) {

                    if (!(neighbor instanceof PolarCell outer)
                            || outer.getRingIndex() != ringIndex + 1) {

                        continue;
                    }

                    double overlapStart = Math.max(
                            startAngle,
                            outer.getStartAngle()
                    );

                    double overlapEnd = Math.min(
                            endAngle,
                            outer.getEndAngle()
                    );

                    if (overlapEnd - overlapStart <= 1.0e-10) {
                        continue;
                    }

                    ArcGeometry arc = buildArc(
                            centerX,
                            centerY,
                            outerRadius * scale,
                            overlapStart,
                            overlapEnd
                    );

                    arcs.add(new OuterArc(outer, arc));
                }

                outerArcs = List.copyOf(arcs);
            }
        }

        /*
         * Checks whether the cell's geometry still matches
         * the geometry stored in this cache entry.
         */

        private boolean matches(PolarCell other) {

            return cell == other
                    && core == other.isCore()
                    && Double.compare(innerRadius, other.getInnerRadius()) == 0
                    && Double.compare(outerRadius, other.getOuterRadius()) == 0
                    && Double.compare(startAngle, other.getStartAngle()) == 0
                    && Double.compare(endAngle, other.getEndAngle()) == 0
                    && ringIndex == other.getRingIndex()
                    && sectorIndex == other.getSectorIndex()
                    && sectorsInRing == other.getSectorsInRing();
        }
    }

    private static final class OuterArc {

        private final PolarCell neighbor;
        private final ArcGeometry geometry;

        private OuterArc(
                PolarCell neighbor,
                ArcGeometry geometry
        ) {
            this.neighbor = neighbor;
            this.geometry = geometry;
        }
    }

    private static final class ArcGeometry {

        private final double[] x;
        private final double[] y;

        private final int pointCount;

        private ArcGeometry(
                double[] x,
                double[] y
        ) {
            this.x = x;
            this.y = y;
            this.pointCount = x.length;
        }
    }

    // --------------------------------------------------
    // CACHE MANAGEMENT
    // --------------------------------------------------

    private boolean ensureGeometryCache(
            MazeGrid grid,
            double width,
            double height
    ) {

        if (grid == null || !grid.isCircular()) {
            return false;
        }

        double centerX = width / 2.0;
        double centerY = height / 2.0;

        double scale = Math.max(
                1.0,
                Math.min(width, height) / 2.0 - PADDING
        );

        boolean rebuild =
                grid != cachedGrid
                        || Double.compare(width, cachedWidth) != 0
                        || Double.compare(height, cachedHeight) != 0;

        // Check whether any cell geometry has changed.

        if (!rebuild) {

            for (PolarCell polar : cachedPolarCells) {

                PolarRenderData cached = geometryCache.get(polar);

                if (cached == null || !cached.matches(polar)) {
                    rebuild = true;
                    break;
                }
            }
        }

        if (!rebuild) {
            return true;
        }

        // ----------------------------------------------
        // REBUILD CACHE
        // ----------------------------------------------

        geometryCache.clear();

        List<PolarCell> polarCells = new ArrayList<>();

        int lastRing = grid.getPolarRingCount();

        for (Cell cell : grid.getAllCells()) {

            if (!(cell instanceof PolarCell polar)) {
                continue;
            }

            PolarRenderData renderData = new PolarRenderData(
                    polar,
                    centerX,
                    centerY,
                    scale,
                    lastRing
            );

            geometryCache.put(polar, renderData);
            polarCells.add(polar);
        }

        cachedPolarCells = List.copyOf(polarCells);

        cachedGrid = grid;
        cachedWidth = width;
        cachedHeight = height;
        cachedScale = scale;

        return true;
    }

    private static ArcGeometry buildArc(
            double centerX,
            double centerY,
            double radius,
            double startAngle,
            double endAngle
    ) {

        int samples = Math.max(
                2,
                Math.min(
                        64,
                        (int) Math.ceil(
                                Math.abs(endAngle - startAngle)
                                        * radius / 4.0
                        )
                )
        );

        double[] xs = new double[samples + 1];
        double[] ys = new double[samples + 1];

        for (int i = 0; i <= samples; i++) {

            double angle = startAngle
                    + (endAngle - startAngle) * i / samples;

            xs[i] = centerX + Math.cos(angle) * radius;
            ys[i] = centerY + Math.sin(angle) * radius;
        }

        return new ArcGeometry(xs, ys);
    }

    // --------------------------------------------------
    // RENDERER SETTINGS
    // --------------------------------------------------

    @Override
    public void setDarkMode(boolean darkMode) {
        this.darkMode = darkMode;
    }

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
    public void setThemeConfig(MazeThemeConfig config) {

        if (config != null) {
            this.themeConfig = config;
        }
    }

    @Override
    public void clearPlayerScreenPosition() {
        playerScreenX = null;
        playerScreenY = null;
    }

    // --------------------------------------------------
    // HIT TESTING
    // --------------------------------------------------

    /**
     * Converts a mouse position into a polar maze cell.
     */
    @Override
    public Cell findCellAt(
            double x,
            double y,
            double width,
            double height,
            MazeGrid grid
    ) {

        if (!ensureGeometryCache(grid, width, height)) {
            return null;
        }

        double centerX = width / 2.0;
        double centerY = height / 2.0;

        double dx = x - centerX;
        double dy = y - centerY;

        double radius = Math.hypot(dx, dy) / cachedScale;

        if (radius > 1.0 + 1.0e-9) {
            return null;
        }

        double angle = Math.atan2(dy, dx);

        angle = START_ANGLE
                + positiveModulo(angle - START_ANGLE, TWO_PI);

        for (PolarCell polar : cachedPolarCells) {

            if (radius < polar.getInnerRadius() - 1.0e-9
                    || radius > polar.getOuterRadius() + 1.0e-9) {

                continue;
            }

            if (polar.isCore()) {
                return polar;
            }

            if (angle >= polar.getStartAngle() - 1.0e-9
                    && angle <= polar.getEndAngle() + 1.0e-9) {

                return polar;
            }
        }

        return null;
    }

    private static double positiveModulo(
            double value,
            double modulus
    ) {

        double result = value % modulus;

        return result < 0.0
                ? result + modulus
                : result;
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
            java.util.List<Cell> solvedPath,
            Cell currentHead,
            boolean fogOfWarActive,
            int fogRadius
    ) {

        Color background = themeConfig.getBackgroundColor();
        Color floor = themeConfig.getFloorColor();

        Color wall = themeConfig.getWallColor();
        Color path = themeConfig.getPathColor();
        Color player = themeConfig.getPlayerColor();
        Color head = themeConfig.getHeadColor();

        Color entrance = themeConfig.getEntranceColor();
        Color exit = themeConfig.getExitColor();

        Color fog = darkMode
                ? Color.web("#111111")
                : Color.web("#d0d0d0");

        Color exploredDim = darkMode
                ? Color.web("#2a2a2a")
                : Color.web("#e0e0e0");

        Color reachableFill = darkMode
                ? Color.web("#155c66")
                : Color.web("#b6e8ec");

        Color hoverFill = darkMode
                ? Color.web("#946018")
                : Color.web("#ffe0a3");

        gc.setGlobalAlpha(1.0);
        gc.setFill(background);
        gc.fillRect(0, 0, width, height);

        if (!ensureGeometryCache(grid, width, height)) {
            return;
        }

        double centerX = width / 2.0;
        double centerY = height / 2.0;

        double scale = cachedScale;

        int radius = Math.max(0, fogRadius);

        Map<Cell, Integer> playerDistances = fogOfWarActive
                ? graphDistances(playerCell, radius)
                : Collections.emptyMap();

        Set<Cell> solution = solvedPath == null
                ? Collections.emptySet()
                : new HashSet<>(solvedPath);

        // ----------------------------------------------
        // CELL BACKGROUNDS
        // ----------------------------------------------

        for (PolarCell polar : cachedPolarCells) {

            Cell cell = polar;

            boolean discovered = !fogOfWarActive || cell.discovered;

            Color fill;

            if (!discovered) {

                fill = fog;

            } else if (cell.isEntrance) {

                fill = entrance;

            } else if (cell.isExit) {

                fill = exit;

            } else if (cell == hoveredCell) {

                fill = hoverFill;

            } else if (highlightedCells.contains(cell)) {

                fill = reachableFill;

            } else if (solution.contains(cell)) {

                fill = path;

            } else {

                fill = floor;
            }

            fillCell(
                    gc,
                    geometryCache.get(polar),
                    fill
            );

            if (fogOfWarActive
                    && discovered
                    && playerDistances.getOrDefault(
                    cell,
                    Integer.MAX_VALUE
            ) > radius
                    && !cell.isEntrance
                    && !cell.isExit) {

                gc.setGlobalAlpha(0.78);

                fillCell(
                        gc,
                        geometryCache.get(polar),
                        exploredDim
                );

                gc.setGlobalAlpha(1.0);
            }
        }

        // ----------------------------------------------
        // WALLS
        // ----------------------------------------------

        gc.setStroke(wall);

        double baseWallWidth = Math.max(
                1.2,
                Math.min(
                        3.0,
                        scale / (grid.getPolarRingCount() * 8.0)
                )
        );

        MazeRenderSupport.configureWallStroke(
                gc,
                themeConfig,
                baseWallWidth * themeConfig.getWallWidthMultiplier()
        );

        for (PolarCell polar : cachedPolarCells) {

            Cell cell = polar;

            if (fogOfWarActive && !cell.discovered) {
                continue;
            }

            PolarRenderData data = geometryCache.get(polar);

            // ------------------------------------------
            // RADIAL WALL
            // ------------------------------------------

            if (polar.getRingIndex() > 0) {

                boolean open = data.previousSectorNeighbor != null
                        && Boolean.TRUE.equals(
                        cell.getNeighbors().get(
                                data.previousSectorNeighbor
                        )
                );

                if (!open) {

                    gc.strokeLine(
                            data.radialX1,
                            data.radialY1,
                            data.radialX2,
                            data.radialY2
                    );
                }
            }

            // ------------------------------------------
            // OUTER WALL
            // ------------------------------------------

            if (polar.getRingIndex() == grid.getPolarRingCount()) {

                if (!cell.isEntrance && !cell.isExit) {
                    drawArc(gc, data.outermostArc);
                }

            } else {

                for (OuterArc outerArc : data.outerArcs) {

                    boolean open = Boolean.TRUE.equals(
                            cell.getNeighbors().get(outerArc.neighbor)
                    );

                    if (!open) {
                        drawArc(gc, outerArc.geometry);
                    }
                }
            }
        }

        // ----------------------------------------------
        // ENTRANCE / EXIT MARKERS
        // ----------------------------------------------

        double endpointDiameter = Math.max(
                6.0,
                Math.min(13.0, scale * 0.045)
        );

        for (PolarCell polar : cachedPolarCells) {

            Cell cell = polar;

            if (fogOfWarActive && !cell.discovered) {
                continue;
            }

            if (cell.isEntrance) {

                EndpointMarkerRenderer.draw(
                        gc,
                        polar.getScreenX(),
                        polar.getScreenY(),
                        endpointDiameter,
                        entrance,
                        "S"
                );

            } else if (cell.isExit) {

                EndpointMarkerRenderer.draw(
                        gc,
                        polar.getScreenX(),
                        polar.getScreenY(),
                        endpointDiameter,
                        exit,
                        "E"
                );
            }
        }

        // ----------------------------------------------
        // GENERATION HEAD
        // ----------------------------------------------

        if (currentHead instanceof PolarCell headCell
                && (!fogOfWarActive || currentHead.discovered)) {

            drawMarker(
                    gc,
                    headCell.getScreenX(),
                    headCell.getScreenY(),
                    scale,
                    head,
                    0.72
            );
        }

        // ----------------------------------------------
        // PLAYER MARKER
        // ----------------------------------------------

        if (playerCell instanceof PolarCell playerPolar) {

            double markerX = playerScreenX == null
                    ? playerPolar.getScreenX()
                    : playerScreenX;

            double markerY = playerScreenY == null
                    ? playerPolar.getScreenY()
                    : playerScreenY;

            drawMarker(
                    gc,
                    markerX,
                    markerY,
                    scale,
                    player,
                    1.0
            );
        }

        gc.setGlobalAlpha(1.0);
    }

    // --------------------------------------------------
    // CELL FILLING
    // --------------------------------------------------

    private static void fillCell(
            GraphicsContext gc,
            PolarRenderData data,
            Color color
    ) {

        gc.setFill(color);

        if (data.core) {

            gc.fillOval(
                    data.coreX,
                    data.coreY,
                    data.coreDiameter,
                    data.coreDiameter
            );

            return;
        }

        gc.fillPolygon(
                data.fillX,
                data.fillY,
                data.fillPointCount
        );
    }

    // --------------------------------------------------
    // ARC DRAWING
    // --------------------------------------------------

    private static void drawArc(
            GraphicsContext gc,
            ArcGeometry arc
    ) {

        if (arc == null || arc.pointCount == 0) {
            return;
        }

        gc.beginPath();

        gc.moveTo(
                arc.x[0],
                arc.y[0]
        );

        for (int i = 1; i < arc.pointCount; i++) {

            gc.lineTo(
                    arc.x[i],
                    arc.y[i]
            );
        }

        gc.stroke();
    }

    // --------------------------------------------------
    // FOG OF WAR DISTANCES
    // --------------------------------------------------

    private static Map<Cell, Integer> graphDistances(
            Cell start,
            int maxDistance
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

            if (distance >= maxDistance) {
                continue;
            }

            for (Cell neighbor : current.getAdjacentCells()) {

                if (!distances.containsKey(neighbor)) {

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

    // --------------------------------------------------
    // MARKER DRAWING
    // --------------------------------------------------

    private static void drawMarker(
            GraphicsContext gc,
            double x,
            double y,
            double scale,
            Color color,
            double opacity
    ) {

        double markerRadius = Math.max(
                3.0,
                Math.min(8.0, scale * 0.022)
        );

        gc.setGlobalAlpha(opacity);
        gc.setFill(color);

        gc.fillOval(
                x - markerRadius,
                y - markerRadius,
                markerRadius * 2.0,
                markerRadius * 2.0
        );

        gc.setGlobalAlpha(1.0);
    }
}