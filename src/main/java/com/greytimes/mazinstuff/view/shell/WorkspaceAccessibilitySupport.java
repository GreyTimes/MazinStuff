package com.greytimes.mazinstuff.view.shell;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.value.ChangeListener;
import javafx.collections.ListChangeListener;
import javafx.geometry.Orientation;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.Slider;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.stage.PopupWindow;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Adds keyboard navigation and accessibility metadata to the existing
 * workspace without replacing its layout, theme, menu bar, or toolbars.
 *
 * Window dimensions use the screen's visual bounds. JavaFX reports those
 * bounds relative to the screen output scale, so this class deliberately
 * does not apply a second DPI multiplier to controls or layout dimensions.
 */
public final class WorkspaceAccessibilitySupport {

    private static final String STYLESHEET = "/workspace-accessibility.css";
    private static final String SCENE_INSTALLED_KEY =
            WorkspaceAccessibilitySupport.class.getName() + ".installed";
    private static final Object NODE_INSTALLED_KEY =
            WorkspaceAccessibilitySupport.class.getName() + ".nodeInstalled";
    private static final Object SPLIT_TRACKED_CHILDREN_KEY =
            WorkspaceAccessibilitySupport.class.getName() + ".splitTrackedChildren";

    private static final double PREFERRED_MIN_WIDTH = 900.0;
    private static final double PREFERRED_MIN_HEIGHT = 600.0;
    private static final double INITIAL_WIDTH = 1280.0;
    private static final double INITIAL_HEIGHT = 840.0;

    private WorkspaceAccessibilitySupport() {
    }

    /**
     * Installs accessibility support for the main scene and owned floating
     * windows. Call after the document tab manager has been created.
     */
    public static void install(Scene scene, Stage owner) {
        Objects.requireNonNull(scene, "Application scene cannot be null.");
        Objects.requireNonNull(owner, "Primary stage cannot be null.");

        prepareScene(scene);
        configurePrimaryStage(owner);
        observeOwnedWindows(owner);
    }

    private static void prepareScene(Scene scene) {
        if (Boolean.TRUE.equals(scene.getProperties().get(SCENE_INSTALLED_KEY))) {
            decorateTree(scene.getRoot());
            return;
        }

        URL stylesheet = WorkspaceAccessibilitySupport.class.getResource(STYLESHEET);
        if (stylesheet == null) {
            throw new IllegalStateException(
                    "Required accessibility stylesheet is missing: " + STYLESHEET
            );
        }

        String stylesheetUrl = stylesheet.toExternalForm();
        if (!scene.getStylesheets().contains(stylesheetUrl)) {
            scene.getStylesheets().add(stylesheetUrl);
        }

        Node root = scene.getRoot();
        if (isBlank(root.getAccessibleText())) {
            root.setAccessibleText("MazinStuff application workspace");
        }
        if (isBlank(root.getAccessibleHelp())) {
            root.setAccessibleHelp(
                    "Use Tab and Shift+Tab to reach controls. Press F6 to move " +
                            "between the menu, toolbar, docked panels, and document workspaces."
            );
        }

        decorateTree(root);
        installAreaNavigation(scene);
        scene.getProperties().put(SCENE_INSTALLED_KEY, Boolean.TRUE);
    }

    private static void decorateTree(Node node) {
        decorateNode(node);

        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                decorateTree(child);
            }
        }
    }

    private static void decorateNode(Node node) {
        if (Boolean.TRUE.equals(node.getProperties().get(NODE_INSTALLED_KEY))) {
            return;
        }

        if (node instanceof MenuBar menuBar) {
            menuBar.setFocusTraversable(true);
            setAccessibleTextIfMissing(menuBar, "Application menu bar");
            setAccessibleHelpIfMissing(
                    menuBar,
                    "Use the arrow keys to move between menu headings and Enter to open a menu."
            );
        }

        if (node instanceof ToolBar toolBar) {
            toolBar.setFocusTraversable(true);
            addStyleClassIfMissing(toolBar, "accessible-focus-region");
            setAccessibleTextIfMissing(
                    toolBar,
                    "split-workspace-toolbar".equals(toolBar.getId())
                            ? "Document workspace actions"
                            : "Main application toolbar"
            );
            setAccessibleHelpIfMissing(
                    toolBar,
                    "Use Tab and Shift+Tab to move between toolbar actions."
            );
        }

        if (node instanceof TabPane tabPane) {
            tabPane.setFocusTraversable(true);
            String name = "workspace-document-tabs".equals(tabPane.getId())
                    ? "Document workspace tabs"
                    : "Tabbed content";
            setAccessibleTextIfMissing(tabPane, name);
            setAccessibleHelpIfMissing(
                    tabPane,
                    "Use the arrow keys to move between tabs. The selected tab is the active document in this pane."
            );
        }

        if (node instanceof SplitPane splitPane) {
            configureSplitPaneAccessibility(splitPane);
            splitPane.getItems().addListener(
                    (ListChangeListener<Node>) change ->
                            configureSplitPaneAccessibility(splitPane)
            );
        }

        if (node instanceof ButtonBase button) {
            // Some dock-panel title-bar actions were explicitly excluded from
            // focus traversal. Important actions must also work from a keyboard.
            button.setFocusTraversable(true);
            decorateLabeledControl(button);
            String help = tooltipText(button);
            if (isBlank(help)) {
                help = helpForAction(button.getText());
            }
            applyControlHelp(button, help);
        } else if (node instanceof Control control) {
            decorateFormControl(control);
        }

        if (node instanceof Label label) {
            Tooltip infoTooltip = infoTooltip(label);
            if (infoTooltip != null) {
                label.setFocusTraversable(true);
                setAccessibleTextIfMissing(label, "Additional information");
                setAccessibleHelpIfMissing(label, infoTooltip.getText());
            }
        }

        if (node instanceof ScrollPane scrollPane) {
            scrollPane.setFocusTraversable(true);
            setAccessibleTextIfMissing(scrollPane, "Scrollable content");
            setAccessibleHelpIfMissing(
                    scrollPane,
                    "Use the arrow keys or Page Up and Page Down to scroll this area."
            );
        }

        if (node.getId() != null && node.getId().startsWith("dock-panel-")) {
            node.setFocusTraversable(true);
            addStyleClassIfMissing(node, "accessible-focus-region");
            setAccessibleTextIfMissing(node, readableId(node.getId()));
            setAccessibleHelpIfMissing(
                    node,
                    "Docked workspace panel. Use Tab and Shift+Tab to reach its actions and controls."
            );
        }

        node.getProperties().put(NODE_INSTALLED_KEY, Boolean.TRUE);
    }

    private static void decorateLabeledControl(Labeled control) {
        Control fxControl = (Control) control;
        String label = control.getText();
        String accessibleName = label;
        if (isBlank(accessibleName) || "−".equals(accessibleName)
                || "+".equals(accessibleName)) {
            accessibleName = tooltipText(fxControl);
        }
        if (isBlank(accessibleName)) {
            accessibleName = helpForAction(label);
        }
        if (isBlank(accessibleName)) {
            accessibleName = readableId(control.getId());
        }
        setAccessibleTextIfMissing(control, accessibleName);

        String help = tooltipText(fxControl);
        if (isBlank(help)) {
            help = helpForAction(label);
        }
        if (isBlank(help)) {
            help = findAnyInfoTooltipText(fxControl);
        }
        applyControlHelp(fxControl, help);

        // This method is called only for ButtonBase nodes from decorateNode.
        // Use a cast instead of an instanceof pattern because ButtonBase is
        // already a subtype of Labeled.
        ButtonBase button = (ButtonBase) control;
        button.textProperty().addListener((observable, oldText, newText) -> {
            String updatedName = newText;
            if (isBlank(updatedName) || "−".equals(updatedName)
                    || "+".equals(updatedName)) {
                updatedName = tooltipText(button);
                if (isBlank(updatedName)) {
                    updatedName = helpForAction(newText);
                }
            }
            if (isBlank(button.getAccessibleText())
                    || Objects.equals(button.getAccessibleText(), oldText)
                    || "−".equals(oldText) || "+".equals(oldText)) {
                button.setAccessibleText(updatedName);
            }
            String updatedHelp = helpForAction(newText);
            if (isBlank(updatedHelp)) {
                updatedHelp = findAnyInfoTooltipText(button);
            }
            if (!isBlank(updatedHelp)) {
                button.setAccessibleHelp(updatedHelp);
            }
            if (button.getTooltip() == null && !isBlank(updatedHelp)) {
                button.setTooltip(new Tooltip(updatedHelp));
            }
        });
    }

    private static void decorateFormControl(Control control) {
        boolean formControl = control instanceof TextInputControl
                || control instanceof ComboBoxBase<?>
                || control instanceof ChoiceBox<?>
                || control instanceof Slider
                || control instanceof Spinner<?>;

        if (!formControl) {
            return;
        }

        control.setFocusTraversable(true);
        Label label = findPreviousLabel(control);
        String accessibleName = label == null ? null : label.getText();

        if (!isBlank(accessibleName)) {
            if (isBlank(control.getAccessibleText())) {
                control.setAccessibleText(accessibleName);
            }
            if (label.getLabelFor() == null) {
                label.setLabelFor(control);
            }

            label.textProperty().addListener((observable, oldText, newText) -> {
                if (Objects.equals(control.getAccessibleText(), oldText)) {
                    control.setAccessibleText(newText);
                }
            });
        } else {
            setAccessibleTextIfMissing(control, readableId(control.getId()));
        }

        String help = tooltipText(control);
        if (isBlank(help)) {
            help = findInfoTooltipText(control);
        }
        applyControlHelp(control, help);
    }

    private static Label findPreviousLabel(Node control) {
        if (!(control.getParent() instanceof Pane parent)) {
            return null;
        }

        List<Node> siblings = parent.getChildrenUnmodifiable();
        int index = siblings.indexOf(control);
        if (index <= 0) {
            return null;
        }

        // The builder places a descriptive label row immediately before its
        // ComboBox, Slider, or TextField. Do not search farther back and attach
        // an unrelated heading when no such row exists.
        return findFirstMeaningfulLabel(siblings.get(index - 1));
    }

    private static Label findFirstMeaningfulLabel(Node node) {
        if (node instanceof Label label
                && !isBlank(label.getText())
                && !"ℹ".equals(label.getText().trim())) {
            return label;
        }

        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Label found = findFirstMeaningfulLabel(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static String findInfoTooltipText(Node node) {
        if (!(node.getParent() instanceof Pane parent)) {
            return null;
        }
        List<Node> siblings = parent.getChildrenUnmodifiable();
        int index = siblings.indexOf(node);
        if (index <= 0) {
            return null;
        }

        Tooltip tooltip = findInfoTooltip(siblings.get(index - 1));
        return tooltip == null ? null : tooltip.getText();
    }

    private static String findAnyInfoTooltipText(Node node) {
        Parent parent = node.getParent();
        if (parent == null) {
            return null;
        }
        for (Node sibling : parent.getChildrenUnmodifiable()) {
            if (sibling == node) {
                continue;
            }
            Tooltip tooltip = findInfoTooltip(sibling);
            if (tooltip != null && !isBlank(tooltip.getText())) {
                return tooltip.getText();
            }
        }
        return null;
    }

    private static Tooltip findInfoTooltip(Node node) {
        if (node instanceof Label label) {
            Tooltip tooltip = infoTooltip(label);
            if (tooltip != null) {
                return tooltip;
            }
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Tooltip tooltip = findInfoTooltip(child);
                if (tooltip != null) {
                    return tooltip;
                }
            }
        }
        return null;
    }

    private static Tooltip infoTooltip(Label label) {
        Object value = label.getProperties().get("mazeInfoTooltip");
        return value instanceof Tooltip tooltip ? tooltip : null;
    }

    private static String tooltipText(Control control) {
        return control.getTooltip() == null
                ? null
                : control.getTooltip().getText();
    }

    private static void applyControlHelp(Control control, String help) {
        if (isBlank(help)) {
            return;
        }
        setAccessibleHelpIfMissing(control, help);
        if (control.getTooltip() == null) {
            control.setTooltip(new Tooltip(help));
        }
    }

    private static String helpForAction(String text) {
        if (isBlank(text)) {
            return null;
        }

        String value = text.trim().toLowerCase(Locale.ROOT);
        if (value.contains("split right")) {
            return "Arrange two document workspaces side by side.";
        }
        if (value.contains("split down")) {
            return "Arrange document workspaces one above the other.";
        }
        if (value.contains("move to other pane") || value.equals("move document")) {
            return "Move the selected maze document to the other workspace pane.";
        }
        if (value.contains("close active pane") || value.equals("close pane")) {
            return "Close this workspace pane and keep its documents in the remaining pane.";
        }
        if (value.equals("float")) {
            return "Open this docked panel in a separate window.";
        }
        if (value.equals("dock")) {
            return "Return this floating panel to the main workspace.";
        }
        if (value.contains("collapse") || value.equals("−") || value.equals("+")) {
            return "Collapse or expand this workspace panel.";
        }
        if (value.contains("generate")) {
            return "Generate a maze using the selected shape, algorithm, and settings.";
        }
        if (value.contains("randomize seed")) {
            return "Create a new random seed for maze generation.";
        }
        if (value.contains("playable mode")) {
            return "Enable or disable keyboard-controlled maze gameplay.";
        }
        if (value.contains("show solution")) {
            return "Show or hide the solved route through the current maze.";
        }
        if (value.contains("fog of war")) {
            return "Enable or disable limited player visibility in playable mode.";
        }
        if (value.contains("theme")) {
            return "Switch the application appearance between its available themes.";
        }
        if (value.contains("new maze")) {
            return "Create a new maze document.";
        }
        if (value.contains("load") || value.contains("open")) {
            return "Open an existing maze document.";
        }
        if (value.contains("save")) {
            return "Save the current maze document.";
        }
        if (value.contains("export image")) {
            return "Export the current maze as an image.";
        }
        if (value.contains("daily challenge") || value.contains("maze of the day")) {
            return "Open the daily maze challenge.";
        }
        if (value.contains("copy share code")) {
            return "Copy the current maze share code to the clipboard.";
        }
        if (value.contains("benchmark") || value.contains("performance dashboard")) {
            return "Open the performance dashboard to compare maze algorithms.";
        }
        if (value.contains("customize colors") || value.contains("theme customizer")) {
            return "Open the appearance customizer for maze colors and themes.";
        }
        if (value.contains("about")) {
            return "Show information about the MazinStuff application.";
        }
        if (value.contains("fullscreen")) {
            return "Toggle full-screen application mode.";
        }
        if (value.contains("zoom in")) {
            return "Increase the maze workspace zoom level.";
        }
        if (value.contains("zoom out")) {
            return "Decrease the maze workspace zoom level.";
        }
        if (value.equals("fit")) {
            return "Fit the maze inside the available workspace.";
        }
        if (value.contains("pause")) {
            return "Pause the current generation or playback operation.";
        }
        if (value.contains("resume")) {
            return "Resume the paused generation or playback operation.";
        }
        if (value.equals("stop")) {
            return "Stop the current generation or playback operation.";
        }
        return null;
    }

    private static void installAreaNavigation(Scene scene) {
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (handleSplitPaneKeyboardResize(scene, event)) {
                return;
            }

            if (event.getCode() != KeyCode.F6
                    || event.isControlDown()
                    || event.isAltDown()
                    || event.isMetaDown()) {
                return;
            }

            List<Node> anchors = focusAreas(scene.getRoot());
            if (anchors.isEmpty()) {
                return;
            }

            Node currentFocus = scene.getFocusOwner();
            int currentIndex = -1;
            int closestDistance = Integer.MAX_VALUE;
            for (int i = 0; i < anchors.size(); i++) {
                int distance = ancestorDistance(anchors.get(i), currentFocus);
                if (distance < closestDistance) {
                    closestDistance = distance;
                    currentIndex = i;
                }
            }

            int direction = event.isShiftDown() ? -1 : 1;
            int nextIndex = currentIndex < 0
                    ? (direction > 0 ? 0 : anchors.size() - 1)
                    : Math.floorMod(currentIndex + direction, anchors.size());

            anchors.get(nextIndex).requestFocus();
            event.consume();
        });
    }

    private static boolean handleSplitPaneKeyboardResize(
            Scene scene,
            KeyEvent event
    ) {
        if (event.isControlDown() || event.isAltDown() || event.isMetaDown()
                || !(scene.getFocusOwner() instanceof SplitPane splitPane)
                || activeSplitItemCount(splitPane) < 2) {
            return false;
        }

        boolean horizontal =
                splitPane.getOrientation() == Orientation.HORIZONTAL;
        boolean decrease = horizontal
                ? event.getCode() == KeyCode.LEFT
                : event.getCode() == KeyCode.UP;
        boolean increase = horizontal
                ? event.getCode() == KeyCode.RIGHT
                : event.getCode() == KeyCode.DOWN;

        if (!decrease && !increase) {
            return false;
        }

        double[] positions = splitPane.getDividerPositions();
        if (positions.length == 0) {
            return false;
        }

        double step = event.isShiftDown() ? 0.05 : 0.02;
        double minimum = 0.05;
        double maximum = positions.length > 1
                ? Math.max(minimum, positions[1] - 0.05)
                : 0.95;
        double next = positions[0] + (increase ? step : -step);
        positions[0] = Math.max(minimum, Math.min(next, maximum));

        splitPane.setDividerPositions(positions);
        event.consume();
        return true;
    }

    @SuppressWarnings("unchecked")
    private static void configureSplitPaneAccessibility(SplitPane splitPane) {
        Set<Node> trackedChildren = (Set<Node>) splitPane.getProperties().get(
                SPLIT_TRACKED_CHILDREN_KEY
        );
        if (trackedChildren == null) {
            trackedChildren = Collections.newSetFromMap(new IdentityHashMap<>());
            splitPane.getProperties().put(
                    SPLIT_TRACKED_CHILDREN_KEY,
                    trackedChildren
            );
        }

        Set<Node> tracked = trackedChildren;
        InvalidationListener childStateListener =
                observable -> configureSplitPaneAccessibility(splitPane);
        for (Node child : splitPane.getItems()) {
            if (tracked.add(child)) {
                child.visibleProperty().addListener(childStateListener);
                child.managedProperty().addListener(childStateListener);
            }
        }

        splitPane.setFocusTraversable(activeSplitItemCount(splitPane) > 1);

        String accessibleName = "document-workspace-split-pane".equals(splitPane.getId())
                ? "Document workspace splitter"
                : "Workspace panel splitter";
        setAccessibleTextIfMissing(splitPane, accessibleName);

        String help = splitPane.getOrientation() == Orientation.HORIZONTAL
                ? "Use the Left and Right arrow keys to adjust the divider. Hold Shift for larger steps."
                : "Use the Up and Down arrow keys to adjust the divider. Hold Shift for larger steps.";
        setAccessibleHelpIfMissing(splitPane, help);
    }

    private static long activeSplitItemCount(SplitPane splitPane) {
        return splitPane.getItems().stream()
                .filter(Node::isVisible)
                .filter(Node::isManaged)
                .count();
    }

    private static List<Node> focusAreas(Node root) {
        List<Node> areas = new ArrayList<>();

        MenuBar menuBar = findFirst(root, MenuBar.class);
        addFocusArea(areas, menuBar);

        Node mainToolbar = findById(root, "main-toolbar");
        if (mainToolbar == null) {
            mainToolbar = findFirstToolBarExceptSplitToolbar(root);
        }
        addFocusArea(areas, mainToolbar);

        // Use the panel itself as the focus-area anchor, rather than its first
        // button. This lets F6 recognize the area even after Tab has moved to
        // another control inside the same panel.
        for (Node panel : findNodesWithIdPrefix(root, "dock-panel-")) {
            addFocusArea(areas, panel);
        }

        Node splitToolbar = findById(root, "split-workspace-toolbar");
        addFocusArea(areas, splitToolbar);

        for (TabPane tabPane : findAll(root, TabPane.class)) {
            if ("workspace-document-tabs".equals(tabPane.getId())) {
                addFocusArea(areas, tabPane);
            }
        }

        // Splitters are separate focus areas so F6 can reach them without
        // requiring a mouse drag. The closest-ancestor check above prevents
        // a parent splitter from masking a focused panel or document tab.
        for (SplitPane splitPane : findAll(root, SplitPane.class)) {
            if (splitPane.isFocusTraversable()) {
                addFocusArea(areas, splitPane);
            }
        }

        return areas;
    }

    private static void addFocusArea(List<Node> areas, Node area) {
        if (area == null || !isAvailable(area)) {
            return;
        }
        area.setFocusTraversable(true);
        addUnique(areas, area);
    }

    private static void addUnique(List<Node> nodes, Node candidate) {
        if (candidate != null && !nodes.contains(candidate) && isAvailable(candidate)) {
            nodes.add(candidate);
        }
    }

    private static void addStyleClassIfMissing(Node node, String styleClass) {
        if (!node.getStyleClass().contains(styleClass)) {
            node.getStyleClass().add(styleClass);
        }
    }

    private static boolean isAvailable(Node node) {
        if (node == null || node.isDisabled()) {
            return false;
        }
        Node current = node;
        while (current != null) {
            if (!current.isVisible()) {
                return false;
            }
            current = current.getParent();
        }
        return true;
    }

    private static int ancestorDistance(Node possibleAncestor, Node node) {
        int distance = 0;
        Node current = node;
        while (current != null) {
            if (current == possibleAncestor) {
                return distance;
            }
            current = current.getParent();
            distance++;
        }
        return Integer.MAX_VALUE;
    }

    private static <T extends Node> T findFirst(Node root, Class<T> type) {
        if (type.isInstance(root)) {
            return type.cast(root);
        }
        if (root instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                T found = findFirst(child, type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static <T extends Node> List<T> findAll(Node root, Class<T> type) {
        List<T> matches = new ArrayList<>();
        collectAll(root, type, matches);
        return matches;
    }

    private static <T extends Node> void collectAll(
            Node root,
            Class<T> type,
            List<T> matches
    ) {
        if (type.isInstance(root)) {
            matches.add(type.cast(root));
        }
        if (root instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collectAll(child, type, matches);
            }
        }
    }

    private static Node findById(Node root, String id) {
        if (Objects.equals(root.getId(), id)) {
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

    private static List<Node> findNodesWithIdPrefix(Node root, String prefix) {
        List<Node> matches = new ArrayList<>();
        collectIds(root, prefix, matches);
        return matches;
    }

    private static void collectIds(Node root, String prefix, List<Node> matches) {
        if (root.getId() != null && root.getId().startsWith(prefix)) {
            matches.add(root);
            // The dock panel shell is the area anchor. Avoid adding any nested
            // child that happens to reuse a dock-panel id prefix.
        }
        if (root instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collectIds(child, prefix, matches);
            }
        }
    }

    private static ToolBar findFirstToolBarExceptSplitToolbar(Node root) {
        for (ToolBar toolBar : findAll(root, ToolBar.class)) {
            if (!"split-workspace-toolbar".equals(toolBar.getId())) {
                return toolBar;
            }
        }
        return null;
    }

    private static void configurePrimaryStage(Stage stage) {
        Screen screen = Screen.getPrimary();
        Rectangle2D bounds = screen.getVisualBounds();

        double minWidth = minimumWidth(bounds);
        double minHeight = minimumHeight(bounds);
        stage.setMinWidth(minWidth);
        stage.setMinHeight(minHeight);

        double initialWidth = Math.max(
                minWidth,
                Math.min(INITIAL_WIDTH, bounds.getWidth() * 0.92)
        );
        double initialHeight = Math.max(
                minHeight,
                Math.min(INITIAL_HEIGHT, bounds.getHeight() * 0.90)
        );

        stage.setWidth(initialWidth);
        stage.setHeight(initialHeight);
        stage.setX(bounds.getMinX() + (bounds.getWidth() - initialWidth) / 2.0);
        stage.setY(bounds.getMinY() + (bounds.getHeight() - initialHeight) / 2.0);

        trackDisplayChanges(stage, screen);
    }

    private static double minimumWidth(Rectangle2D bounds) {
        return Math.min(
                PREFERRED_MIN_WIDTH,
                bounds.getWidth() * 0.94
        );
    }

    private static double minimumHeight(Rectangle2D bounds) {
        return Math.min(
                PREFERRED_MIN_HEIGHT,
                bounds.getHeight() * 0.94
        );
    }

    private static void trackDisplayChanges(Stage stage, Screen initialScreen) {
        Screen[] currentScreen = {initialScreen};
        boolean[] refreshPending = {false};

        Runnable refresh = () -> {
            refreshPending[0] = false;
            Screen screen = screenAtCenter(stage);
            if (screen == null || screen == currentScreen[0]) {
                return;
            }

            currentScreen[0] = screen;
            Rectangle2D bounds = screen.getVisualBounds();

            // Recalculate the constraints for the display that now contains
            // the window. JavaFX reports these dimensions in logical screen
            // coordinates, so no manual DPI multiplier is applied.
            double newMinWidth = minimumWidth(bounds);
            double newMinHeight = minimumHeight(bounds);
            stage.setMinWidth(newMinWidth);
            stage.setMinHeight(newMinHeight);

            // Keep the whole window reachable on this display while retaining
            // its current size whenever it still fits the available work area.
            double maximumWidth = bounds.getWidth() * 0.94;
            double maximumHeight = bounds.getHeight() * 0.94;
            double adjustedWidth = Math.max(
                    newMinWidth,
                    Math.min(stage.getWidth(), maximumWidth)
            );
            double adjustedHeight = Math.max(
                    newMinHeight,
                    Math.min(stage.getHeight(), maximumHeight)
            );
            if (Math.abs(adjustedWidth - stage.getWidth()) > 1.0) {
                stage.setWidth(adjustedWidth);
            }
            if (Math.abs(adjustedHeight - stage.getHeight()) > 1.0) {
                stage.setHeight(adjustedHeight);
            }

            double maximumX = bounds.getMaxX() - stage.getWidth();
            double maximumY = bounds.getMaxY() - stage.getHeight();
            stage.setX(Math.max(bounds.getMinX(), Math.min(stage.getX(), maximumX)));
            stage.setY(Math.max(bounds.getMinY(), Math.min(stage.getY(), maximumY)));
        };

        Runnable scheduleRefresh = () -> {
            if (refreshPending[0]) {
                return;
            }
            refreshPending[0] = true;
            Platform.runLater(refresh);
        };

        ChangeListener<Number> locationListener =
                (observable, oldValue, newValue) -> scheduleRefresh.run();
        ListChangeListener<Screen> screensListener =
                change -> scheduleRefresh.run();

        stage.xProperty().addListener(locationListener);
        stage.yProperty().addListener(locationListener);
        Screen.getScreens().addListener(screensListener);

        // Detach global screen listeners when the primary window closes.
        stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, event -> {
            stage.xProperty().removeListener(locationListener);
            stage.yProperty().removeListener(locationListener);
            Screen.getScreens().removeListener(screensListener);
        });
    }

    private static Screen screenAtCenter(Stage stage) {
        double width = Math.max(1.0, stage.getWidth());
        double height = Math.max(1.0, stage.getHeight());
        double centerX = stage.getX() + width / 2.0;
        double centerY = stage.getY() + height / 2.0;

        List<Screen> screens = Screen.getScreensForRectangle(
                centerX,
                centerY,
                1.0,
                1.0
        );
        return screens.isEmpty() ? Screen.getPrimary() : screens.get(0);
    }

    private static void observeOwnedWindows(Stage owner) {
        ListChangeListener<Window> listener = change -> {
            while (change.next()) {
                if (!change.wasAdded()) {
                    continue;
                }
                for (Window window : change.getAddedSubList()) {
                    if (window == owner || !isOwnedBy(window, owner)) {
                        continue;
                    }
                    Scene scene = window.getScene();
                    if (scene != null) {
                        prepareScene(scene);
                    }
                    if (window instanceof Stage floatingStage && floatingStage != owner) {
                        configureFloatingStage(floatingStage);
                    }
                }
            }
        };

        Window.getWindows().addListener(listener);
        owner.addEventHandler(
                WindowEvent.WINDOW_HIDDEN,
                event -> Window.getWindows().removeListener(listener)
        );
    }

    /**
     * Keeps owned, floating workspace panels reachable on the display where
     * they are opened. Their normal minimum size is retained on standard
     * displays and reduced only when the available visual bounds require it.
     */
    private static void configureFloatingStage(Stage stage) {
        Screen initialScreen = screenAtCenter(stage);
        constrainFloatingStage(stage, initialScreen);

        Screen[] currentScreen = {initialScreen};
        boolean[] refreshPending = {false};

        Runnable refresh = () -> {
            refreshPending[0] = false;
            Screen screen = screenAtCenter(stage);
            if (screen == null || screen == currentScreen[0]) {
                return;
            }
            currentScreen[0] = screen;
            constrainFloatingStage(stage, screen);
        };

        Runnable scheduleRefresh = () -> {
            if (refreshPending[0]) {
                return;
            }
            refreshPending[0] = true;
            Platform.runLater(refresh);
        };

        ChangeListener<Number> locationListener =
                (observable, oldValue, newValue) -> scheduleRefresh.run();
        ListChangeListener<Screen> screensListener =
                change -> scheduleRefresh.run();

        stage.xProperty().addListener(locationListener);
        stage.yProperty().addListener(locationListener);
        Screen.getScreens().addListener(screensListener);
        stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, event -> {
            stage.xProperty().removeListener(locationListener);
            stage.yProperty().removeListener(locationListener);
            Screen.getScreens().removeListener(screensListener);
        });
    }

    private static void constrainFloatingStage(Stage stage, Screen screen) {
        Rectangle2D bounds = screen.getVisualBounds();

        double minWidth = Math.min(280.0, bounds.getWidth() * 0.90);
        double minHeight = Math.min(180.0, bounds.getHeight() * 0.90);
        stage.setMinWidth(minWidth);
        stage.setMinHeight(minHeight);

        double width = Math.max(
                minWidth,
                Math.min(stage.getWidth(), bounds.getWidth() * 0.94)
        );
        double height = Math.max(
                minHeight,
                Math.min(stage.getHeight(), bounds.getHeight() * 0.94)
        );
        stage.setWidth(width);
        stage.setHeight(height);

        double maximumX = bounds.getMaxX() - width;
        double maximumY = bounds.getMaxY() - height;
        stage.setX(Math.max(bounds.getMinX(), Math.min(stage.getX(), maximumX)));
        stage.setY(Math.max(bounds.getMinY(), Math.min(stage.getY(), maximumY)));
    }

    private static boolean isOwnedBy(Window window, Stage owner) {
        Window current = window;
        while (current != null) {
            if (current == owner) {
                return true;
            }
            if (current instanceof Stage stage) {
                current = stage.getOwner();
            } else if (current instanceof PopupWindow popup) {
                current = popup.getOwnerWindow();
            } else {
                return false;
            }
        }
        return false;
    }

    private static void setAccessibleTextIfMissing(Node node, String text) {
        if (node != null && isBlank(node.getAccessibleText()) && !isBlank(text)) {
            node.setAccessibleText(text);
        }
    }

    private static void setAccessibleHelpIfMissing(Node node, String help) {
        if (node != null && isBlank(node.getAccessibleHelp()) && !isBlank(help)) {
            node.setAccessibleHelp(help);
        }
    }

    private static String readableId(String id) {
        if (isBlank(id)) {
            return "Control";
        }
        String value = id.replace('-', ' ').replace('_', ' ').trim();
        if (value.isEmpty()) {
            return "Control";
        }
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}