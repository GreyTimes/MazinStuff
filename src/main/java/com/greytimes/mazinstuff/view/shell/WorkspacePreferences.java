package com.greytimes.mazinstuff.view.shell;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Orientation;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Accordion;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TabPane;
import javafx.scene.control.TitledPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToolBar;
import javafx.scene.layout.BorderPane;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import javafx.util.Duration;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Persists application-wide window and workspace layout preferences.
 *
 * Maze documents and their generation/gameplay settings are deliberately
 * excluded. They remain owned by WorkspaceManager and the .maze file format.
 * Theme colors and presets remain owned by MazeThemeConfig.
 */
public final class WorkspacePreferences {

    private static final Logger LOGGER =
            Logger.getLogger(WorkspacePreferences.class.getName());

    private static final String PREFERENCES_NODE = "workspace-layout";
    private static final String CURRENT_KEY = "current-layout-v1";
    private static final String PREVIOUS_KEY = "previous-layout-v1";
    private static final int SNAPSHOT_VERSION = 1;

    private static final double DEFAULT_WINDOW_WIDTH = 1280.0;
    private static final double DEFAULT_WINDOW_HEIGHT = 840.0;
    private static final double DEFAULT_SIDEBAR_WIDTH = 320.0;
    private static final double MIN_WINDOW_WIDTH = 900.0;
    private static final double MIN_WINDOW_HEIGHT = 600.0;
    private static final double MAX_WINDOW_DIMENSION = 10000.0;
    private static final double MIN_SIDEBAR_WIDTH = 160.0;
    private static final double MAX_SIDEBAR_WIDTH = 900.0;
    private static final int MAX_SNAPSHOT_LENGTH = 7900;

    private final Stage stage;
    private final Scene scene;
    private final DockablePanelManager dockManager;
    private final Preferences preferences;
    private final Timeline saveTimeline;

    private String lastSavedSnapshot;
    private boolean applyingSnapshot;
    private boolean disposed;
    private double normalX;
    private double normalY;
    private double normalWidth = DEFAULT_WINDOW_WIDTH;
    private double normalHeight = DEFAULT_WINDOW_HEIGHT;
    private double lastSidebarWidth = DEFAULT_SIDEBAR_WIDTH;

    private MenuItem restorePreviousItem;

    public WorkspacePreferences(
            Stage stage,
            Scene scene,
            DockablePanelManager dockManager
    ) {
        this.stage = Objects.requireNonNull(stage, "Stage cannot be null.");
        this.scene = Objects.requireNonNull(scene, "Scene cannot be null.");
        this.dockManager = Objects.requireNonNull(
                dockManager,
                "Dock manager cannot be null."
        );

        Preferences node;
        try {
            node = Preferences.userNodeForPackage(
                    WorkspacePreferences.class
            ).node(PREFERENCES_NODE);
        } catch (SecurityException exception) {
            LOGGER.log(
                    Level.WARNING,
                    "Workspace preferences are unavailable; using defaults.",
                    exception
            );
            node = null;
        }
        preferences = node;

        Rectangle2D primaryBounds = Screen.getPrimary().getVisualBounds();
        normalX = primaryBounds.getMinX()
                + (primaryBounds.getWidth() - DEFAULT_WINDOW_WIDTH) / 2.0;
        normalY = primaryBounds.getMinY()
                + (primaryBounds.getHeight() - DEFAULT_WINDOW_HEIGHT) / 2.0;

        installMenuActions();

        // WINDOW_HIDING fires before DockablePanelManager disposes its
        // floating stages, so floating-panel state is still capturable here.
        stage.addEventHandler(
                WindowEvent.WINDOW_HIDING,
                event -> saveNow()
        );

        saveTimeline = new Timeline(
                new KeyFrame(
                        Duration.millis(750),
                        event -> saveNow()
                )
        );
        saveTimeline.setCycleCount(Timeline.INDEFINITE);

        restoreSavedWorkspace();
        saveTimeline.play();
    }

    // ---------------------------------------------------------------------
    // STARTUP / SHUTDOWN
    // ---------------------------------------------------------------------

    private void restoreSavedWorkspace() {
        if (preferences == null) {
            lastSavedSnapshot = null;
            return;
        }

        String encoded;
        try {
            encoded = preferences.get(CURRENT_KEY, null);
        } catch (RuntimeException exception) {
            LOGGER.log(
                    Level.WARNING,
                    "Saved workspace preferences cannot be read; defaults will be used.",
                    exception
            );
            return;
        }
        if (encoded == null || encoded.isBlank()) {
            return;
        }

        Map<String, String> snapshot;
        try {
            snapshot = decodeSnapshot(encoded);
        } catch (IllegalArgumentException exception) {
            LOGGER.log(
                    Level.WARNING,
                    "Saved workspace preferences are invalid; defaults will be used.",
                    exception
            );
            try {
                preferences.remove(CURRENT_KEY);
            } catch (RuntimeException removalException) {
                LOGGER.log(Level.FINE, "Could not remove invalid workspace preferences.", removalException);
            }
            lastSavedSnapshot = null;
            return;
        }

        applyingSnapshot = true;
        try {
            applySnapshot(snapshot);
            lastSavedSnapshot = encoded;
        } catch (RuntimeException exception) {
            LOGGER.log(
                    Level.WARNING,
                    "The saved workspace could not be fully restored; unavailable settings were ignored.",
                    exception
            );
        } finally {
            Platform.runLater(() -> {
                Platform.runLater(() -> {
                    applyingSnapshot = false;
                    saveNow();
                });
            });
        }
    }

    /** Stops automatic writes. A final save is performed on WINDOW_HIDING. */
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        saveTimeline.stop();
    }

    // ---------------------------------------------------------------------
    // AUTOMATIC PERSISTENCE
    // ---------------------------------------------------------------------

    private void saveNow() {
        if (disposed || applyingSnapshot || preferences == null) {
            return;
        }

        try {
            Map<String, String> snapshot = captureSnapshot();
            String encoded = encodeSnapshot(snapshot);

            if (encoded.length() > MAX_SNAPSHOT_LENGTH) {
                LOGGER.warning(
                        "Workspace preferences exceed the safe storage limit; this save was skipped."
                );
                return;
            }

            if (!encoded.equals(lastSavedSnapshot)) {
                preferences.put(CURRENT_KEY, encoded);
                preferences.flush();
                lastSavedSnapshot = encoded;
                updateRestorePreviousMenuItem();
            }
        } catch (BackingStoreException | RuntimeException exception) {
            LOGGER.log(
                    Level.WARNING,
                    "Could not save workspace preferences.",
                    exception
            );
        }
    }

    private Map<String, String> captureSnapshot() {
        Map<String, String> values = new TreeMap<>();
        values.put("version", Integer.toString(SNAPSHOT_VERSION));

        captureNormalWindowBounds();
        values.put("window.x", number(normalX));
        values.put("window.y", number(normalY));
        values.put("window.width", number(normalWidth));
        values.put("window.height", number(normalHeight));
        values.put("window.maximized", Boolean.toString(stage.isMaximized()));

        Node toolbar = findById(scene.getRoot(), "main-toolbar");
        Node statusBar = findById(scene.getRoot(), "status-bar");
        values.put("view.toolbar", Boolean.toString(isVisible(toolbar, true)));
        values.put("view.statusBar", Boolean.toString(isVisible(statusBar, true)));

        SplitPane outerSplit = dockManager.getWorkspaceSplit();
        SplitPane leftRegion = getLeftRegion();
        boolean sidebarVisible = leftRegion != null
                && leftRegion.isVisible()
                && leftRegion.isManaged();
        values.put("view.sidebar", Boolean.toString(sidebarVisible));
        values.put("view.sidebarWidth", number(readSidebarWidth()));
        values.put("view.outerDivider", encodeDoubles(
                outerSplit.getDividerPositions()
        ));

        Accordion accordion = findAccordion();
        TitledPane expandedPane = accordion == null
                ? null
                : accordion.getExpandedPane();
        values.put(
                "view.sidebarSection",
                expandedPane == null ? "" : safeText(expandedPane.getText())
        );

        ToggleButton themeToggle = findThemeToggle();
        if (themeToggle != null) {
            values.put(
                    "view.darkTheme",
                    Boolean.toString(themeToggle.isSelected())
            );
        }

        captureDocumentWorkspace(values);
        captureDockingLayout(values);

        return values;
    }

    private void captureNormalWindowBounds() {
        if (stage.isMaximized() || stage.isFullScreen()) {
            return;
        }

        double x = stage.getX();
        double y = stage.getY();
        double width = stage.getWidth();
        double height = stage.getHeight();

        if (isValidWindowBounds(width, height)) {
            normalWidth = width;
            normalHeight = height;
            if (Double.isFinite(x)) {
                normalX = x;
            }
            if (Double.isFinite(y)) {
                normalY = y;
            }
        }
    }

    private void captureDocumentWorkspace(Map<String, String> values) {
        SplitPane splitPane = findDocumentSplitPane();
        boolean split = splitPane != null;
        values.put("documentWorkspace.split", Boolean.toString(split));

        if (split) {
            values.put(
                    "documentWorkspace.orientation",
                    splitPane.getOrientation().name()
            );
            values.put(
                    "documentWorkspace.dividers",
                    encodeDoubles(splitPane.getDividerPositions())
            );
        }

        List<Node> panes = findAllById(scene.getRoot(), "workspace-pane");
        int activeIndex = -1;
        for (int i = 0; i < panes.size(); i++) {
            if (panes.get(i).getStyle() != null
                    && panes.get(i).getStyle().contains("#3b82f6")) {
                activeIndex = i;
                break;
            }
        }
        values.put("documentWorkspace.activePane", Integer.toString(activeIndex));
    }

    private void captureDockingLayout(Map<String, String> values) {
        List<String> ids = dockManager.getPanelIds();
        values.put("docking.panelCount", Integer.toString(ids.size()));

        for (String id : ids) {
            String prefix = "docking.panel." + id + ".";
            boolean floating = dockManager.isFloating(id);
            DockablePanelManager.DockPosition position = dockManager.getDockPosition(id);
            if (position == null) {
                position = DockablePanelManager.DockPosition.LEFT;
            }

            values.put(prefix + "position", position.name());
            values.put(prefix + "floating", Boolean.toString(floating));
            values.put(prefix + "collapsed", Boolean.toString(dockManager.isCollapsed(id)));

            if (floating) {
                Stage floatingStage = dockManager.getFloatingStage(id);
                if (floatingStage != null) {
                    values.put(prefix + "floatX", number(floatingStage.getX()));
                    values.put(prefix + "floatY", number(floatingStage.getY()));
                    values.put(prefix + "floatWidth", number(floatingStage.getWidth()));
                    values.put(prefix + "floatHeight", number(floatingStage.getHeight()));
                }
            }
        }

        values.put("docking.region.left", encodeRegionDividers(
                getRegion(DockablePanelManager.DockPosition.LEFT)
        ));
        values.put("docking.region.right", encodeRegionDividers(
                getRegion(DockablePanelManager.DockPosition.RIGHT)
        ));
        values.put("docking.region.top", encodeRegionDividers(
                getRegion(DockablePanelManager.DockPosition.TOP)
        ));
        values.put("docking.region.bottom", encodeRegionDividers(
                getRegion(DockablePanelManager.DockPosition.BOTTOM)
        ));
        values.put("docking.rightSideDivider", encodeDoubles(
                getCenterRightSplit() == null
                        ? new double[0]
                        : getCenterRightSplit().getDividerPositions()
        ));
        values.put("docking.topHeight", number(readDockRegionHeight(
                DockablePanelManager.DockPosition.TOP,
                190.0
        )));
        values.put("docking.bottomHeight", number(readDockRegionHeight(
                DockablePanelManager.DockPosition.BOTTOM,
                190.0
        )));
    }

    // ---------------------------------------------------------------------
    // RESTORATION
    // ---------------------------------------------------------------------

    private void applySnapshot(Map<String, String> values) {
        restoreWindow(values);
        restoreDocking(values);
        restoreDocumentWorkspace(values);

        setNodeVisible(
                findById(scene.getRoot(), "main-toolbar"),
                parseBoolean(values.get("view.toolbar"), true)
        );
        setNodeVisible(
                findById(scene.getRoot(), "status-bar"),
                parseBoolean(values.get("view.statusBar"), true)
        );

        String sectionName = values.getOrDefault("view.sidebarSection", "");
        Accordion accordion = findAccordion();
        if (accordion != null && !sectionName.isBlank()) {
            for (TitledPane pane : accordion.getPanes()) {
                if (sectionName.equals(pane.getText())) {
                    accordion.setExpandedPane(pane);
                    break;
                }
            }
        }

        String darkTheme = values.get("view.darkTheme");
        if (darkTheme != null) {
            restoreTheme(parseBoolean(darkTheme, false));
        }

        boolean sidebarVisible = parseBoolean(values.get("view.sidebar"), true);
        double sidebarWidth = parseDouble(
                values.get("view.sidebarWidth"),
                DEFAULT_SIDEBAR_WIDTH
        );
        if (isValidSidebarWidth(sidebarWidth)) {
            lastSidebarWidth = sidebarWidth;
        }

        String outerDivider = values.get("view.outerDivider");
        restoreDockDividers(values, outerDivider, sidebarVisible, sidebarWidth);
        syncVisibilityMenuItems();
        updateRestorePreviousMenuItem();
    }

    private void restoreWindow(Map<String, String> values) {
        double width = parseDouble(values.get("window.width"), DEFAULT_WINDOW_WIDTH);
        double height = parseDouble(values.get("window.height"), DEFAULT_WINDOW_HEIGHT);
        double x = parseDouble(values.get("window.x"), Double.NaN);
        double y = parseDouble(values.get("window.y"), Double.NaN);
        boolean maximized = parseBoolean(values.get("window.maximized"), false);

        if (!isValidWindowBounds(width, height)) {
            width = DEFAULT_WINDOW_WIDTH;
            height = DEFAULT_WINDOW_HEIGHT;
        }

        if (!isValidWindowPosition(x, y, width, height)) {
            Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
            x = bounds.getMinX() + (bounds.getWidth() - width) / 2.0;
            y = bounds.getMinY() + (bounds.getHeight() - height) / 2.0;
        }

        normalX = x;
        normalY = y;
        normalWidth = width;
        normalHeight = height;

        stage.setMaximized(false);
        stage.setWidth(width);
        stage.setHeight(height);
        stage.setX(x);
        stage.setY(y);
        stage.setMaximized(maximized);
    }

    private void restoreDocking(Map<String, String> values) {
        dockManager.restoreDefaultLayout();

        for (String id : dockManager.getPanelIds()) {
            String prefix = "docking.panel." + id + ".";
            DockablePanelManager.DockPosition position = parseDockPosition(
                    values.get(prefix + "position")
            );
            if (position == null) {
                continue;
            }

            dockManager.dockPanel(id, position);
            dockManager.setCollapsed(
                    id,
                    parseBoolean(values.get(prefix + "collapsed"), false)
            );

            if (parseBoolean(values.get(prefix + "floating"), false)) {
                dockManager.floatPanel(id);
                restoreFloatingBounds(id, values, prefix);
            }
        }
    }

    private void restoreFloatingBounds(
            String id,
            Map<String, String> values,
            String prefix
    ) {
        Platform.runLater(() -> {
            Stage floatingStage = dockManager.getFloatingStage(id);
            if (floatingStage == null) {
                return;
            }

            double width = parseDouble(values.get(prefix + "floatWidth"), 420.0);
            double height = parseDouble(values.get(prefix + "floatHeight"), 320.0);
            double x = parseDouble(values.get(prefix + "floatX"), Double.NaN);
            double y = parseDouble(values.get(prefix + "floatY"), Double.NaN);

            if (!isValidFloatingBounds(width, height)) {
                return;
            }
            if (!isValidVisiblePosition(x, y, width, height)) {
                Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
                x = bounds.getMinX() + (bounds.getWidth() - width) / 2.0;
                y = bounds.getMinY() + (bounds.getHeight() - height) / 2.0;
            }

            floatingStage.setWidth(width);
            floatingStage.setHeight(height);
            floatingStage.setX(x);
            floatingStage.setY(y);
        });
    }

    private void restoreDocumentWorkspace(Map<String, String> values) {
        boolean shouldSplit = parseBoolean(
                values.get("documentWorkspace.split"),
                false
        );
        Orientation orientation = Orientation.HORIZONTAL;
        try {
            orientation = Orientation.valueOf(
                    values.getOrDefault(
                            "documentWorkspace.orientation",
                            Orientation.HORIZONTAL.name()
                    )
            );
        } catch (IllegalArgumentException ignored) {
            // An unsupported orientation falls back to the standard side-by-side layout.
        }

        ToolBar splitToolbar = findToolBar("split-workspace-toolbar");
        Button splitRight = findButton(splitToolbar, "Split Right");
        Button splitDown = findButton(splitToolbar, "Split Down");
        Button closePane = findButton(splitToolbar, "Close Active Pane");

        SplitPane currentSplit = findDocumentSplitPane();
        if (!shouldSplit) {
            while (currentSplit != null && closePane != null) {
                closePane.fire();
                currentSplit = findDocumentSplitPane();
            }
            return;
        }

        Button requestedSplit = orientation == Orientation.VERTICAL
                ? splitDown
                : splitRight;
        if (requestedSplit == null) {
            return;
        }

        if (currentSplit == null
                || currentSplit.getOrientation() != orientation) {
            requestedSplit.fire();
        }

        String dividerText = values.get("documentWorkspace.dividers");
        int activePaneIndex = parseInteger(
                values.get("documentWorkspace.activePane"),
                0
        );

        Platform.runLater(() -> Platform.runLater(() -> {
            SplitPane split = findDocumentSplitPane();
            if (split != null) {
                double[] dividers = parseDividerPositions(
                        dividerText,
                        split.getDividers().size()
                );
                if (dividers != null) {
                    split.setDividerPositions(dividers);
                }
            }
            focusWorkspacePane(activePaneIndex);
        }));
    }

    private void restoreDockDividers(
            Map<String, String> values,
            String outerDivider,
            boolean sidebarVisible,
            double sidebarWidth
    ) {
        Platform.runLater(() -> Platform.runLater(() -> {
            SplitPane outer = dockManager.getWorkspaceSplit();
            SplitPane left = getLeftRegion();

            if (sidebarVisible) {
                dockManager.expandLeftDock();
                if (left != null && !left.getItems().isEmpty()) {
                    left.setVisible(true);
                    left.setManaged(true);
                }
            } else if (left != null) {
                left.setVisible(false);
                left.setManaged(false);
            }

            if (sidebarVisible && outer.getWidth() > 0
                    && isValidSidebarWidth(sidebarWidth)) {
                outer.setDividerPositions(
                        clamp(sidebarWidth / outer.getWidth(), 0.12, 0.58)
                );
            } else if (!sidebarVisible && outer.getItems().size() > 1) {
                outer.setDividerPositions(0.015);
            } else {
                double[] positions = parseDividerPositions(
                        outerDivider,
                        outer.getDividers().size()
                );
                if (positions != null && sidebarVisible) {
                    outer.setDividerPositions(positions);
                }
            }

            applyRegionDivider(
                    DockablePanelManager.DockPosition.LEFT,
                    values.get("docking.region.left")
            );
            applyRegionDivider(
                    DockablePanelManager.DockPosition.RIGHT,
                    values.get("docking.region.right")
            );
            applyRegionDivider(
                    DockablePanelManager.DockPosition.TOP,
                    values.get("docking.region.top")
            );
            applyRegionDivider(
                    DockablePanelManager.DockPosition.BOTTOM,
                    values.get("docking.region.bottom")
            );

            SplitPane centerRight = getCenterRightSplit();
            if (centerRight != null) {
                double[] rightDivider = parseDividerPositions(
                        values.get("docking.rightSideDivider"),
                        centerRight.getDividers().size()
                );
                if (rightDivider != null) {
                    centerRight.setDividerPositions(rightDivider);
                }
            }

            applyDockRegionHeight(
                    DockablePanelManager.DockPosition.TOP,
                    values.get("docking.topHeight")
            );
            applyDockRegionHeight(
                    DockablePanelManager.DockPosition.BOTTOM,
                    values.get("docking.bottomHeight")
            );
            syncVisibilityMenuItems();
        }));
    }

    private void applyRegionDivider(
            DockablePanelManager.DockPosition position,
            String encoded
    ) {
        SplitPane region = getRegion(position);
        if (region == null) {
            return;
        }
        double[] positions = parseDividerPositions(
                encoded,
                region.getDividers().size()
        );
        if (positions != null) {
            region.setDividerPositions(positions);
        }
    }

    private void focusWorkspacePane(int index) {
        List<Node> panes = findAllById(scene.getRoot(), "workspace-pane");
        if (index < 0 || index >= panes.size()) {
            return;
        }
        Node tabPaneNode = findFirstInstance(panes.get(index), TabPane.class);
        if (tabPaneNode instanceof TabPane tabPane) {
            tabPane.requestFocus();
        }
    }

    private void syncVisibilityMenuItems() {
        MenuBar menuBar = findMenuBar();
        Menu viewMenu = findMenu(menuBar, "View");
        SplitPane left = getLeftRegion();
        MenuItem sidebar = findMenuItem(viewMenu, "Show Sidebar");
        if (sidebar instanceof CheckMenuItem checkItem) {
            checkItem.setSelected(
                    left != null && left.isVisible() && left.isManaged()
            );
        }
        MenuItem toolbar = findMenuItem(viewMenu, "Show Toolbar");
        if (toolbar instanceof CheckMenuItem checkItem) {
            checkItem.setSelected(isVisible(
                    findById(scene.getRoot(), "main-toolbar"),
                    true
            ));
        }
        MenuItem statusBar = findMenuItem(viewMenu, "Show Status Bar");
        if (statusBar instanceof CheckMenuItem checkItem) {
            checkItem.setSelected(isVisible(
                    findById(scene.getRoot(), "status-bar"),
                    true
            ));
        }
    }

    // ---------------------------------------------------------------------
    // RESET / RESTORE PREVIOUS
    // ---------------------------------------------------------------------

    private void resetWorkspace() {
        String current = null;
        try {
            current = encodeSnapshot(captureSnapshot());
            if (preferences != null) {
                preferences.put(PREVIOUS_KEY, current);
                preferences.flush();
            }
        } catch (BackingStoreException | RuntimeException exception) {
            LOGGER.log(Level.WARNING, "Could not save the previous workspace before reset.", exception);
        }

        applyingSnapshot = true;
        try {
            dockManager.restoreDefaultLayout();
            resetDocumentWorkspace();

            setNodeVisible(findById(scene.getRoot(), "main-toolbar"), true);
            setNodeVisible(findById(scene.getRoot(), "status-bar"), true);

            SplitPane left = getLeftRegion();
            if (left != null) {
                left.setVisible(true);
                left.setManaged(true);
            }
            dockManager.expandLeftDock();

            Accordion accordion = findAccordion();
            if (accordion != null) {
                for (TitledPane pane : accordion.getPanes()) {
                    if ("Maze Editor".equals(pane.getText())) {
                        accordion.setExpandedPane(pane);
                        break;
                    }
                }
            }

            restoreDefaultWindowBounds();
            syncVisibilityMenuItems();
        } finally {
            Platform.runLater(() -> Platform.runLater(() -> {
                SplitPane outer = dockManager.getWorkspaceSplit();
                if (outer.getWidth() > 0) {
                    outer.setDividerPositions(
                            clamp(DEFAULT_SIDEBAR_WIDTH / outer.getWidth(), 0.12, 0.58)
                    );
                }
                syncVisibilityMenuItems();
                applyingSnapshot = false;
                lastSavedSnapshot = null;
                saveNow();
                updateRestorePreviousMenuItem();
            }));
        }
    }

    private void restorePreviousWorkspace() {
        if (preferences == null) {
            return;
        }

        String previousEncoded;
        try {
            previousEncoded = preferences.get(PREVIOUS_KEY, null);
        } catch (RuntimeException exception) {
            LOGGER.log(Level.WARNING, "The previous workspace snapshot cannot be read.", exception);
            return;
        }
        if (previousEncoded == null || previousEncoded.isBlank()) {
            return;
        }

        Map<String, String> previous;
        try {
            previous = decodeSnapshot(previousEncoded);
        } catch (IllegalArgumentException exception) {
            LOGGER.log(Level.WARNING, "The previous workspace snapshot is invalid.", exception);
            try {
                preferences.remove(PREVIOUS_KEY);
            } catch (RuntimeException removalException) {
                LOGGER.log(Level.FINE, "Could not remove the invalid previous workspace snapshot.", removalException);
            }
            updateRestorePreviousMenuItem();
            return;
        }

        String currentEncoded;
        try {
            currentEncoded = encodeSnapshot(captureSnapshot());
            preferences.put(PREVIOUS_KEY, currentEncoded);
            preferences.flush();
        } catch (BackingStoreException | RuntimeException exception) {
            LOGGER.log(Level.WARNING, "Could not preserve the current workspace snapshot.", exception);
            return;
        }

        applyingSnapshot = true;
        try {
            applySnapshot(previous);
        } catch (RuntimeException exception) {
            LOGGER.log(Level.WARNING, "Could not restore the previous workspace.", exception);
        } finally {
            Platform.runLater(() -> Platform.runLater(() -> {
                applyingSnapshot = false;
                lastSavedSnapshot = null;
                saveNow();
                updateRestorePreviousMenuItem();
            }));
        }
    }

    private void resetDocumentWorkspace() {
        ToolBar splitToolbar = findToolBar("split-workspace-toolbar");
        Button closePane = findButton(splitToolbar, "Close Active Pane");
        SplitPane split = findDocumentSplitPane();
        while (split != null && closePane != null) {
            closePane.fire();
            split = findDocumentSplitPane();
        }
    }

    private void restoreDefaultWindowBounds() {
        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        double x = bounds.getMinX()
                + (bounds.getWidth() - DEFAULT_WINDOW_WIDTH) / 2.0;
        double y = bounds.getMinY()
                + (bounds.getHeight() - DEFAULT_WINDOW_HEIGHT) / 2.0;

        stage.setMaximized(false);
        stage.setWidth(DEFAULT_WINDOW_WIDTH);
        stage.setHeight(DEFAULT_WINDOW_HEIGHT);
        stage.setX(x);
        stage.setY(y);

        normalX = x;
        normalY = y;
        normalWidth = DEFAULT_WINDOW_WIDTH;
        normalHeight = DEFAULT_WINDOW_HEIGHT;
        lastSidebarWidth = DEFAULT_SIDEBAR_WIDTH;
    }

    // ---------------------------------------------------------------------
    // MENU INTEGRATION
    // ---------------------------------------------------------------------

    private void installMenuActions() {
        MenuBar menuBar = findMenuBar();
        if (menuBar == null) {
            return;
        }

        Menu viewMenu = findMenu(menuBar, "View");
        MenuItem sidebarItem = findMenuItem(viewMenu, "Show Sidebar");
        if (sidebarItem instanceof CheckMenuItem checkItem) {
            SplitPane left = getLeftRegion();
            checkItem.setSelected(
                    left != null && left.isVisible() && left.isManaged()
            );
            checkItem.setOnAction(event ->
                    setSidebarVisible(checkItem.isSelected())
            );
        }

        Menu windowMenu = findMenu(menuBar, "Window");
        MenuItem resetItem = findMenuItem(windowMenu, "Reset Workspace");
        if (resetItem != null) {
            resetItem.setOnAction(event -> resetWorkspace());
        }

        Menu workspaceMenu = findMenu(menuBar, "Workspace");
        MenuItem restoreDefaultItem = findMenuItem(
                workspaceMenu,
                "Restore Default Workspace"
        );
        if (restoreDefaultItem != null) {
            restoreDefaultItem.setOnAction(event -> resetWorkspace());
        }

        if (windowMenu != null) {
            restorePreviousItem = findMenuItem(
                    windowMenu,
                    "Restore Previous Workspace"
            );
            if (restorePreviousItem == null) {
                restorePreviousItem = new MenuItem("Restore Previous Workspace");
                restorePreviousItem.setOnAction(
                        event -> restorePreviousWorkspace()
                );
                windowMenu.getItems().add(restorePreviousItem);
            }
            updateRestorePreviousMenuItem();
        }
    }

    private void setSidebarVisible(boolean visible) {
        SplitPane left = getLeftRegion();
        if (left == null) {
            return;
        }

        if (visible) {
            dockManager.expandLeftDock();
            left.setVisible(true);
            left.setManaged(true);
            Platform.runLater(() -> {
                SplitPane outer = dockManager.getWorkspaceSplit();
                if (outer.getWidth() > 0 && isValidSidebarWidth(lastSidebarWidth)) {
                    outer.setDividerPositions(
                            clamp(lastSidebarWidth / outer.getWidth(), 0.12, 0.58)
                    );
                }
            });
        } else {
            double measuredWidth = left.getWidth();
            if (isValidSidebarWidth(measuredWidth)) {
                lastSidebarWidth = measuredWidth;
            }
            left.setVisible(false);
            left.setManaged(false);
            if (dockManager.getWorkspaceSplit().getItems().size() > 1) {
                dockManager.getWorkspaceSplit().setDividerPositions(0.015);
            }
        }

        syncVisibilityMenuItems();
    }

    private void updateRestorePreviousMenuItem() {
        if (restorePreviousItem == null) {
            return;
        }
        boolean available = false;
        if (preferences != null) {
            try {
                available = preferences.get(PREVIOUS_KEY, null) != null;
            } catch (RuntimeException exception) {
                LOGGER.log(Level.FINE, "Could not inspect the previous workspace snapshot.", exception);
            }
        }
        restorePreviousItem.setDisable(!available);
    }

    // ---------------------------------------------------------------------
    // NODE / DOCK LOOKUPS
    // ---------------------------------------------------------------------

    private MenuBar findMenuBar() {
        Node node = findFirstInstance(scene.getRoot(), MenuBar.class);
        return node instanceof MenuBar menuBar ? menuBar : null;
    }

    private Accordion findAccordion() {
        Node node = findByIdInWorkspaceWindows("sidebar-navigation");
        return node instanceof Accordion accordion ? accordion : null;
    }

    private Node findByIdInWorkspaceWindows(String id) {
        Node node = findById(scene.getRoot(), id);
        if (node != null) {
            return node;
        }
        for (String panelId : dockManager.getPanelIds()) {
            Stage floatingStage = dockManager.getFloatingStage(panelId);
            if (floatingStage == null || floatingStage.getScene() == null) {
                continue;
            }
            node = findById(floatingStage.getScene().getRoot(), id);
            if (node != null) {
                return node;
            }
        }
        return null;
    }

    private ToggleButton findThemeToggle() {
        Accordion accordion = findAccordion();
        if (accordion == null) {
            return null;
        }
        for (TitledPane pane : accordion.getPanes()) {
            if (!"Appearance".equals(pane.getText())) {
                continue;
            }
            Node content = pane.getContent();
            if (content instanceof ScrollPane scrollPane) {
                content = scrollPane.getContent();
            }
            Node toggle = findThemeToggleIn(content);
            if (toggle instanceof ToggleButton themeToggle) {
                return themeToggle;
            }
        }
        return null;
    }

    private static Node findThemeToggleIn(Node root) {
        if (root == null) {
            return null;
        }
        if (root instanceof ToggleButton toggle) {
            String text = toggle.getText();
            if (text != null && text.startsWith("Theme:")) {
                return toggle;
            }
        }
        if (root instanceof ScrollPane scrollPane) {
            return findThemeToggleIn(scrollPane.getContent());
        }
        if (root instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Node found = findThemeToggleIn(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private void restoreTheme(boolean dark) {
        ToggleButton toggle = findThemeToggle();
        if (toggle == null || toggle.isSelected() == dark) {
            return;
        }
        toggle.setSelected(dark);
        if (toggle.getOnAction() != null) {
            toggle.getOnAction().handle(new ActionEvent(toggle, null));
        }
    }

    private SplitPane findDocumentSplitPane() {
        Node node = findById(scene.getRoot(), "document-workspace-split-pane");
        return node instanceof SplitPane splitPane ? splitPane : null;
    }

    private ToolBar findToolBar(String id) {
        Node node = findById(scene.getRoot(), id);
        return node instanceof ToolBar toolBar ? toolBar : null;
    }

    private static Button findButton(ToolBar toolBar, String text) {
        if (toolBar == null) {
            return null;
        }
        for (Node node : toolBar.getItems()) {
            if (node instanceof Button button && text.equals(button.getText())) {
                return button;
            }
        }
        return null;
    }

    private SplitPane getLeftRegion() {
        List<Node> items = dockManager.getWorkspaceSplit().getItems();
        return !items.isEmpty() && items.get(0) instanceof SplitPane splitPane
                ? splitPane
                : null;
    }

    private SplitPane getRegion(DockablePanelManager.DockPosition position) {
        SplitPane outer = dockManager.getWorkspaceSplit();
        if (outer.getItems().size() < 2
                || !(outer.getItems().get(1) instanceof BorderPane mainArea)) {
            return position == DockablePanelManager.DockPosition.LEFT
                    ? getLeftRegion()
                    : null;
        }

        return switch (position) {
            case LEFT -> getLeftRegion();
            case TOP -> mainArea.getTop() instanceof SplitPane split ? split : null;
            case BOTTOM -> mainArea.getBottom() instanceof SplitPane split ? split : null;
            case RIGHT -> {
                if (mainArea.getCenter() instanceof SplitPane centerRight
                        && centerRight.getItems().size() > 1
                        && centerRight.getItems().get(1) instanceof SplitPane right) {
                    yield right;
                }
                yield null;
            }
        };
    }

    private SplitPane getCenterRightSplit() {
        SplitPane outer = dockManager.getWorkspaceSplit();
        if (outer.getItems().size() < 2
                || !(outer.getItems().get(1) instanceof BorderPane mainArea)
                || !(mainArea.getCenter() instanceof SplitPane centerRight)) {
            return null;
        }
        return centerRight;
    }

    private double readDockRegionHeight(
            DockablePanelManager.DockPosition position,
            double fallback
    ) {
        SplitPane region = getRegion(position);
        if (region == null) {
            return fallback;
        }
        double height = region.getHeight();
        if (Double.isFinite(height) && height >= 100.0 && height <= 900.0) {
            return height;
        }
        height = region.getPrefHeight();
        return Double.isFinite(height) && height >= 100.0 && height <= 900.0
                ? height
                : fallback;
    }

    private void applyDockRegionHeight(
            DockablePanelManager.DockPosition position,
            String encodedHeight
    ) {
        SplitPane region = getRegion(position);
        if (region == null) {
            return;
        }
        double height = parseDouble(encodedHeight, Double.NaN);
        if (Double.isFinite(height) && height >= 100.0 && height <= 900.0) {
            region.setPrefHeight(height);
        }
    }

    private double readSidebarWidth() {
        SplitPane left = getLeftRegion();
        if (left != null) {
            double width = left.getWidth();
            if (isValidSidebarWidth(width)) {
                lastSidebarWidth = width;
                return width;
            }
            width = left.getPrefWidth();
            if (isValidSidebarWidth(width)) {
                lastSidebarWidth = width;
                return width;
            }
        }
        return lastSidebarWidth;
    }

    private String encodeRegionDividers(SplitPane region) {
        return region == null ? "" : encodeDoubles(region.getDividerPositions());
    }

    // ---------------------------------------------------------------------
    // MENU HELPERS
    // ---------------------------------------------------------------------

    private static Menu findMenu(MenuBar menuBar, String title) {
        if (menuBar == null) {
            return null;
        }
        for (Menu menu : menuBar.getMenus()) {
            if (title.equals(menu.getText())) {
                return menu;
            }
        }
        return null;
    }

    private static MenuItem findMenuItem(Menu menu, String title) {
        if (menu == null) {
            return null;
        }
        for (MenuItem item : menu.getItems()) {
            if (title.equals(item.getText())) {
                return item;
            }
            if (item instanceof Menu nested) {
                MenuItem found = findMenuItem(nested, title);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    // ---------------------------------------------------------------------
    // TREE HELPERS
    // ---------------------------------------------------------------------

    private static Node findById(Node root, String id) {
        if (root == null) {
            return null;
        }
        if (id.equals(root.getId())) {
            return root;
        }
        if (root instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Node found = findById(child, id);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static List<Node> findAllById(Node root, String id) {
        List<Node> result = new ArrayList<>();
        collectById(root, id, result);
        return result;
    }

    private static void collectById(Node root, String id, List<Node> result) {
        if (root == null) {
            return;
        }
        if (id.equals(root.getId())) {
            result.add(root);
        }
        if (root instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collectById(child, id, result);
            }
        }
    }

    private static Node findFirstInstance(Node root, Class<?> type) {
        if (root == null) {
            return null;
        }
        if (type.isInstance(root)) {
            return root;
        }
        if (root instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Node found = findFirstInstance(child, type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    // ---------------------------------------------------------------------
    // SNAPSHOT CODEC / VALIDATION
    // ---------------------------------------------------------------------

    static String encodeSnapshot(Map<String, String> values) {
        Objects.requireNonNull(values, "Snapshot values cannot be null.");
        if (values.size() > 128) {
            throw new IllegalArgumentException("Too many workspace preference entries.");
        }

        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(bytes)) {
                output.writeInt(SNAPSHOT_VERSION);
                TreeMap<String, String> sorted = new TreeMap<>(values);
                output.writeInt(sorted.size());
                for (Map.Entry<String, String> entry : sorted.entrySet()) {
                    output.writeUTF(entry.getKey());
                    output.writeUTF(entry.getValue() == null ? "" : entry.getValue());
                }
            }
            return Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(bytes.toByteArray());
        } catch (IOException exception) {
            throw new IllegalArgumentException("Could not encode workspace preferences.", exception);
        }
    }

    static Map<String, String> decodeSnapshot(String encoded) {
        if (encoded == null || encoded.isBlank() || encoded.length() > MAX_SNAPSHOT_LENGTH) {
            throw new IllegalArgumentException("Workspace preference snapshot is empty or too large.");
        }

        try {
            byte[] bytes = Base64.getUrlDecoder().decode(encoded);
            try (DataInputStream input = new DataInputStream(
                    new ByteArrayInputStream(bytes)
            )) {
                int version = input.readInt();
                if (version != SNAPSHOT_VERSION) {
                    throw new IllegalArgumentException(
                            "Unsupported workspace preference version: " + version
                    );
                }

                int count = input.readInt();
                if (count < 0 || count > 128) {
                    throw new IllegalArgumentException("Invalid workspace preference entry count.");
                }

                Map<String, String> values = new LinkedHashMap<>();
                for (int i = 0; i < count; i++) {
                    String key = input.readUTF();
                    String value = input.readUTF();
                    if (key.isBlank() || values.putIfAbsent(key, value) != null) {
                        throw new IllegalArgumentException("Invalid or duplicated workspace preference key.");
                    }
                }
                if (input.available() != 0) {
                    throw new IllegalArgumentException("Unexpected trailing workspace preference data.");
                }
                return values;
            }
        } catch (IOException | IllegalArgumentException exception) {
            if (exception instanceof IllegalArgumentException illegalArgumentException) {
                throw illegalArgumentException;
            }
            throw new IllegalArgumentException("Workspace preference snapshot is corrupt.", exception);
        }
    }

    static double[] parseDividerPositions(String encoded, int expectedCount) {
        if (encoded == null || expectedCount < 1) {
            return null;
        }
        String[] parts = encoded.split(",");
        if (parts.length != expectedCount) {
            return null;
        }

        double[] positions = new double[parts.length];
        double previous = 0.0;
        for (int i = 0; i < parts.length; i++) {
            double value = parseDouble(parts[i], Double.NaN);
            if (!Double.isFinite(value)
                    || value < 0.05
                    || value > 0.95
                    || value <= previous) {
                return null;
            }
            positions[i] = value;
            previous = value;
        }
        return positions;
    }

    static boolean isValidWindowBounds(double width, double height) {
        return Double.isFinite(width)
                && Double.isFinite(height)
                && width >= MIN_WINDOW_WIDTH
                && height >= MIN_WINDOW_HEIGHT
                && width <= MAX_WINDOW_DIMENSION
                && height <= MAX_WINDOW_DIMENSION;
    }

    private static boolean isValidWindowPosition(
            double x,
            double y,
            double width,
            double height
    ) {
        return isValidWindowBounds(width, height)
                && isValidVisiblePosition(x, y, width, height);
    }

    private static boolean isValidFloatingBounds(double width, double height) {
        return Double.isFinite(width)
                && Double.isFinite(height)
                && width >= 280.0
                && height >= 180.0
                && width <= 4000.0
                && height <= 4000.0;
    }

    private static boolean isValidVisiblePosition(
            double x,
            double y,
            double width,
            double height
    ) {
        if (!Double.isFinite(x) || !Double.isFinite(y)
                || !Double.isFinite(width) || !Double.isFinite(height)
                || width <= 0.0 || height <= 0.0) {
            return false;
        }
        return !Screen.getScreensForRectangle(x, y, width, height).isEmpty();
    }

    private static boolean isValidSidebarWidth(double width) {
        return Double.isFinite(width)
                && width >= MIN_SIDEBAR_WIDTH
                && width <= MAX_SIDEBAR_WIDTH;
    }

    private static String encodeDoubles(double[] values) {
        if (values == null || values.length == 0) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (double value : values) {
            if (!Double.isFinite(value)) {
                return "";
            }
            if (!builder.isEmpty()) {
                builder.append(',');
            }
            builder.append(value);
        }
        return builder.toString();
    }

    private static double parseDouble(String value, double fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            double parsed = Double.parseDouble(value);
            return Double.isFinite(parsed) ? parsed : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static int parseInteger(String value, int fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static boolean parseBoolean(String value, boolean fallback) {
        if (value == null) {
            return fallback;
        }
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value)) {
            return false;
        }
        return fallback;
    }

    private static DockablePanelManager.DockPosition parseDockPosition(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return DockablePanelManager.DockPosition.valueOf(value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static String number(double value) {
        return Double.toString(value);
    }

    private static String safeText(String value) {
        return value == null ? "" : value;
    }

    private static boolean isVisible(Node node, boolean fallback) {
        return node == null ? fallback : node.isVisible() && node.isManaged();
    }

    private static void setNodeVisible(Node node, boolean visible) {
        if (node == null) {
            return;
        }
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}