package com.greytimes.mazinstuff.controller;

import com.greytimes.mazinstuff.document.MazeDocument;
import com.greytimes.mazinstuff.document.history.commands.SetEntranceExitCommand;
import com.greytimes.mazinstuff.gameplay.Player;

import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.topology.PolarCell;

import com.greytimes.mazinstuff.view.rendering.MazeCanvas;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;

import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;

import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;

import javafx.scene.input.KeyCode;

import javafx.util.Duration;

import java.util.HashMap;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import java.util.function.Function;
import java.util.function.Predicate;

public final class MazeGameplayController {

    private static final double PLAYER_MOVE_MILLIS = 160.0;

    // DEPENDENCIES

    public record Dependencies(
            Scene scene,
            MazeCanvas mazeCanvas,
            Supplier<MazeDocument> documentSupplier,
            ToggleButton playModeToggle,
            ToggleButton fogOfWarToggle,
            Slider fogRadiusSlider,
            ToggleButton showSolutionToggle,
            Label openingStatusLabel,
            Runnable solveAndDisplayPath,
            IntConsumer updateStatistics
    ) { }

    private final Dependencies dependencies;

    private Function<MazeDocument, MazeCanvas> canvasResolver;
    private Predicate<MazeDocument> documentDisplayedPredicate;

    private final Set<MazeCanvas> registeredCanvases =
            Collections.newSetFromMap(new IdentityHashMap<>());

    /*
     * Gameplay state is kept separately for every open document.
     *
     * The Player itself is owned by MazeDocument. This class only
     * owns temporary interaction state and JavaFX movement animations.
     */
    private final Map<UUID, GameplaySession> sessions =
            new HashMap<>();

    private static final class GameplaySession {

        private boolean customSelectionActive;

        private Cell customStartCell;

        /*
         * Captured before the temporary START preview is applied.
         * It allows undo to restore the previous endpoints correctly.
         */
        private SetEntranceExitCommand.EndpointState customSelectionBefore;

        private Timeline movementTimeline;

        private DoubleProperty animatedX;

        private DoubleProperty animatedY;
    }

    // CONSTRUCTOR

    public MazeGameplayController(Dependencies dependencies) {

        this.dependencies = Objects.requireNonNull(
                dependencies,
                "Gameplay controller dependencies cannot be null."
        );

        Objects.requireNonNull(
                dependencies.documentSupplier(),
                "Document supplier cannot be null."
        );

        canvasResolver = ignored -> dependencies.mazeCanvas();
        documentDisplayedPredicate = document ->
                document != null && document == dependencies.documentSupplier().get();

        initializeActions();
    }

    /**
     * Resolves the canvas that belongs to a document's current pane.
     * The original constructor remains compatible with single-pane use.
     */
    public void setCanvasResolver(Function<MazeDocument, MazeCanvas> resolver) {
        canvasResolver = Objects.requireNonNull(
                resolver,
                "Canvas resolver cannot be null."
        );
    }

    /**
     * Identifies documents currently selected in their respective panes.
     * The inactive pane can also have a visible document.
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

    // ACTIVE DOCUMENT ACCESS

    private MazeDocument getActiveDocument() {
        return dependencies.documentSupplier().get();
    }

    private MazeGrid getActiveGrid() {

        MazeDocument document = getActiveDocument();

        return document == null
                ? null
                : document.getGrid();
    }

    private Player getActivePlayer() {

        MazeDocument document = getActiveDocument();

        return document == null
                ? null
                : document.getPlayer();
    }

    private GameplaySession getSession(MazeDocument document) {

        if (document == null) {
            return null;
        }

        return sessions.computeIfAbsent(
                document.getId(),
                ignored -> new GameplaySession()
        );
    }

    private boolean isActiveDocument(MazeDocument document) {
        return document != null
                && getActiveDocument() == document;
    }

    private boolean isPlayerMoving(MazeDocument document) {

        GameplaySession session = getSession(document);

        return session != null
                && session.movementTimeline != null
                && session.movementTimeline.getStatus()
                != Timeline.Status.STOPPED;
    }

    // DOCUMENT ACTIVATION

    /**
     * Synchronizes the shared controls with the newly selected document.
     *
     * This method deliberately does not stop or reset a hidden document's
     * player or movement animation.
     */
    public void activateDocument(MazeDocument document) {

        if (document == null) {

            dependencies.playModeToggle().setSelected(false);

            dependencies.playModeToggle().setText(
                    "Playable Mode: OFF"
            );

            dependencies.fogOfWarToggle().setSelected(false);

            dependencies.fogOfWarToggle().setText(
                    "Fog of War: OFF"
            );

            canvasFor(document).setHighlightedCells(List.of());

            canvasFor(document).setHoveredCell(null);

            canvasFor(document).clearPlayerScreenPosition();

            return;
        }

        GameplaySession session = getSession(document);

        session.customSelectionActive =
                document.isCustomSelectionPending();

        dependencies.playModeToggle().setSelected(
                document.isPlayModeEnabled()
        );

        dependencies.playModeToggle().setText(
                document.isPlayModeEnabled()
                        ? "Playable Mode: ON"
                        : "Playable Mode: OFF"
        );

        dependencies.fogOfWarToggle().setSelected(
                document.isFogOfWarEnabled()
        );

        dependencies.fogOfWarToggle().setText(
                document.isFogOfWarEnabled()
                        ? "Fog of War: ON"
                        : "Fog of War: OFF"
        );

        dependencies.fogRadiusSlider().setMax(
                Math.max(
                        dependencies.fogRadiusSlider().getMax(),
                        document.getFogRadius()
                )
        );

        dependencies.fogRadiusSlider().setValue(
                document.getFogRadius()
        );

        canvasFor(document).setPlayerCell(
                document.getPlayer().getCurrentCell()
        );

        canvasFor(document).setFogOfWarActive(
                document.isFogOfWarEnabled(),
                document.getFogRadius()
        );

        /*
         * If a geometric movement animation is still running,
         * restore its current interpolated position. The animation
         * continues from that point when this document is visible.
         */
        if (session.movementTimeline != null
                && session.movementTimeline.getStatus()
                != Timeline.Status.STOPPED
                && session.animatedX != null
                && session.animatedY != null) {

            canvasFor(document).setPlayerScreenPosition(
                    session.animatedX.get(),
                    session.animatedY.get()
            );

        } else {

            canvasFor(document).clearPlayerScreenPosition();
        }

        if (!isPlayerMoving(document)) {
            refreshInteractionHints(document);
        } else {
            canvasFor(document).setHighlightedCells(List.of());
            canvasFor(document).setHoveredCell(null);
        }
    }

    // INITIALIZE EVENT HANDLERS

    private void initializeActions() {

        initializeFogRadiusListener();

        initializePlayableModeAction();

        initializeFogOfWarAction();

        initializeKeyboardMovement();

        initializeMouseInteraction();
    }

    // FOG RADIUS

    private void initializeFogRadiusListener() {

        dependencies.fogRadiusSlider().valueProperty().addListener(
                (obs, oldValue, newValue) -> {

                    MazeDocument document = getActiveDocument();

                    if (document == null) {
                        return;
                    }

                    int radius = Math.max(
                            1,
                            newValue.intValue()
                    );

                    document.setFogRadius(radius);

                    MazeGrid grid = document.getGrid();

                    if (document.isFogOfWarEnabled()
                            && grid != null) {

                        document.getPlayer().updateDiscovery(
                                grid,
                                true,
                                radius
                        );

                        canvasFor(document).setFogOfWarActive(
                                true,
                                radius
                        );
                    }

                    dependencies.updateStatistics().accept(-1);
                }
        );
    }

    // PLAYABLE MODE

    private void initializePlayableModeAction() {

        ToggleButton toggle =
                dependencies.playModeToggle();

        toggle.setOnAction(event -> {

            MazeDocument document = getActiveDocument();

            if (document == null) {

                toggle.setSelected(false);

                return;
            }

            boolean enabled = toggle.isSelected();

            MazeGrid grid = document.getGrid();

            GameplaySession session = getSession(document);

            if (enabled) {

                if (grid == null
                        || grid.getEntranceCell() == null
                        || grid.getExitCell() == null
                        || session.customSelectionActive
                        || document.isCustomSelectionPending()) {

                    toggle.setSelected(false);

                    document.setPlayModeEnabled(false);

                    return;
                }

                document.setPlayModeEnabled(true);

                toggle.setText("Playable Mode: ON");

                spawnPlayerForCurrentMaze();

            } else {

                document.setPlayModeEnabled(false);

                toggle.setText("Playable Mode: OFF");

                stopMovementAnimation(document);

                document.getPlayer().reset();

                canvasFor(document).setPlayerCell(null);

                canvasFor(document).setFogOfWarActive(
                        false,
                        document.getFogRadius()
                );

                canvasFor(document).clearPlayerScreenPosition();

                canvasFor(document).setHighlightedCells(
                        List.of()
                );

                canvasFor(document).setHoveredCell(null);
            }
        });
    }

    // FOG OF WAR

    private void initializeFogOfWarAction() {

        ToggleButton toggle =
                dependencies.fogOfWarToggle();

        toggle.setOnAction(event -> {

            MazeDocument document = getActiveDocument();

            if (document == null) {

                toggle.setSelected(false);

                return;
            }

            boolean active = toggle.isSelected();

            document.setFogOfWarEnabled(active);

            int radius = document.getFogRadius();

            MazeGrid grid = document.getGrid();

            Player player = document.getPlayer();

            if (active) {

                toggle.setText("Fog of War: ON");

                if (grid != null) {

                    for (Cell cell : grid.getAllCells()) {
                        cell.discovered = false;
                    }

                    if (document.isPlayModeEnabled()
                            && player.getCurrentCell() != null) {

                        player.updateDiscovery(
                                grid,
                                true,
                                radius
                        );
                    }
                }

            } else {

                toggle.setText("Fog of War: OFF");

                if (grid != null) {

                    for (Cell cell : grid.getAllCells()) {
                        cell.discovered = true;
                    }
                }
            }

            canvasFor(document).setFogOfWarActive(
                    active,
                    radius
            );

            dependencies.updateStatistics().accept(-1);
        });
    }

    // KEYBOARD MOVEMENT

    private void initializeKeyboardMovement() {

        dependencies.scene().addEventFilter(
                javafx.scene.input.KeyEvent.KEY_PRESSED,
                event -> {

                    MazeDocument document = getActiveDocument();

                    if (document == null) {
                        return;
                    }

                    GameplaySession session =
                            getSession(document);

                    MazeGrid grid = document.getGrid();

                    Player player = document.getPlayer();

                    if (!document.isPlayModeEnabled()
                            || session.customSelectionActive
                            || isPlayerMoving(document)
                            || grid == null
                            || player.getCurrentCell() == null) {

                        return;
                    }

                    Cell current = player.getCurrentCell();

                    Cell target;

                    switch (grid.getTopology()) {

                        case RECTANGULAR ->
                                target = findRectangularKeyboardNeighbor(
                                        current,
                                        event.getCode()
                                );

                        case CIRCULAR ->
                                target = findPolarKeyboardNeighbor(
                                        current,
                                        event.getCode()
                                );

                        case HEXAGONAL, TRIANGULAR ->
                                target = findPolygonKeyboardNeighbor(
                                        current,
                                        event.getCode()
                                );

                        default ->
                                target = null;
                    }

                    if (target != null) {

                        movePlayerTo(document, target);

                        event.consume();
                    }
                }
        );
    }

    // MOUSE INTERACTION

    private void initializeMouseInteraction() {
        registerCanvas(dependencies.mazeCanvas());
    }

    /**
     * Installs gameplay mouse handlers on a pane canvas. Called for the
     * initial canvas and whenever a split pane is created.
     */
    public void registerCanvas(MazeCanvas canvas) {
        if (canvas == null || !registeredCanvases.add(canvas)) {
            return;
        }

        canvas.setOnMouseMoved(event -> {
            MazeDocument document = getActiveDocument();
            if (document == null || canvasFor(document) != canvas) {
                canvas.setHoveredCell(null);
                return;
            }

            GameplaySession session = getSession(document);
            MazeGrid grid = document.getGrid();
            Player player = document.getPlayer();

            if (session.customSelectionActive
                    || !document.isPlayModeEnabled()
                    || isPlayerMoving(document)
                    || grid == null
                    || player.getCurrentCell() == null
                    || !grid.isGeometric()) {
                canvas.setHoveredCell(null);
                return;
            }

            Cell hovered = canvas.findCellAt(event.getX(), event.getY());
            boolean legal = hovered != null
                    && player.getCurrentCell().isPassageOpenTo(hovered);
            canvas.setHoveredCell(legal ? hovered : null);
        });

        canvas.setOnMouseExited(event -> canvas.setHoveredCell(null));

        canvas.setOnMouseClicked(event -> {
            MazeDocument document = getActiveDocument();
            if (document == null || canvasFor(document) != canvas) {
                return;
            }

            GameplaySession session = getSession(document);
            MazeGrid grid = document.getGrid();
            Player player = document.getPlayer();

            if (session.customSelectionActive) {
                if (!isPlayerMoving(document)) {
                    handleCustomSelectionClick(
                            document,
                            session,
                            event.getX(),
                            event.getY()
                    );
                }
                event.consume();
                return;
            }

            if (!document.isPlayModeEnabled()
                    || isPlayerMoving(document)
                    || grid == null
                    || player.getCurrentCell() == null
                    || !grid.isGeometric()) {
                return;
            }

            Cell clicked = canvas.findCellAt(event.getX(), event.getY());
            if (clicked != null
                    && player.getCurrentCell().isPassageOpenTo(clicked)) {
                movePlayerTo(document, clicked);
                event.consume();
            }
        });
    }

    // CUSTOM ENTRANCE / EXIT SELECTION

    /**
     * Compatibility method used by MazeGenerationController.
     * It changes the custom-selection state of the active document.
     */
    public void setCustomSelectionActive(boolean active) {

        MazeDocument document = getActiveDocument();

        if (document != null) {
            setCustomSelectionActive(document, active);
        }
    }

    /**
     * Sets custom-selection state for a particular document.
     */
    public void setCustomSelectionActive(
            MazeDocument document,
            boolean active
    ) {

        if (document == null) {
            return;
        }

        GameplaySession session = getSession(document);

        session.customSelectionActive = active;

        /*
         * Every new selection session starts without a previous click.
         * The snapshot is captured when the user selects the START cell.
         */
        session.customStartCell = null;
        session.customSelectionBefore = null;

        document.setCustomSelectionPending(active);

        if (isDocumentDisplayed(document)) {
            canvasFor(document).setHoveredCell(null);
            if (!active) {
                canvasFor(document).setHighlightedCells(List.of());
            }
        }
    }

    public boolean isCustomSelectionActive() {

        MazeDocument document = getActiveDocument();

        if (document == null) {
            return false;
        }

        return getSession(document).customSelectionActive;
    }

    private void handleCustomSelectionClick(
            MazeDocument document,
            GameplaySession session,
            double mouseX,
            double mouseY
    ) {

        MazeGrid grid = document.getGrid();

        MazeCanvas canvas = canvasFor(document);

        if (!session.customSelectionActive || grid == null) {
            return;
        }

        Cell clickedCell = canvas.findCellAt(
                mouseX,
                mouseY
        );

        if (clickedCell == null) {
            return;
        }

        // FIRST CLICK: SELECT START

        if (session.customStartCell == null) {

            /*
             * Capture the existing endpoints before displaying the
             * temporary START preview. The snapshot also includes the
             * selected START cell so undo can restore its prior state.
             */
            session.customSelectionBefore =
                    SetEntranceExitCommand.capturePreviousState(
                            grid,
                            clickedCell
                    );

            session.customStartCell = clickedCell;

            grid.setCustomEntrancePreview(
                    session.customStartCell
            );

            clearSolution(document);

            canvas.draw();

            dependencies.updateStatistics().accept(-1);

            dependencies.openingStatusLabel().setText(
                    "START selected. Click a different cell to set END."
            );

            return;
        }

        // SECOND CLICK: SELECT END

        if (clickedCell == session.customStartCell) {

            dependencies.openingStatusLabel().setText(
                    "Choose a different cell for END."
            );

            return;
        }

        Cell selectedStart = session.customStartCell;

        Cell selectedEnd = clickedCell;

        /*
         * The command applies the custom openings and stores both
         * the previous and resulting endpoint states for undo/redo.
         */
        document.getEditHistory().execute(
                new SetEntranceExitCommand(
                        grid,
                        selectedStart,
                        selectedEnd,
                        session.customSelectionBefore
                )
        );

        session.customStartCell = null;
        session.customSelectionBefore = null;

        session.customSelectionActive = false;

        document.setCustomSelectionPending(false);

        dependencies.openingStatusLabel().setText(
                "Custom START and END configured successfully."
        );

        canvas.draw();

        // UPDATE SOLUTION

        if (document.isSolutionVisible()) {

            dependencies.solveAndDisplayPath().run();

        } else {

            dependencies.updateStatistics().accept(-1);
        }

        // SPAWN PLAYER IF PLAY MODE IS ACTIVE

        if (document.isPlayModeEnabled()) {
            spawnPlayerForCurrentMaze();
        }
    }

    // SOLUTION MANAGEMENT

    private void clearSolution(MazeDocument document) {

        if (document == null) {
            return;
        }

        document.setSolutionPath(null);

        document.setSolutionVisible(false);

        if (isDocumentDisplayed(document)) {
            canvasFor(document).setSolvedPath(null);
        }
    }

    // PLAYER SPAWN

    public void spawnPlayerForCurrentMaze() {

        MazeDocument document = getActiveDocument();

        if (document == null) {
            return;
        }

        MazeGrid grid = document.getGrid();

        if (grid == null
                || grid.getEntranceCell() == null
                || grid.getExitCell() == null) {
            return;
        }

        Player player = document.getPlayer();

        MazeCanvas canvas = canvasFor(document);

        player.spawn(grid);

        player.updateDiscovery(
                grid,
                document.isFogOfWarEnabled(),
                document.getFogRadius()
        );

        canvas.setPlayerCell(
                player.getCurrentCell()
        );

        canvas.setFogOfWarActive(
                document.isFogOfWarEnabled(),
                document.getFogRadius()
        );

        refreshInteractionHints(document);
    }

    // INTERACTION HINTS

    private void refreshInteractionHints(MazeDocument document) {

        if (!isDocumentDisplayed(document)) {
            return;
        }

        GameplaySession session = getSession(document);

        MazeGrid grid = document.getGrid();

        MazeCanvas canvas = canvasFor(document);

        Player player = document.getPlayer();

        if (grid != null
                && player != null
                && grid.isGeometric()
                && document.isPlayModeEnabled()
                && !session.customSelectionActive
                && !isPlayerMoving(document)
                && player.getCurrentCell() != null) {

            canvas.setHighlightedCells(
                    player.getCurrentCell().getOpenNeighbors()
            );

        } else {

            canvas.setHighlightedCells(List.of());
        }

        canvas.setHoveredCell(null);
    }

    // STOP MOVEMENT ANIMATION

    /**
     * Stops movement for the active document only.
     */
    public void stopMovementAnimation() {
        stopMovementAnimation(getActiveDocument());
    }

    /**
     * Stops movement for a specific document only.
     */
    public void stopMovementAnimation(MazeDocument document) {

        if (document == null) {
            return;
        }

        GameplaySession session = getSession(document);

        if (session.movementTimeline != null) {

            session.movementTimeline.stop();

            session.movementTimeline = null;
        }

        session.animatedX = null;

        session.animatedY = null;

        if (isDocumentDisplayed(document)) {
            MazeCanvas canvas = canvasFor(document);
            canvas.clearPlayerScreenPosition();
            canvas.setPlayerCell(document.getPlayer().getCurrentCell());
            refreshInteractionHints(document);
        }
    }

    /**
     * Releases movement and interaction resources when a tab closes.
     */
    public void closeDocument(MazeDocument document) {

        if (document == null) {
            return;
        }

        GameplaySession session =
                sessions.remove(document.getId());

        if (session != null
                && session.movementTimeline != null) {

            session.movementTimeline.stop();

            session.movementTimeline = null;
        }

        if (isDocumentDisplayed(document)) {
            MazeCanvas canvas = canvasFor(document);
            canvas.clearPlayerScreenPosition();
            canvas.setHighlightedCells(List.of());
            canvas.setHoveredCell(null);
        }
    }

    /**
     * Kept for compatibility with any older caller.
     *
     * Tab switching must not reset or stop another document's gameplay.
     */
    public void deactivateForDocumentSwitch() {
        // Intentionally does not stop document-owned movement.
    }

    /**
     * Resets the active document before replacing its grid.
     *
     * Normal .maze opening now creates a new document, so this is
     * retained for explicit replacement workflows.
     */
    public void resetForDocumentChange() {

        MazeDocument document = getActiveDocument();

        if (document == null) {
            return;
        }

        stopMovementAnimation(document);

        document.setPlayModeEnabled(false);

        document.getPlayer().reset();

        document.setCustomSelectionPending(false);

        GameplaySession session = getSession(document);

        session.customSelectionActive = false;

        session.customStartCell = null;
        session.customSelectionBefore = null;

        MazeCanvas canvas = canvasFor(document);

        canvas.setPlayerCell(null);

        canvas.setHighlightedCells(List.of());

        canvas.setHoveredCell(null);

        canvas.clearPlayerScreenPosition();

        canvas.setSolvedPath(null);

        canvas.setCurrentHead(null);

        dependencies.playModeToggle().setSelected(false);

        dependencies.playModeToggle().setText(
                "Playable Mode: OFF"
        );

        dependencies.showSolutionToggle().setSelected(false);

        dependencies.showSolutionToggle().setText(
                "Show Solution"
        );
    }

    // RECTANGULAR KEYBOARD MOVEMENT

    private Cell findRectangularKeyboardNeighbor(
            Cell current,
            KeyCode key
    ) {

        double dx = 0.0;

        double dy = 0.0;

        switch (key) {

            case W -> dy = -1.0;

            case S -> dy = 1.0;

            case A -> dx = -1.0;

            case D -> dx = 1.0;

            default -> {
                return null;
            }
        }

        Cell best = null;

        double bestAlignment = 0.0;

        for (Cell neighbor : current.getOpenNeighbors()) {

            double ndx =
                    neighbor.getScreenX() - current.getScreenX();

            double ndy =
                    neighbor.getScreenY() - current.getScreenY();

            double alignment = ndx * dx + ndy * dy;

            if (alignment > bestAlignment) {

                bestAlignment = alignment;

                best = neighbor;
            }
        }

        return best;
    }

    // POLAR KEYBOARD MOVEMENT
    //
    // W = outward
    // S = inward
    // A = counterclockwise
    // D = clockwise

    private Cell findPolarKeyboardNeighbor(
            Cell current,
            KeyCode key
    ) {

        if (!(current instanceof PolarCell polar)) {
            return null;
        }

        List<Cell> openNeighbors = current.getOpenNeighbors();

        if (openNeighbors.isEmpty()) {
            return null;
        }

        // CENTER CELL

        if (polar.isCore()) {

            if (key != KeyCode.W) {
                return null;
            }

            Cell best = null;

            double bestAngle = Double.POSITIVE_INFINITY;

            for (Cell neighbor : openNeighbors) {

                if (neighbor instanceof PolarCell candidate
                        && candidate.getRingIndex() == 1) {

                    double delta = angularDistance(
                            candidate.getCenterAngle(),
                            -Math.PI / 2.0
                    );

                    if (delta < bestAngle) {

                        bestAngle = delta;

                        best = candidate;
                    }
                }
            }

            return best;
        }

        // TARGET RING

        int targetRing = switch (key) {

            case W -> polar.getRingIndex() + 1;

            case S -> polar.getRingIndex() - 1;

            default -> polar.getRingIndex();
        };

        // TARGET SECTOR

        int targetSector = switch (key) {

            case A -> Math.floorMod(
                    polar.getSectorIndex() - 1,
                    polar.getSectorsInRing()
            );

            case D -> (polar.getSectorIndex() + 1)
                    % polar.getSectorsInRing();

            default -> -1;
        };

        Cell best = null;

        double bestAngle = Double.POSITIVE_INFINITY;

        for (Cell neighbor : openNeighbors) {

            if (!(neighbor instanceof PolarCell candidate)) {
                continue;
            }

            boolean matches;

            if (key == KeyCode.A || key == KeyCode.D) {

                matches = candidate.getRingIndex() == polar.getRingIndex()
                        && candidate.getSectorIndex() == targetSector;

            } else if (key == KeyCode.W || key == KeyCode.S) {

                matches = candidate.getRingIndex() == targetRing;

            } else {

                return null;
            }

            if (matches) {

                double delta = angularDistance(
                        candidate.getCenterAngle(),
                        polar.getCenterAngle()
                );

                if (delta < bestAngle) {

                    bestAngle = delta;

                    best = candidate;
                }
            }
        }

        return best;
    }

    // HEXAGONAL / TRIANGULAR KEYBOARD MOVEMENT
    //
    // WASD: main screen directions
    // Q/E/Z/C: diagonal directions

    private Cell findPolygonKeyboardNeighbor(
            Cell current,
            KeyCode key
    ) {

        double dx;

        double dy;

        switch (key) {

            case W -> {
                dx = 0.0;
                dy = -1.0;
            }

            case S -> {
                dx = 0.0;
                dy = 1.0;
            }

            case A -> {
                dx = -1.0;
                dy = 0.0;
            }

            case D -> {
                dx = 1.0;
                dy = 0.0;
            }

            case Q -> {
                dx = -1.0;
                dy = -1.0;
            }

            case E -> {
                dx = 1.0;
                dy = -1.0;
            }

            case Z -> {
                dx = -1.0;
                dy = 1.0;
            }

            case C -> {
                dx = 1.0;
                dy = 1.0;
            }

            default -> {
                return null;
            }
        }

        Cell best = null;

        double bestAlignment = 0.20;

        for (Cell neighbor : current.getOpenNeighbors()) {

            double ndx =
                    neighbor.getScreenX() - current.getScreenX();

            double ndy =
                    neighbor.getScreenY() - current.getScreenY();

            double magnitude = Math.hypot(ndx, ndy);

            if (magnitude <= 1.0e-9) {
                continue;
            }

            double alignment = (ndx * dx + ndy * dy)
                    / (magnitude * Math.hypot(dx, dy));

            if (alignment > bestAlignment) {

                bestAlignment = alignment;

                best = neighbor;
            }
        }

        return best;
    }

    // ANGULAR DISTANCE

    private double angularDistance(double a, double b) {

        return Math.abs(
                Math.atan2(
                        Math.sin(a - b),
                        Math.cos(a - b)
                )
        );
    }

    // PLAYER MOVEMENT

    private void movePlayerTo(
            MazeDocument document,
            Cell target
    ) {

        if (document == null || target == null) {
            return;
        }

        MazeGrid grid = document.getGrid();

        Player player = document.getPlayer();

        GameplaySession session = getSession(document);

        MazeCanvas canvas = canvasFor(document);

        if (!document.isPlayModeEnabled()
                || isPlayerMoving(document)
                || grid == null
                || player.getCurrentCell() == null
                || !player.getCurrentCell().isPassageOpenTo(target)) {

            return;
        }

        Cell from = player.getCurrentCell();

        boolean fogActive = document.isFogOfWarEnabled();

        int fogRadius = document.getFogRadius();

        // RECTANGULAR MOVEMENT

        if (!grid.isGeometric()) {

            if (player.moveToCell(target)) {

                player.updateDiscovery(
                        grid,
                        fogActive,
                        fogRadius
                );

                canvas.setPlayerCell(player.getCurrentCell());
                canvas.setFogOfWarActive(fogActive, fogRadius);
                refreshInteractionHints(document);

                if (player.getCurrentCell().isExit) {
                    showVictory(document);
                }
            }

            return;
        }

        // GEOMETRIC MOVEMENT

        DoubleProperty animatedX =
                new SimpleDoubleProperty(from.getScreenX());

        DoubleProperty animatedY =
                new SimpleDoubleProperty(from.getScreenY());

        session.animatedX = animatedX;

        session.animatedY = animatedY;

        if (!player.moveToCell(target)) {

            session.animatedX = null;

            session.animatedY = null;

            return;
        }

        player.updateDiscovery(
                grid,
                fogActive,
                fogRadius
        );

        canvas.setPlayerScreenPosition(
                from.getScreenX(),
                from.getScreenY()
        );
        canvas.setPlayerCell(target);
        canvas.setFogOfWarActive(fogActive, fogRadius);

        // ANIMATED POSITION

        animatedX.addListener(
                (obs, oldValue, newValue) -> {

                    if (isDocumentDisplayed(document)) {
                        canvasFor(document).setPlayerScreenPosition(
                                newValue.doubleValue(),
                                animatedY.get()
                        );
                    }
                }
        );

        animatedY.addListener(
                (obs, oldValue, newValue) -> {

                    if (isDocumentDisplayed(document)) {
                        canvasFor(document).setPlayerScreenPosition(
                                animatedX.get(),
                                newValue.doubleValue()
                        );
                    }
                }
        );

        Timeline timeline = new Timeline(
                new KeyFrame(
                        Duration.millis(PLAYER_MOVE_MILLIS),

                        new KeyValue(
                                animatedX,
                                target.getScreenX(),
                                Interpolator.EASE_BOTH
                        ),

                        new KeyValue(
                                animatedY,
                                target.getScreenY(),
                                Interpolator.EASE_BOTH
                        )
                )
        );

        session.movementTimeline = timeline;

        // MOVEMENT FINISHED

        timeline.setOnFinished(event -> {

            session.movementTimeline = null;

            session.animatedX = null;

            session.animatedY = null;

            if (isDocumentDisplayed(document)) {
                MazeCanvas currentCanvas = canvasFor(document);
                currentCanvas.clearPlayerScreenPosition();
                currentCanvas.setPlayerCell(player.getCurrentCell());
                refreshInteractionHints(document);
                currentCanvas.setFogOfWarActive(
                        document.isFogOfWarEnabled(),
                        document.getFogRadius()
                );
            }

            if (player.getCurrentCell() != null
                    && player.getCurrentCell().isExit) {
                showVictory(document);
            }
        });

        timeline.play();
    }

    // VICTORY

    private void showVictory(MazeDocument document) {

        if (document == null) {
            return;
        }

        Player player = document.getPlayer();

        MazeGrid grid = document.getGrid();

        int completedSteps = player.getSteps();

        boolean wasActive = isActiveDocument(document);

        // COMPLETE THE DOCUMENT'S GAMEPLAY STATE

        document.setPlayModeEnabled(false);

        document.setFogOfWarEnabled(false);

        if (grid != null) {

            for (Cell cell : grid.getAllCells()) {
                cell.discovered = true;
            }
        }

        GameplaySession session = getSession(document);

        if (session.movementTimeline != null) {

            session.movementTimeline.stop();

            session.movementTimeline = null;
        }

        session.animatedX = null;

        session.animatedY = null;

        player.reset();

        // Update the document's own canvas even when another pane is focused.
        if (isDocumentDisplayed(document)) {
            MazeCanvas canvas = canvasFor(document);
            canvas.setPlayerCell(null);
            canvas.clearPlayerScreenPosition();
            canvas.setHighlightedCells(List.of());
            canvas.setHoveredCell(null);
            canvas.setFogOfWarActive(false, document.getFogRadius());
        }

        if (!wasActive) {
            return;
        }

        dependencies.playModeToggle().setSelected(false);
        dependencies.playModeToggle().setText("Playable Mode: OFF");
        dependencies.fogOfWarToggle().setSelected(false);
        dependencies.fogOfWarToggle().setText("Fog of War: OFF");

        // VICTORY DIALOG

        Alert alert = new Alert(Alert.AlertType.INFORMATION);

        alert.setTitle("Victory!");

        alert.setHeaderText("Maze Completed!");

        alert.setContentText(
                "Congratulations! You successfully navigated "
                        + "through the maze.\n\n"
                        + "Total Steps: "
                        + completedSteps
        );

        alert.setResizable(false);

        alert.show();
    }

    // STATE ACCESS

    public boolean isPlayModeActive() {

        MazeDocument document = getActiveDocument();

        return document != null
                && document.isPlayModeEnabled();
    }

    public boolean isFogOfWarActive() {

        MazeDocument document = getActiveDocument();

        return document != null
                && document.isFogOfWarEnabled();
    }

    public boolean isPlayerMoving() {
        return isPlayerMoving(getActiveDocument());
    }

    public int getFogRadius() {

        MazeDocument document = getActiveDocument();

        return document == null
                ? 2
                : document.getFogRadius();
    }
}