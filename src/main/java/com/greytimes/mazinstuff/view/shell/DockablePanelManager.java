package com.greytimes.mazinstuff.view.shell;

import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;

import javafx.scene.Node;
import javafx.scene.Scene;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tooltip;

import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.DragEvent;
import javafx.scene.input.TransferMode;

import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.WindowEvent;

import javafx.geometry.Rectangle2D;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Manages dockable tool panels around a central workspace.
 *
 * Uses native JavaFX controls:
 * - SplitPane for adjustable docking regions.
 * - Dragboard for panel movement.
 * - Stage for floating windows.
 *
 * Each panel has an independent docking position, floating state,
 * collapsed state and ordering within its docking region.
 */
public final class DockablePanelManager {

    public enum DockPosition {
        LEFT,
        RIGHT,
        TOP,
        BOTTOM
    }

    private static final double DEFAULT_LEFT_WIDTH = 320.0;
    private static final double DEFAULT_RIGHT_WIDTH = 300.0;
    private static final double DEFAULT_EDGE_HEIGHT = 190.0;

    private static final double MIN_EDGE_PANEL_HEIGHT = 110.0;
    private static final double MAX_EDGE_PANEL_HEIGHT = 260.0;

    private static final double DEFAULT_FLOATING_WIDTH = 420.0;
    private static final double DEFAULT_FLOATING_HEIGHT = 320.0;

    private final Stage owner;
    private final Node workspaceNode;

    private final Map<String, DockPanel> panels =
            new LinkedHashMap<>();

    private final Map<DockPosition, SplitPane> regions =
            new EnumMap<>(DockPosition.class);

    private final Map<DockPosition, double[]> savedRegionDividers =
            new EnumMap<>(DockPosition.class);

    private final SplitPane workspaceSplit = new SplitPane();
    private final SplitPane leftRegion = new SplitPane();
    private final SplitPane rightRegion = new SplitPane();
    private final SplitPane topRegion = new SplitPane();
    private final SplitPane bottomRegion = new SplitPane();

    private final BorderPane mainArea = new BorderPane();
    private final SplitPane centerAndRightSplit = new SplitPane();

    private final StackPane root = new StackPane();

    private final StackPane dropOverlay = new StackPane();
    private final BorderPane dropZoneLayout = new BorderPane();

    private final DropZone leftDropZone =
            new DropZone(DockPosition.LEFT, "Dock Left");

    private final DropZone rightDropZone =
            new DropZone(DockPosition.RIGHT, "Dock Right");

    private final DropZone topDropZone =
            new DropZone(DockPosition.TOP, "Dock Top");

    private final DropZone bottomDropZone =
            new DropZone(DockPosition.BOTTOM, "Dock Bottom");

    private double defaultLeftDivider = 0.27;
    private double workspaceLeftDivider = 0.27;
    private double centerRightDivider = 0.72;

    private int nextOrder;

    public DockablePanelManager(
            Stage owner,
            Node workspaceNode
    ) {

        this.owner = owner;

        this.workspaceNode = Objects.requireNonNull(
                workspaceNode,
                "Workspace node cannot be null."
        );

        configureRegion(
                leftRegion,
                Orientation.VERTICAL
        );

        configureRegion(
                rightRegion,
                Orientation.VERTICAL
        );

        configureRegion(
                topRegion,
                Orientation.HORIZONTAL
        );

        configureRegion(
                bottomRegion,
                Orientation.HORIZONTAL
        );

        regions.put(DockPosition.LEFT, leftRegion);
        regions.put(DockPosition.RIGHT, rightRegion);
        regions.put(DockPosition.TOP, topRegion);
        regions.put(DockPosition.BOTTOM, bottomRegion);

        configureWorkspaceLayout();
        configureDropOverlay();

        if (owner != null) {
            owner.addEventHandler(
                    WindowEvent.WINDOW_HIDDEN,
                    event -> dispose()
            );
        }
    }

    // --------------------------------------------------
    // INITIAL LAYOUT
    // --------------------------------------------------

    private static void configureRegion(
            SplitPane region,
            Orientation orientation
    ) {

        region.setOrientation(orientation);
        region.setMinSize(0, 0);
        region.setPadding(Insets.EMPTY);
    }

    private void configureWorkspaceLayout() {

        leftRegion.setPrefWidth(DEFAULT_LEFT_WIDTH);
        leftRegion.setMinWidth(0);

        rightRegion.setPrefWidth(DEFAULT_RIGHT_WIDTH);
        rightRegion.setMinWidth(0);

        topRegion.setPrefHeight(DEFAULT_EDGE_HEIGHT);
        topRegion.setMinHeight(0);

        bottomRegion.setPrefHeight(DEFAULT_EDGE_HEIGHT);
        bottomRegion.setMinHeight(0);

        centerAndRightSplit.setOrientation(
                Orientation.HORIZONTAL
        );

        centerAndRightSplit.setMinSize(0, 0);

        centerAndRightSplit.getItems().setAll(
                workspaceNode
        );

        mainArea.setTop(null);
        mainArea.setBottom(null);
        mainArea.setLeft(null);
        mainArea.setRight(null);

        mainArea.setCenter(
                centerAndRightSplit
        );

        mainArea.setMinSize(0, 0);

        workspaceSplit.setOrientation(
                Orientation.HORIZONTAL
        );

        workspaceSplit.setMinSize(0, 0);

        workspaceSplit.getItems().setAll(
                leftRegion,
                mainArea
        );

        workspaceSplit.setDividerPositions(
                defaultLeftDivider
        );

        workspaceSplit.setId(
                "dock-workspace-split"
        );

        root.getChildren().setAll(
                workspaceSplit,
                dropOverlay
        );

        root.setMinSize(0, 0);
        root.setId("dock-workspace-root");

        leftRegion.setVisible(false);
        leftRegion.setManaged(false);

        rightRegion.setVisible(false);
        rightRegion.setManaged(false);

        topRegion.setVisible(false);
        topRegion.setManaged(false);

        bottomRegion.setVisible(false);
        bottomRegion.setManaged(false);
    }

    // --------------------------------------------------
    // DROP TARGETS
    // --------------------------------------------------

    private void configureDropOverlay() {

        configureDropZone(
                leftDropZone,
                110,
                Double.MAX_VALUE,
                70,
                90
        );

        configureDropZone(
                rightDropZone,
                110,
                Double.MAX_VALUE,
                70,
                90
        );

        configureDropZone(
                topDropZone,
                Double.MAX_VALUE,
                70,
                70,
                70
        );

        configureDropZone(
                bottomDropZone,
                Double.MAX_VALUE,
                70,
                70,
                70
        );

        dropZoneLayout.setLeft(leftDropZone);
        dropZoneLayout.setRight(rightDropZone);
        dropZoneLayout.setTop(topDropZone);
        dropZoneLayout.setBottom(bottomDropZone);

        dropZoneLayout.setPickOnBounds(false);

        dropOverlay.getChildren().setAll(
                dropZoneLayout
        );

        dropOverlay.setVisible(false);
        dropOverlay.setManaged(false);
        dropOverlay.setMouseTransparent(false);
    }

    private void configureDropZone(
            DropZone zone,
            double preferredWidth,
            double preferredHeight,
            double minimumWidth,
            double minimumHeight
    ) {

        zone.setAlignment(Pos.CENTER);
        zone.setPadding(new Insets(8));

        zone.setMinSize(
                minimumWidth,
                minimumHeight
        );

        zone.setPrefSize(
                preferredWidth,
                preferredHeight
        );

        zone.setMaxSize(
                preferredWidth,
                preferredHeight
        );

        zone.setStyle(
                "-fx-background-color: rgba(37, 99, 235, 0.78); " +
                        "-fx-background-radius: 8; " +
                        "-fx-border-color: rgba(255,255,255,0.65); " +
                        "-fx-border-radius: 8; " +
                        "-fx-border-width: 1.5;"
        );

        zone.setVisible(false);
        zone.setManaged(false);

        zone.setOnDragOver(
                event -> handleDragOver(zone, event)
        );

        zone.setOnDragDropped(
                event -> handleDrop(zone, event)
        );

        zone.setOnDragExited(
                event -> zone.setOpacity(0.82)
        );

        zone.setOnDragEntered(
                event -> zone.setOpacity(1.0)
        );
    }

    // --------------------------------------------------
    // PANEL REGISTRATION
    // --------------------------------------------------

    /**
     * Registers a tool panel.
     *
     * The content node must not already be attached to another parent.
     * The manager owns it after registration.
     */
    public void registerPanel(
            String id,
            String title,
            Node content,
            DockPosition defaultPosition
    ) {

        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException(
                    "Panel ID cannot be blank."
            );
        }

        if (panels.containsKey(id)) {
            throw new IllegalArgumentException(
                    "Panel already registered: " + id
            );
        }

        Objects.requireNonNull(
                title,
                "Panel title cannot be null."
        );

        Objects.requireNonNull(
                content,
                "Panel content cannot be null."
        );

        Objects.requireNonNull(
                defaultPosition,
                "Default dock position cannot be null."
        );

        DockPanel panel = new DockPanel(
                id,
                title,
                content,
                defaultPosition,
                nextOrder++
        );

        panels.put(id, panel);

        refreshLayout();
    }

    // --------------------------------------------------
    // DOCKING
    // --------------------------------------------------

    /** Moves an existing panel to a dock region. */
    public boolean dockPanel(
            String id,
            DockPosition position
    ) {

        DockPanel panel = panels.get(id);

        if (panel == null || position == null) {
            return false;
        }

        closeFloatingStage(panel);

        panel.position = position;
        panel.lastDockPosition = position;
        panel.collapsed = false;

        panel.applyCollapsedState();

        refreshLayout();

        return true;
    }

    // --------------------------------------------------
    // FLOATING WINDOWS
    // --------------------------------------------------

    /** Opens the panel in an independently movable and resizable Stage. */
    public boolean floatPanel(String id) {

        DockPanel panel = panels.get(id);

        if (panel == null) {
            return false;
        }

        if (panel.floatingStage != null
                && panel.floatingStage.isShowing()) {

            panel.floatingStage.toFront();

            return true;
        }

        panel.lastDockPosition = panel.position;

        Stage floatingStage = new Stage(
                StageStyle.DECORATED
        );

        if (owner != null) {
            floatingStage.initOwner(owner);
        }

        panel.floatingStage = floatingStage;

        panel.updateFloatingButton();

        refreshLayout();

        floatingStage.setTitle(panel.title);

        floatingStage.setMinWidth(280);
        floatingStage.setMinHeight(180);

        floatingStage.setWidth(
                Math.max(
                        DEFAULT_FLOATING_WIDTH,
                        panel.shell.prefWidth(-1)
                )
        );

        floatingStage.setHeight(
                Math.max(
                        DEFAULT_FLOATING_HEIGHT,
                        panel.shell.prefHeight(-1)
                )
        );

        floatingStage.setScene(
                new Scene(panel.shell)
        );

        floatingStage.setOnCloseRequest(event -> {
            event.consume();

            dockPanel(
                    panel.id,
                    panel.lastDockPosition
            );
        });

        floatingStage.setOnHidden(event -> {

            // Reattach if another part of the application hides the window.
            // Normal close and application shutdown clear floatingStage first.

            if (panel.floatingStage == floatingStage) {

                dockPanel(
                        panel.id,
                        panel.lastDockPosition
                );
            }
        });

        floatingStage.show();

        keepFloatingWindowOnScreen(floatingStage);

        return true;
    }

    private void keepFloatingWindowOnScreen(Stage stage) {

        if (stage == null) {
            return;
        }

        Rectangle2D screenBounds =
                Screen.getPrimary().getVisualBounds();

        double width = Math.min(
                stage.getWidth(),
                screenBounds.getWidth()
        );

        double height = Math.min(
                stage.getHeight(),
                screenBounds.getHeight()
        );

        double x = Math.max(
                screenBounds.getMinX(),
                Math.min(
                        stage.getX(),
                        screenBounds.getMaxX() - width
                )
        );

        double y = Math.max(
                screenBounds.getMinY(),
                Math.min(
                        stage.getY(),
                        screenBounds.getMaxY() - height
                )
        );

        stage.setWidth(width);
        stage.setHeight(height);
        stage.setX(x);
        stage.setY(y);
    }

    // --------------------------------------------------
    // COLLAPSING
    // --------------------------------------------------

    /** Toggles a panel between collapsed and expanded states. */
    public boolean toggleCollapsed(String id) {

        DockPanel panel = panels.get(id);

        if (panel == null) {
            return false;
        }

        panel.collapsed = !panel.collapsed;

        panel.applyCollapsedState();

        refreshLayout();

        return true;
    }

    public boolean setCollapsed(
            String id,
            boolean collapsed
    ) {

        DockPanel panel = panels.get(id);

        if (panel == null) {
            return false;
        }

        if (panel.collapsed == collapsed) {
            return true;
        }

        panel.collapsed = collapsed;

        panel.applyCollapsedState();

        refreshLayout();

        return true;
    }

    public boolean isFloating(String id) {

        DockPanel panel = panels.get(id);

        return panel != null
                && panel.floatingStage != null
                && panel.floatingStage.isShowing();
    }

    public boolean isCollapsed(String id) {

        DockPanel panel = panels.get(id);

        return panel != null && panel.collapsed;
    }

    public DockPosition getDockPosition(String id) {

        DockPanel panel = panels.get(id);

        return panel == null ? null : panel.position;
    }

    public List<String> getPanelIds() {
        return List.copyOf(panels.keySet());
    }

    // --------------------------------------------------
    // RESTORE DEFAULT WORKSPACE
    // --------------------------------------------------

    /**
     * Restores all panels to their original positions and order,
     * closes floating windows, and expands every panel.
     */
    public void restoreDefaultLayout() {

        for (DockPanel panel : panels.values()) {

            closeFloatingStage(panel);

            panel.position = panel.defaultPosition;
            panel.lastDockPosition = panel.defaultPosition;
            panel.collapsed = false;
            panel.order = panel.defaultOrder;

            panel.applyCollapsedState();
        }

        savedRegionDividers.clear();

        workspaceLeftDivider = defaultLeftDivider;
        centerRightDivider = 0.72;

        workspaceSplit.setDividerPositions(
                defaultLeftDivider
        );

        leftRegion.setPrefWidth(DEFAULT_LEFT_WIDTH);
        rightRegion.setPrefWidth(DEFAULT_RIGHT_WIDTH);

        topRegion.setPrefHeight(DEFAULT_EDGE_HEIGHT);
        bottomRegion.setPrefHeight(DEFAULT_EDGE_HEIGHT);

        refreshLayout();

        resetRegionDividers();

        workspaceSplit.setDividerPositions(
                defaultLeftDivider
        );
    }

    private void resetRegionDividers() {

        savedRegionDividers.clear();

        for (DockPosition position : DockPosition.values()) {

            SplitPane region = regions.get(position);

            int itemCount = region.getItems().size();

            if (itemCount <= 1) {
                continue;
            }

            double[] equal = new double[itemCount - 1];

            for (int i = 0; i < equal.length; i++) {
                equal[i] = (i + 1.0) / itemCount;
            }

            region.setDividerPositions(equal);
        }
    }

    // --------------------------------------------------
    // WORKSPACE ACCESS
    // --------------------------------------------------

    /** Makes the left docking region visible at its default width. */
    public void expandLeftDock() {

        boolean hasLeftPanel = panels.values().stream()
                .anyMatch(panel ->
                        panel.floatingStage == null
                                && panel.position == DockPosition.LEFT
                );

        if (!hasLeftPanel) {
            return;
        }

        leftRegion.setVisible(true);
        leftRegion.setManaged(true);

        double width = workspaceSplit.getWidth();

        if (width > 0) {

            workspaceSplit.setDividerPositions(
                    Math.max(
                            0.18,
                            Math.min(
                                    0.42,
                                    DEFAULT_LEFT_WIDTH / width
                            )
                    )
            );

        } else {

            workspaceSplit.setDividerPositions(
                    defaultLeftDivider
            );
        }
    }

    /** Returns the full docking root, including drag-and-drop targets. */
    public StackPane getRoot() {
        return root;
    }

    /** Returns the outer SplitPane retained for existing View-menu wiring. */
    public SplitPane getWorkspaceSplit() {
        return workspaceSplit;
    }

    // --------------------------------------------------
    // WORKSPACE MENU
    // --------------------------------------------------

    /** Adds a Workspace menu with reset and per-panel docking commands. */
    public Menu createWorkspaceMenu() {

        Menu workspaceMenu = new Menu("Workspace");

        MenuItem restore =
                new MenuItem("Restore Default Workspace");

        restore.setOnAction(
                event -> restoreDefaultLayout()
        );

        workspaceMenu.getItems().add(restore);

        workspaceMenu.getItems().add(
                new SeparatorMenuItem()
        );

        for (DockPanel panel : panels.values()) {

            Menu panelMenu = new Menu(panel.title);

            Menu dockToMenu = new Menu("Dock To");

            for (DockPosition position : DockPosition.values()) {

                MenuItem dock = new MenuItem(
                        "Dock " + titleCase(position)
                );

                dock.setOnAction(
                        event -> dockPanel(panel.id, position)
                );

                dockToMenu.getItems().add(dock);
            }

            MenuItem floatItem =
                    new MenuItem("Float Panel");

            floatItem.setOnAction(
                    event -> floatPanel(panel.id)
            );

            MenuItem collapseItem =
                    new MenuItem("Collapse / Expand");

            collapseItem.setOnAction(
                    event -> toggleCollapsed(panel.id)
            );

            panelMenu.getItems().addAll(
                    dockToMenu,
                    floatItem,
                    collapseItem
            );

            workspaceMenu.getItems().add(panelMenu);
        }

        return workspaceMenu;
    }

    // --------------------------------------------------
    // DISPOSAL
    // --------------------------------------------------

    /** Hides all floating stages during application shutdown. */
    public void dispose() {

        for (DockPanel panel : panels.values()) {
            closeFloatingStage(panel);
        }

        hideDropZones();
    }

    private static String titleCase(DockPosition position) {

        String value = position.name().toLowerCase();

        return Character.toUpperCase(value.charAt(0))
                + value.substring(1);
    }

    // --------------------------------------------------
    // ADAPTIVE PANEL SIZING
    // --------------------------------------------------

    /**
     * Calculates a preferred height for an individual panel docked
     * at the top or bottom of the workspace.
     *
     * Edge regions use a horizontal SplitPane. Their height should be
     * based on panel content rather than the old fixed 300-pixel height.
     */
    private double calculateEdgePanelHeight(DockPanel panel) {

        double contentHeight;

        if (panel.content instanceof Region region) {

            contentHeight = region.prefHeight(-1);

        } else {

            contentHeight = panel.content.getLayoutBounds().getHeight();
        }

        if (!Double.isFinite(contentHeight)
                || contentHeight <= 0) {

            contentHeight = 90.0;
        }

        double titleHeight = panel.titleBar.prefHeight(-1);

        if (!Double.isFinite(titleHeight)
                || titleHeight <= 0) {

            titleHeight = 34.0;
        }

        Insets contentPadding = panel.contentHost.getPadding();

        double preferredHeight =
                titleHeight
                        + contentHeight
                        + contentPadding.getTop()
                        + contentPadding.getBottom();

        return Math.max(
                MIN_EDGE_PANEL_HEIGHT,
                Math.min(
                        MAX_EDGE_PANEL_HEIGHT,
                        preferredHeight
                )
        );
    }

    /**
     * Returns the largest preferred height of panels in an edge region.
     */
    private double preferredEdgeHeight(DockPosition position) {

        return panels.values().stream()
                .filter(panel ->
                        panel.position == position
                                && panel.floatingStage == null
                )
                .mapToDouble(panel -> panel.shell.prefHeight(-1))
                .filter(height ->
                        Double.isFinite(height) && height > 0
                )
                .max()
                .orElse(DEFAULT_EDGE_HEIGHT);
    }

    // --------------------------------------------------
    // LAYOUT REFRESH
    // --------------------------------------------------

    private void refreshLayout() {

        saveRegionDividerPositions();
        captureWorkspaceDividerPositions();

        /*
         * Recalculate preferred sizes before rebuilding the docking
         * regions. Divider positions are captured first so resizing
         * does not overwrite the user's current proportions.
         */
        for (DockPanel panel : panels.values()) {
            panel.applyDockSizing();
        }

        // Detach every docked panel before inserting it into a new region.
        // This is required when moving from a later region (for example RIGHT)
        // into an earlier one (for example LEFT).

        for (DockPanel panel : panels.values()) {
            removePanelFromDockRegions(panel);
        }

        for (DockPosition position : DockPosition.values()) {

            SplitPane region = regions.get(position);

            List<Node> nodes = panels.values().stream()
                    .filter(panel ->
                            panel.position == position
                                    && panel.floatingStage == null
                    )
                    .sorted(
                            Comparator.comparingInt(
                                    panel -> panel.order
                            )
                    )
                    .map(panel -> (Node) panel.shell)
                    .toList();

            region.getItems().setAll(nodes);

            if (!nodes.isEmpty()) {

                region.setVisible(true);
                region.setManaged(true);

                applyRegionDividerPositions(
                        position,
                        region,
                        nodes.size()
                );

            } else {

                region.setVisible(false);
                region.setManaged(false);
            }
        }

        // The edge regions adapt to their panel contents.
        topRegion.setPrefHeight(
                preferredEdgeHeight(DockPosition.TOP)
        );

        bottomRegion.setPrefHeight(
                preferredEdgeHeight(DockPosition.BOTTOM)
        );

        if (panels.values().stream().anyMatch(panel ->
                panel.position == DockPosition.TOP
                        && panel.floatingStage == null)) {

            mainArea.setTop(topRegion);

        } else {

            mainArea.setTop(null);
        }

        if (panels.values().stream().anyMatch(panel ->
                panel.position == DockPosition.BOTTOM
                        && panel.floatingStage == null)) {

            mainArea.setBottom(bottomRegion);

        } else {

            mainArea.setBottom(null);
        }

        boolean hasRight = panels.values().stream().anyMatch(panel ->
                panel.position == DockPosition.RIGHT
                        && panel.floatingStage == null
        );

        if (hasRight) {

            centerAndRightSplit.getItems().setAll(
                    workspaceNode,
                    rightRegion
            );

            centerAndRightSplit.setDividerPositions(
                    centerRightDivider
            );

        } else {

            centerAndRightSplit.getItems().setAll(
                    workspaceNode
            );
        }

        boolean hasLeft = panels.values().stream().anyMatch(panel ->
                panel.position == DockPosition.LEFT
                        && panel.floatingStage == null
        );

        leftRegion.setVisible(hasLeft);
        leftRegion.setManaged(hasLeft);

        if (hasLeft) {

            leftRegion.setPrefWidth(DEFAULT_LEFT_WIDTH);

            workspaceSplit.setDividerPositions(
                    workspaceLeftDivider
            );

        } else {

            workspaceSplit.setDividerPositions(0.015);
        }

        root.requestLayout();
    }

    private void captureWorkspaceDividerPositions() {

        if (leftRegion.isVisible()) {

            double[] leftPositions =
                    workspaceSplit.getDividerPositions();

            if (leftPositions.length > 0
                    && leftPositions[0] >= 0.08) {

                workspaceLeftDivider = leftPositions[0];
            }
        }

        if (centerAndRightSplit.getItems().size() == 2) {

            double[] rightPositions =
                    centerAndRightSplit.getDividerPositions();

            if (rightPositions.length > 0) {
                centerRightDivider = rightPositions[0];
            }
        }
    }

    private void saveRegionDividerPositions() {

        for (DockPosition position : DockPosition.values()) {

            SplitPane region = regions.get(position);

            if (region.getItems().size() > 1) {

                savedRegionDividers.put(
                        position,
                        region.getDividerPositions()
                );
            }
        }
    }

    private void applyRegionDividerPositions(
            DockPosition position,
            SplitPane region,
            int itemCount
    ) {

        if (itemCount <= 1) {
            return;
        }

        double[] saved = savedRegionDividers.get(position);

        if (saved != null && saved.length == itemCount - 1) {

            region.setDividerPositions(saved);

            return;
        }

        double[] equal = new double[itemCount - 1];

        for (int i = 0; i < equal.length; i++) {
            equal[i] = (i + 1.0) / itemCount;
        }

        region.setDividerPositions(equal);
    }

    // --------------------------------------------------
    // DRAG AND DROP
    // --------------------------------------------------

    private void handleDragOver(
            DropZone zone,
            DragEvent event
    ) {

        Dragboard dragboard = event.getDragboard();

        if (dragboard.hasString()
                && panels.containsKey(dragboard.getString())) {

            event.acceptTransferModes(TransferMode.MOVE);

            zone.setOpacity(1.0);
        }

        event.consume();
    }

    private void handleDrop(
            DropZone zone,
            DragEvent event
    ) {

        Dragboard dragboard = event.getDragboard();

        boolean completed = dragboard.hasString()
                && dockPanel(
                dragboard.getString(),
                zone.position
        );

        event.setDropCompleted(completed);

        event.consume();

        hideDropZones();
    }

    private void showDropZones() {

        dropOverlay.setVisible(true);
        dropOverlay.setManaged(true);

        for (DropZone zone : List.of(
                leftDropZone,
                rightDropZone,
                topDropZone,
                bottomDropZone
        )) {

            zone.setVisible(true);
            zone.setManaged(true);
        }
    }

    private void hideDropZones() {

        dropOverlay.setVisible(false);
        dropOverlay.setManaged(false);

        for (DropZone zone : List.of(
                leftDropZone,
                rightDropZone,
                topDropZone,
                bottomDropZone
        )) {

            zone.setVisible(false);
            zone.setManaged(false);
        }
    }

    private void removePanelFromDockRegions(DockPanel panel) {

        for (SplitPane region : regions.values()) {
            region.getItems().remove(panel.shell);
        }
    }

    // --------------------------------------------------
    // FLOATING WINDOW CLEANUP
    // --------------------------------------------------

    private void closeFloatingStage(DockPanel panel) {

        Stage stage = panel.floatingStage;

        if (stage == null) {
            return;
        }

        panel.floatingStage = null;

        panel.updateFloatingButton();

        stage.setOnCloseRequest(null);
        stage.setOnHidden(null);

        Scene scene = stage.getScene();

        if (scene != null) {
            scene.setRoot(new StackPane());
        }

        stage.hide();
        stage.setScene(null);
    }

    // --------------------------------------------------
    // DOCK PANEL
    // --------------------------------------------------

    private final class DockPanel {

        private final String id;
        private final String title;
        private final Node content;

        private final DockPosition defaultPosition;
        private final int defaultOrder;

        private final VBox shell = new VBox();
        private final HBox titleBar = new HBox(6);
        private final VBox contentHost = new VBox();

        private final Button collapseButton = new Button("−");
        private final Button floatButton = new Button("Float");

        private final MenuButton dockButton =
                new MenuButton("Dock");

        private DockPosition position;
        private DockPosition lastDockPosition;

        private Stage floatingStage;

        private boolean collapsed;

        private int order;

        private DockPanel(
                String id,
                String title,
                Node content,
                DockPosition defaultPosition,
                int order
        ) {

            this.id = id;
            this.title = title;

            this.content = Objects.requireNonNull(
                    content,
                    "Panel content cannot be null."
            );

            this.defaultPosition = defaultPosition;
            this.lastDockPosition = defaultPosition;
            this.position = defaultPosition;

            this.order = order;
            this.defaultOrder = order;

            Label titleLabel = new Label(title);
            titleLabel.setStyle("-fx-font-weight: bold;");

            HBox.setHgrow(
                    titleLabel,
                    Priority.ALWAYS
            );

            collapseButton.setFocusTraversable(false);

            collapseButton.setTooltip(
                    new Tooltip("Collapse panel")
            );

            collapseButton.setOnAction(
                    event -> toggleCollapsed(id)
            );

            floatButton.setFocusTraversable(false);

            floatButton.setTooltip(
                    new Tooltip("Detach panel into a floating window")
            );

            floatButton.setOnAction(event -> {

                if (floatingStage != null
                        && floatingStage.isShowing()) {

                    dockPanel(id, lastDockPosition);

                } else {

                    floatPanel(id);
                }
            });

            for (DockPosition dockPosition : DockPosition.values()) {

                MenuItem item = new MenuItem(
                        "Dock " + titleCase(dockPosition)
                );

                item.setOnAction(
                        event -> dockPanel(id, dockPosition)
                );

                dockButton.getItems().add(item);
            }

            titleBar.setAlignment(Pos.CENTER_LEFT);
            titleBar.setPadding(new Insets(5, 6, 5, 8));

            titleBar.getChildren().setAll(
                    titleLabel,
                    dockButton,
                    floatButton,
                    collapseButton
            );

            titleBar.setStyle(
                    "-fx-background-color: -fx-control-inner-background; " +
                            "-fx-border-color: transparent transparent -fx-box-border transparent;"
            );

            installPanelDragging();

            contentHost.setPadding(new Insets(6));
            contentHost.setFillWidth(true);

            if (this.content instanceof Region region) {

                region.setMaxWidth(Double.MAX_VALUE);
                region.setMaxHeight(Double.MAX_VALUE);
            }

            contentHost.getChildren().setAll(this.content);

            VBox.setVgrow(
                    contentHost,
                    Priority.ALWAYS
            );

            shell.getChildren().setAll(
                    titleBar,
                    contentHost
            );

            shell.setMinSize(150, 100);
            shell.setPrefWidth(320);
            shell.setPrefHeight(Region.USE_COMPUTED_SIZE);
            shell.setMaxHeight(Double.MAX_VALUE);

            shell.setStyle(
                    "-fx-background-color: -fx-control-inner-background; " +
                            "-fx-border-color: -fx-box-border; " +
                            "-fx-border-width: 1;"
            );

            shell.setId("dock-panel-" + id);
        }

        private void installPanelDragging() {

            titleBar.setOnDragDetected(event -> {

                if (event.getTarget() instanceof Button
                        || event.getTarget() instanceof MenuButton) {
                    return;
                }

                Dragboard dragboard =
                        titleBar.startDragAndDrop(TransferMode.MOVE);

                ClipboardContent clipboardContent =
                        new ClipboardContent();

                clipboardContent.putString(id);

                dragboard.setContent(clipboardContent);

                showDropZones();

                event.consume();
            });

            titleBar.setOnDragDone(event -> {

                hideDropZones();

                event.consume();
            });
        }

        private void updateFloatingButton() {

            boolean floating = floatingStage != null;

            floatButton.setText(
                    floating ? "Dock" : "Float"
            );

            floatButton.setTooltip(
                    new Tooltip(
                            floating
                                    ? "Reattach panel to the workspace"
                                    : "Detach panel into a floating window"
                    )
            );
        }

        private void applyCollapsedState() {

            contentHost.setVisible(!collapsed);
            contentHost.setManaged(!collapsed);

            collapseButton.setText(
                    collapsed ? "+" : "−"
            );

            collapseButton.setTooltip(
                    new Tooltip(
                            collapsed ? "Expand panel" : "Collapse panel"
                    )
            );

            applyDockSizing();
        }

        /**
         * Determines preferred dimensions according to the panel's
         * current presentation.
         */
        private void applyDockSizing() {

            shell.setMaxHeight(Double.MAX_VALUE);

            if (floatingStage != null) {

                shell.setMinHeight(100);
                shell.setPrefHeight(Region.USE_COMPUTED_SIZE);
                shell.setMaxHeight(Double.MAX_VALUE);

                return;
            }

            if (collapsed) {

                shell.setMinHeight(36);
                shell.setPrefHeight(40);
                shell.setMaxHeight(42);

                return;
            }

            if (position == DockPosition.TOP
                    || position == DockPosition.BOTTOM) {

                double preferredHeight =
                        calculateEdgePanelHeight(this);

                shell.setMinHeight(
                        Math.min(100.0, preferredHeight)
                );

                shell.setPrefHeight(preferredHeight);
                shell.setMaxHeight(preferredHeight);

                return;
            }

            // LEFT and RIGHT regions are vertically split.
            // They should be allowed to fill their allocated height.
            shell.setMinHeight(100);
            shell.setPrefHeight(Region.USE_COMPUTED_SIZE);
            shell.setMaxHeight(Double.MAX_VALUE);
        }
    }

    // --------------------------------------------------
    // DOCK DROP ZONE
    // --------------------------------------------------

    private static final class DropZone extends StackPane {

        private final DockPosition position;

        private DropZone(
                DockPosition position,
                String label
        ) {

            this.position = position;

            Label labelNode = new Label(label);

            labelNode.setStyle(
                    "-fx-text-fill: white; " +
                            "-fx-font-size: 13px; " +
                            "-fx-font-weight: bold;"
            );

            getChildren().add(labelNode);
        }
    }
}