package com.greytimes.mazinstuff.view.shell;

import com.greytimes.mazinstuff.document.MazeDocument;
import com.greytimes.mazinstuff.view.rendering.MazeCanvas;
import com.greytimes.mazinstuff.workspace.WorkspaceManager;

import javafx.geometry.Orientation;
import javafx.geometry.Pos;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;

import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.nio.file.Path;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Manages the application's document tabs and its optional two-pane
 * split workspace.
 *
 * Documents remain owned by WorkspaceManager. Moving a tab between
 * panes only changes its presentation group; it never closes or
 * recreates the document.
 *
 * Each pane owns one MazeCanvas and one TabPane, allowing both panes
 * to display independent maze documents simultaneously.
 *
 * Pane-management commands are exposed in one shared toolbar.
 * Individual pane headers only identify their workspace and active state.
 */
public final class MazeDocumentTabManager {

    private final WorkspaceManager workspaceManager;
    private final StackPane workspaceContainer;

    private final Consumer<MazeDocument> beforeDocumentSwitch;
    private final Consumer<MazeDocument> documentActivated;
    private final Predicate<MazeDocument> confirmCloseDocument;

    private Consumer<MazeDocument> documentClosing =
            document -> { };

    private Consumer<MazeCanvas> canvasCreated =
            canvas -> { };

    private Runnable workspaceResized =
            () -> { };

    private final BorderPane workspaceRoot =
            new BorderPane();

    private final StackPane workspaceBody =
            new StackPane();

    private final ToolBar splitToolbar;

    private final Button splitRightButton =
            new Button("Split Right");

    private final Button splitDownButton =
            new Button("Split Down");

    private final Button moveDocumentButton =
            new Button("Move to Other Pane");

    private final Button closePaneButton =
            new Button("Close Active Pane");

    private final List<PaneState> panes =
            new ArrayList<>(2);

    private PaneState activePane;

    private javafx.scene.control.SplitPane splitPane;

    private final Map<UUID, PaneState> documentPanes =
            new LinkedHashMap<>();

    private int nextUntitledNumber = 1;

    private int nextPaneNumber = 2;

    private boolean changingPanes;

    // -----------------------------------------------------------------
    // CONSTRUCTOR
    // -----------------------------------------------------------------

    public MazeDocumentTabManager(
            WorkspaceManager workspaceManager,
            MazeCanvas mazeCanvas,
            StackPane workspaceContainer,
            Consumer<MazeDocument> beforeDocumentSwitch,
            Consumer<MazeDocument> documentActivated,
            Predicate<MazeDocument> confirmCloseDocument
    ) {

        this.workspaceManager = Objects.requireNonNull(
                workspaceManager,
                "Workspace manager cannot be null."
        );

        Objects.requireNonNull(
                mazeCanvas,
                "Maze canvas cannot be null."
        );

        this.workspaceContainer = Objects.requireNonNull(
                workspaceContainer,
                "Workspace container cannot be null."
        );

        this.beforeDocumentSwitch = Objects.requireNonNull(
                beforeDocumentSwitch,
                "Before-document-switch callback cannot be null."
        );

        this.documentActivated = Objects.requireNonNull(
                documentActivated,
                "Document-activated callback cannot be null."
        );

        this.confirmCloseDocument = Objects.requireNonNull(
                confirmCloseDocument,
                "Document-close confirmation callback cannot be null."
        );

        /*
         * The builder initially places the canvas directly in the
         * workspace. Detach it before assigning it to the first
         * pane's tab content.
         */
        if (mazeCanvas.getParent()
                instanceof javafx.scene.layout.Pane parent) {

            parent.getChildren().remove(mazeCanvas);
        }

        PaneState initialPane = new PaneState(
                "Workspace 1",
                mazeCanvas
        );

        panes.add(initialPane);

        activePane = initialPane;

        canvasCreated.accept(mazeCanvas);

        // --------------------------------------------------
        // SHARED PANE TOOLBAR
        // --------------------------------------------------

        splitToolbar = new ToolBar(
                splitRightButton,
                splitDownButton,
                new Separator(),
                moveDocumentButton,
                closePaneButton
        );

        splitToolbar.setId("split-workspace-toolbar");

        splitRightButton.setTooltip(
                new Tooltip("Create a horizontal split workspace.")
        );

        splitDownButton.setTooltip(
                new Tooltip("Create a vertical split workspace.")
        );

        moveDocumentButton.setTooltip(
                new Tooltip(
                        "Move the selected document to the other pane."
                )
        );

        closePaneButton.setTooltip(
                new Tooltip(
                        "Close the active pane while preserving its documents."
                )
        );

        splitRightButton.setOnAction(
                event -> createSplit(Orientation.HORIZONTAL)
        );

        splitDownButton.setOnAction(
                event -> createSplit(Orientation.VERTICAL)
        );

        moveDocumentButton.setOnAction(
                event -> moveActiveDocumentToOtherPane()
        );

        closePaneButton.setOnAction(
                event -> closeActivePane()
        );

        // --------------------------------------------------
        // WORKSPACE ROOT
        // --------------------------------------------------

        workspaceRoot.setTop(splitToolbar);
        workspaceRoot.setCenter(workspaceBody);

        workspaceRoot.setMinSize(0, 0);
        workspaceBody.setMinSize(0, 0);

        workspaceContainer.getChildren().setAll(
                workspaceRoot
        );

        workspaceBody.getChildren().setAll(
                initialPane.root
        );

        updatePaneAppearance();
        updateToolbarState();
    }

    // -----------------------------------------------------------------
    // CALLBACKS
    // -----------------------------------------------------------------

    public void setDocumentClosingCallback(
            Consumer<MazeDocument> callback
    ) {

        documentClosing = Objects.requireNonNull(
                callback,
                "Document-closing callback cannot be null."
        );
    }

    /**
     * Registers a callback for every canvas, including canvases created
     * later when the user creates a split.
     */
    public void setCanvasCreatedCallback(
            Consumer<MazeCanvas> callback
    ) {

        canvasCreated = Objects.requireNonNull(
                callback,
                "Canvas-created callback cannot be null."
        );

        for (MazeCanvas canvas : getCanvases()) {
            canvasCreated.accept(canvas);
        }
    }

    /** Called whenever either pane's available viewport size changes. */
    public void setWorkspaceResizedCallback(
            Runnable callback
    ) {

        workspaceResized = Objects.requireNonNull(
                callback,
                "Workspace-resized callback cannot be null."
        );

        workspaceResized.run();
    }

    // -----------------------------------------------------------------
    // PANE MODEL
    // -----------------------------------------------------------------

    private final class PaneState {

        private final String name;

        private final MazeCanvas canvas;

        private final BorderPane root =
                new BorderPane();

        private final TabPane tabPane =
                new TabPane();

        private final StackPane emptyWorkspace =
                new StackPane();

        private final Label titleLabel;

        private final Map<UUID, MazeDocument> documents =
                new LinkedHashMap<>();

        private final Map<UUID, Tab> tabs =
                new LinkedHashMap<>();

        private final Map<UUID, StackPane> contentHosts =
                new LinkedHashMap<>();

        private final Map<UUID, String> untitledNames =
                new LinkedHashMap<>();

        private MazeDocument displayedDocument;

        private boolean internalSelectionChange;

        private PaneState(
                String name,
                MazeCanvas canvas
        ) {

            this.name = name;

            this.canvas = Objects.requireNonNull(
                    canvas,
                    "Pane canvas cannot be null."
            );

            titleLabel = new Label(name);

            titleLabel.setStyle(
                    "-fx-font-weight: bold; " +
                            "-fx-padding: 4 8 4 8;"
            );

            Region spacer = new Region();

            HBox.setHgrow(
                    spacer,
                    Priority.ALWAYS
            );

            /*
             * Pane headers identify the workspace only.
             * Move and Close actions are handled by the shared toolbar.
             */
            HBox header = new HBox(
                    8,
                    titleLabel,
                    spacer
            );

            header.setAlignment(Pos.CENTER_LEFT);

            header.setStyle(
                    "-fx-padding: 5 7 5 7;"
            );

            root.setTop(header);
            root.setCenter(emptyWorkspace);

            root.setMinSize(0, 0);
            root.setId("workspace-pane");

            root.widthProperty().addListener(
                    (obs, oldValue, newValue) ->
                            workspaceResized.run()
            );

            root.heightProperty().addListener(
                    (obs, oldValue, newValue) ->
                            workspaceResized.run()
            );

            // --------------------------------------------------
            // DOCUMENT TABS
            // --------------------------------------------------

            tabPane.setTabClosingPolicy(
                    TabPane.TabClosingPolicy.ALL_TABS
            );

            tabPane.setMinSize(0, 0);

            tabPane.setId(
                    "workspace-document-tabs"
            );

            // --------------------------------------------------
            // EMPTY WORKSPACE
            // --------------------------------------------------

            Label emptyTitle = new Label(
                    "No Maze Open"
            );

            emptyTitle.setStyle(
                    "-fx-font-size: 17px; -fx-font-weight: bold;"
            );

            Label emptyDescription = new Label(
                    "Create a new maze or open an existing .maze file."
            );

            emptyDescription.setStyle(
                    "-fx-opacity: 0.7;"
            );

            VBox emptyMessage = new VBox(
                    8,
                    emptyTitle,
                    emptyDescription
            );

            emptyMessage.setAlignment(
                    Pos.CENTER
            );

            emptyWorkspace.getChildren().setAll(
                    emptyMessage
            );

            emptyWorkspace.setMinSize(0, 0);

            // --------------------------------------------------
            // PANE ACTIVATION
            // --------------------------------------------------

            root.addEventFilter(
                    MouseEvent.MOUSE_PRESSED,
                    event -> setActivePane(this)
            );

            tabPane.focusedProperty().addListener(
                    (observable, wasFocused, isFocused) -> {

                        if (isFocused) {
                            setActivePane(this);
                        }
                    }
            );

            tabPane.getSelectionModel()
                    .selectedItemProperty()
                    .addListener(
                            (observable, oldTab, newTab) -> {

                                if (internalSelectionChange) {
                                    return;
                                }

                                MazeDocument selected =
                                        findDocumentForTab(this, newTab);

                                if (selected != null) {
                                    activateDocument(
                                            this,
                                            selected,
                                            true
                                    );
                                }
                            }
                    );
        }
    }

    // -----------------------------------------------------------------
    // PANE APPEARANCE
    // -----------------------------------------------------------------

    private void updatePaneAppearance() {

        for (PaneState pane : panes) {
            applyPaneAppearance(pane);
        }
    }

    private void applyPaneAppearance(PaneState pane) {

        boolean active = pane == activePane;

        pane.root.setStyle(
                active
                        ? "-fx-border-color: #3b82f6; " +
                        "-fx-border-width: 2; " +
                        "-fx-border-radius: 5;"
                        : "-fx-border-color: transparent; " +
                        "-fx-border-width: 2;"
        );

        pane.titleLabel.setText(
                active
                        ? pane.name + "  • Active"
                        : pane.name
        );
    }

    // -----------------------------------------------------------------
    // TOOLBAR STATE
    // -----------------------------------------------------------------

    private void updateToolbarState() {

        boolean split = panes.size() > 1;

        moveDocumentButton.setDisable(
                !split
                        || activePane == null
                        || activePane.displayedDocument == null
        );

        closePaneButton.setDisable(
                !split || activePane == null
        );
    }

    // -----------------------------------------------------------------
    // SPLIT CREATION / ORIENTATION
    // -----------------------------------------------------------------

    public void createSplit(Orientation orientation) {

        Objects.requireNonNull(
                orientation,
                "Split orientation cannot be null."
        );

        if (panes.size() > 1) {

            splitPane.setOrientation(orientation);

            resetDividerPositions();

            updateToolbarState();

            return;
        }

        PaneState firstPane = panes.get(0);

        MazeCanvas secondCanvas = new MazeCanvas(
                Math.max(1.0, firstPane.canvas.getWidth()),
                Math.max(1.0, firstPane.canvas.getHeight())
        );

        secondCanvas.setThemeConfig(
                firstPane.canvas.getThemeConfig()
        );

        secondCanvas.setDarkMode(
                firstPane.canvas.isDarkMode()
        );

        PaneState secondPane = new PaneState(
                "Workspace " + nextPaneNumber++,
                secondCanvas
        );

        panes.add(secondPane);

        canvasCreated.accept(secondCanvas);

        /*
         * Detach the first pane from the unsplit workspace before
         * moving it into the new SplitPane.
         */
        workspaceBody.getChildren().clear();

        splitPane = new javafx.scene.control.SplitPane(
                firstPane.root,
                secondPane.root
        );

        splitPane.setOrientation(orientation);

        splitPane.setMinSize(0, 0);

        splitPane.setId(
                "document-workspace-split-pane"
        );

        workspaceBody.getChildren().setAll(
                splitPane
        );

        resetDividerPositions();

        updatePaneAppearance();
        updateToolbarState();
    }

    /**
     * Adds another pane to the current split. The initial UI exposes
     * two panes, while this collection-backed model keeps the pane
     * manager extensible.
     *
     * All panes in this simple SplitPane currently share its orientation.
     */
    public void addWorkspacePane() {

        if (panes.isEmpty()) {
            return;
        }

        if (panes.size() == 1) {

            createSplit(Orientation.HORIZONTAL);

            return;
        }

        MazeCanvas templateCanvas = panes.get(0).canvas;

        MazeCanvas newCanvas = new MazeCanvas(
                Math.max(1.0, templateCanvas.getWidth()),
                Math.max(1.0, templateCanvas.getHeight())
        );

        newCanvas.setThemeConfig(
                templateCanvas.getThemeConfig()
        );

        newCanvas.setDarkMode(
                templateCanvas.isDarkMode()
        );

        PaneState newPane = new PaneState(
                "Workspace " + nextPaneNumber++,
                newCanvas
        );

        panes.add(newPane);

        canvasCreated.accept(newCanvas);

        /*
         * SplitPane supports more than two items. Equal divider
         * positions keep each newly added pane visible until the
         * user resizes them.
         */
        splitPane.getItems().add(newPane.root);

        resetDividerPositions();

        updatePaneAppearance();
        updateToolbarState();
    }

    private void resetDividerPositions() {

        if (splitPane == null || panes.size() < 2) {
            return;
        }

        double[] positions = new double[panes.size() - 1];

        for (int i = 0; i < positions.length; i++) {
            positions[i] = (i + 1.0) / panes.size();
        }

        splitPane.setDividerPositions(positions);
    }

    public boolean isSplit() {
        return panes.size() > 1;
    }

    public Orientation getSplitOrientation() {
        return splitPane == null
                ? null
                : splitPane.getOrientation();
    }

    /** Closes the focused pane while preserving its documents. */
    public boolean closeActivePane() {
        return closePane(activePane);
    }

    /** Exposes the native divider for workspace integration and UI tests. */
    public javafx.scene.control.SplitPane getSplitPane() {
        return splitPane;
    }

    // -----------------------------------------------------------------
    // INITIAL DOCUMENT / DOCUMENT CREATION
    // -----------------------------------------------------------------

    public void addInitialDocument(MazeDocument document) {

        Objects.requireNonNull(
                document,
                "Initial document cannot be null."
        );

        if (documentPanes.containsKey(document.getId())) {
            return;
        }

        PaneState initialPane = panes.get(0);

        createTab(initialPane, document);

        showTabs(initialPane);

        selectTabWithoutNotification(
                initialPane,
                initialPane.tabs.get(document.getId())
        );

        activateDocument(
                initialPane,
                document,
                false
        );
    }

    public MazeDocument createNewDocument() {

        if (activePane.displayedDocument != null) {

            beforeDocumentSwitch.accept(
                    activePane.displayedDocument
            );
        }

        MazeDocument document =
                workspaceManager.createDocument();

        createTab(activePane, document);

        showTabs(activePane);

        selectTabWithoutNotification(
                activePane,
                activePane.tabs.get(document.getId())
        );

        activateDocument(
                activePane,
                document,
                false
        );

        return document;
    }

    /**
     * Selects an already-open file from either pane. If it is not open,
     * a new document is created in the currently focused pane.
     */
    public MazeDocument openDocumentForFile(Path filePath) {

        Objects.requireNonNull(
                filePath,
                "File path cannot be null."
        );

        Path normalizedPath =
                filePath.toAbsolutePath().normalize();

        for (PaneState pane : getPanes()) {

            for (MazeDocument document : pane.documents.values()) {

                boolean samePath = document.getFilePath()
                        .map(path ->
                                path.toAbsolutePath()
                                        .normalize()
                                        .equals(normalizedPath)
                        )
                        .orElse(false);

                if (samePath) {

                    selectDocument(document);

                    return document;
                }
            }
        }

        return createNewDocument();
    }

    private void createTab(
            PaneState pane,
            MazeDocument document
    ) {

        UUID documentId = document.getId();

        if (pane.tabs.containsKey(documentId)) {
            return;
        }

        PaneState existingPane =
                documentPanes.get(documentId);

        if (existingPane != null && existingPane != pane) {

            throw new IllegalStateException(
                    "Document already belongs to another workspace pane."
            );
        }

        pane.documents.put(
                documentId,
                document
        );

        documentPanes.put(
                documentId,
                pane
        );

        if ("Untitled".equals(document.getDisplayName())) {

            pane.untitledNames.put(
                    documentId,
                    "Untitled " + nextUntitledNumber++
            );
        }

        StackPane contentHost = new StackPane();

        contentHost.setMinSize(0, 0);

        contentHost.setId(
                "maze-document-content-" + documentId
        );

        Tab tab = new Tab();

        tab.setClosable(true);
        tab.setContent(contentHost);

        tab.setOnCloseRequest(event -> {

            event.consume();

            closeDocument(document);
        });

        pane.tabs.put(
                documentId,
                tab
        );

        pane.contentHosts.put(
                documentId,
                contentHost
        );

        pane.internalSelectionChange = true;

        try {

            pane.tabPane.getTabs().add(tab);

        } finally {

            pane.internalSelectionChange = false;
        }

        refreshTabTitle(
                pane,
                document
        );
    }

    // -----------------------------------------------------------------
    // DOCUMENT SELECTION / ACTIVATION
    // -----------------------------------------------------------------

    public boolean selectDocument(MazeDocument document) {

        if (document == null) {
            return false;
        }

        PaneState pane =
                documentPanes.get(document.getId());

        if (pane == null) {
            return false;
        }

        setActivePane(pane);

        Tab tab = pane.tabs.get(document.getId());

        showTabs(pane);

        pane.tabPane.getSelectionModel().select(tab);

        if (pane.displayedDocument != document) {

            activateDocument(
                    pane,
                    document,
                    true
            );
        }

        return pane.displayedDocument == document;
    }

    private void setActivePane(PaneState pane) {

        if (pane == null || pane == activePane) {
            return;
        }

        activePane = pane;

        updatePaneAppearance();

        MazeDocument document = pane.displayedDocument;

        if (document != null) {

            workspaceManager.activateDocument(
                    document.getId()
            );
        }

        documentActivated.accept(document);

        updateToolbarState();
    }

    private void activateDocument(
            PaneState pane,
            MazeDocument document,
            boolean notifyBeforeSwitch
    ) {

        if (pane == null) {
            return;
        }

        MazeDocument previous = pane.displayedDocument;

        if (previous != document
                && notifyBeforeSwitch
                && previous != null) {

            beforeDocumentSwitch.accept(previous);
        }

        if (previous != null && previous != document) {

            detachCanvasFromDocument(
                    pane,
                    previous
            );
        }

        pane.displayedDocument = document;

        if (document == null) {

            showEmptyWorkspace(pane);

        } else {

            showTabs(pane);

            StackPane host =
                    pane.contentHosts.get(document.getId());

            if (host != null
                    && !host.getChildren().contains(pane.canvas)) {

                host.getChildren().setAll(
                        pane.canvas
                );
            }
        }

        if (pane == activePane) {

            if (document != null) {

                workspaceManager.activateDocument(
                        document.getId()
                );
            }

            documentActivated.accept(document);
        }

        updateToolbarState();
    }

    private void detachCanvasFromDocument(
            PaneState pane,
            MazeDocument document
    ) {

        if (pane == null || document == null) {
            return;
        }

        StackPane host =
                pane.contentHosts.get(document.getId());

        if (host != null) {
            host.getChildren().remove(pane.canvas);
        }
    }

    // -----------------------------------------------------------------
    // DOCUMENT MOVE / PANE CLOSE
    // -----------------------------------------------------------------

    public boolean moveActiveDocumentToOtherPane() {

        return moveDocumentToOtherPane(
                activePane == null
                        ? null
                        : activePane.displayedDocument
        );
    }

    public boolean moveDocumentToOtherPane(
            MazeDocument document
    ) {

        if (document == null || panes.size() < 2) {
            return false;
        }

        PaneState source =
                documentPanes.get(document.getId());

        if (source == null) {
            return false;
        }

        PaneState target = otherPane(source);

        if (source == target) {
            return false;
        }

        setActivePane(source);

        detachDocumentForTransfer(
                source,
                document,
                true
        );

        createTab(
                target,
                document
        );

        showTabs(target);

        selectTabWithoutNotification(
                target,
                target.tabs.get(document.getId())
        );

        setActivePane(target);

        activateDocument(
                target,
                document,
                false
        );

        return true;
    }

    /**
     * Closes a pane without closing its documents.
     * Every document is transferred into the remaining pane
     * before the split is removed.
     */
    private boolean closePane(PaneState pane) {

        if (panes.size() < 2
                || pane == null
                || !panes.contains(pane)) {

            return false;
        }

        PaneState remaining = pane == activePane
                ? nextPane(pane)
                : activePane;

        if (remaining == null || remaining == pane) {
            remaining = nextPane(pane);
        }

        MazeDocument preferredDocument =
                pane.displayedDocument;

        List<MazeDocument> documentsToMove =
                new ArrayList<>(pane.documents.values());

        changingPanes = true;

        try {

            for (MazeDocument document : documentsToMove) {

                detachDocumentForTransfer(
                        pane,
                        document,
                        false
                );

                createTab(
                        remaining,
                        document
                );
            }

        } finally {

            changingPanes = false;
        }

        /*
         * The remaining pane's canvas may still be attached to its
         * previously selected tab. Detach it before attaching it
         * to the preferred tab.
         */
        if (remaining.displayedDocument != null) {

            detachCanvasFromDocument(
                    remaining,
                    remaining.displayedDocument
            );

            remaining.displayedDocument = null;
        }

        /*
         * The remaining group becomes the sole workspace.
         * No document is closed.
         */
        if (preferredDocument != null
                && remaining.tabs.containsKey(preferredDocument.getId())) {

            selectTabWithoutNotification(
                    remaining,
                    remaining.tabs.get(preferredDocument.getId())
            );

            remaining.displayedDocument = preferredDocument;

            StackPane host =
                    remaining.contentHosts.get(preferredDocument.getId());

            if (host != null) {
                host.getChildren().setAll(remaining.canvas);
            }

        } else if (remaining.tabPane.getTabs().size() > 0) {

            Tab selected =
                    remaining.tabPane.getSelectionModel().getSelectedItem();

            MazeDocument selectedDocument =
                    findDocumentForTab(remaining, selected);

            if (selectedDocument == null) {

                selectedDocument =
                        remaining.documents.values().iterator().next();

                selectTabWithoutNotification(
                        remaining,
                        remaining.tabs.get(selectedDocument.getId())
                );
            }

            remaining.displayedDocument = selectedDocument;

            StackPane host =
                    remaining.contentHosts.get(selectedDocument.getId());

            if (host != null) {
                host.getChildren().setAll(remaining.canvas);
            }

        } else {

            remaining.displayedDocument = null;
        }

        panes.remove(pane);

        activePane = remaining;

        if (panes.size() == 1) {

            if (splitPane != null) {

                /*
                 * Detach the final pane from SplitPane before
                 * promoting it back to the single-workspace presentation.
                 */
                splitPane.getItems().clear();
            }

            splitPane = null;

            workspaceBody.getChildren().setAll(
                    remaining.root
            );

        } else if (splitPane != null) {

            splitPane.getItems().remove(pane.root);

            resetDividerPositions();
        }

        if (remaining.displayedDocument != null) {

            workspaceManager.activateDocument(
                    remaining.displayedDocument.getId()
            );
        }

        documentActivated.accept(
                remaining.displayedDocument
        );

        updatePaneAppearance();
        updateToolbarState();

        return true;
    }

    private void detachDocumentForTransfer(
            PaneState pane,
            MazeDocument document,
            boolean selectReplacement
    ) {

        UUID id = document.getId();

        boolean wasDisplayed =
                pane.displayedDocument == document;

        if (wasDisplayed) {
            detachCanvasFromDocument(pane, document);
        }

        Tab tab = pane.tabs.remove(id);

        if (tab != null) {

            pane.internalSelectionChange = true;

            try {

                pane.tabPane.getTabs().remove(tab);

            } finally {

                pane.internalSelectionChange = false;
            }
        }

        pane.contentHosts.remove(id);
        pane.documents.remove(id);
        pane.untitledNames.remove(id);

        documentPanes.remove(id);

        if (wasDisplayed) {

            pane.displayedDocument = null;

            if (selectReplacement
                    && !changingPanes
                    && !pane.tabPane.getTabs().isEmpty()) {

                Tab selected =
                        pane.tabPane.getSelectionModel().getSelectedItem();

                MazeDocument replacement =
                        findDocumentForTab(pane, selected);

                if (replacement == null) {

                    replacement =
                            pane.documents.values().iterator().next();

                    selectTabWithoutNotification(
                            pane,
                            pane.tabs.get(replacement.getId())
                    );
                }

                activateDocument(
                        pane,
                        replacement,
                        false
                );

            } else {

                showEmptyWorkspace(pane);

                if (pane == activePane && !changingPanes) {
                    documentActivated.accept(null);
                }
            }
        }
    }

    // -----------------------------------------------------------------
    // DOCUMENT CLOSURE
    // -----------------------------------------------------------------

    public boolean closeDocument(MazeDocument document) {

        if (document == null) {
            return false;
        }

        PaneState pane =
                documentPanes.get(document.getId());

        if (pane == null) {
            return false;
        }

        setActivePane(pane);

        selectDocumentWithoutPaneChange(
                pane,
                document
        );

        if (!confirmCloseDocument.test(document)) {
            return false;
        }

        boolean wasDisplayed =
                pane.displayedDocument == document;

        if (wasDisplayed) {

            beforeDocumentSwitch.accept(document);

            detachCanvasFromDocument(
                    pane,
                    document
            );
        }

        documentClosing.accept(document);

        UUID documentId = document.getId();

        Tab tab = pane.tabs.remove(documentId);

        pane.internalSelectionChange = true;

        try {

            if (tab != null) {
                pane.tabPane.getTabs().remove(tab);
            }

        } finally {

            pane.internalSelectionChange = false;
        }

        pane.contentHosts.remove(documentId);
        pane.documents.remove(documentId);
        pane.untitledNames.remove(documentId);

        documentPanes.remove(documentId);

        workspaceManager.closeDocument(documentId);

        if (wasDisplayed) {

            pane.displayedDocument = null;

            MazeDocument nextDocument = null;

            Tab selectedTab =
                    pane.tabPane.getSelectionModel().getSelectedItem();

            if (selectedTab != null) {

                nextDocument =
                        findDocumentForTab(pane, selectedTab);
            }

            if (nextDocument == null && !pane.documents.isEmpty()) {

                nextDocument =
                        pane.documents.values().iterator().next();

                selectTabWithoutNotification(
                        pane,
                        pane.tabs.get(nextDocument.getId())
                );
            }

            if (nextDocument != null) {

                activateDocument(
                        pane,
                        nextDocument,
                        false
                );

            } else {

                showEmptyWorkspace(pane);

                PaneState paneWithDocuments =
                        findOtherPaneWithDocuments(pane);

                if (pane == activePane
                        && paneWithDocuments != null) {

                    setActivePane(paneWithDocuments);

                } else if (pane == activePane) {

                    documentActivated.accept(null);
                }
            }
        }

        updateToolbarState();

        return true;
    }

    public boolean closeAllDocuments() {

        List<MazeDocument> documentsToClose =
                new ArrayList<>();

        for (PaneState pane : getPanes()) {
            documentsToClose.addAll(pane.documents.values());
        }

        for (MazeDocument document : documentsToClose) {

            if (documentPanes.containsKey(document.getId())
                    && !closeDocument(document)) {

                return false;
            }
        }

        return documentPanes.isEmpty();
    }

    // -----------------------------------------------------------------
    // TAB HELPERS
    // -----------------------------------------------------------------

    private void selectDocumentWithoutPaneChange(
            PaneState pane,
            MazeDocument document
    ) {

        Tab tab = pane.tabs.get(document.getId());

        if (tab == null) {
            return;
        }

        selectTabWithoutNotification(
                pane,
                tab
        );

        if (pane.displayedDocument != document) {

            activateDocument(
                    pane,
                    document,
                    false
            );
        }
    }

    private void selectTabWithoutNotification(
            PaneState pane,
            Tab tab
    ) {

        pane.internalSelectionChange = true;

        try {

            if (tab != null) {
                pane.tabPane.getSelectionModel().select(tab);
            } else {
                pane.tabPane.getSelectionModel().clearSelection();
            }

        } finally {

            pane.internalSelectionChange = false;
        }
    }

    private MazeDocument findDocumentForTab(
            PaneState pane,
            Tab tab
    ) {

        if (tab == null) {
            return null;
        }

        for (Map.Entry<UUID, Tab> entry : pane.tabs.entrySet()) {

            if (entry.getValue() == tab) {
                return pane.documents.get(entry.getKey());
            }
        }

        return null;
    }

    private void showTabs(PaneState pane) {

        if (pane.root.getCenter() != pane.tabPane) {
            pane.root.setCenter(pane.tabPane);
        }
    }

    private void showEmptyWorkspace(PaneState pane) {
        pane.root.setCenter(pane.emptyWorkspace);
    }

    private PaneState otherPane(PaneState pane) {
        return nextPane(pane);
    }

    private PaneState nextPane(PaneState pane) {

        int index = panes.indexOf(pane);

        if (index < 0 || panes.size() < 2) {
            return null;
        }

        return panes.get(
                (index + 1) % panes.size()
        );
    }

    private PaneState findOtherPaneWithDocuments(
            PaneState pane
    ) {

        if (panes.size() < 2) {
            return null;
        }

        int start = panes.indexOf(pane);

        for (int offset = 1; offset < panes.size(); offset++) {

            PaneState candidate =
                    panes.get((start + offset) % panes.size());

            if (!candidate.documents.isEmpty()) {
                return candidate;
            }
        }

        return null;
    }

    private List<PaneState> getPanes() {
        return List.copyOf(panes);
    }

    // -----------------------------------------------------------------
    // TAB TITLES
    // -----------------------------------------------------------------

    public void refreshTabTitles() {

        for (PaneState pane : getPanes()) {

            for (MazeDocument document : pane.documents.values()) {

                refreshTabTitle(
                        pane,
                        document
                );
            }
        }
    }

    private void refreshTabTitle(
            PaneState pane,
            MazeDocument document
    ) {

        UUID documentId = document.getId();

        Tab tab = pane.tabs.get(documentId);

        if (tab == null) {
            return;
        }

        String displayName = document.getDisplayName();

        if ("Untitled".equals(displayName)) {

            displayName = pane.untitledNames.computeIfAbsent(
                    documentId,
                    ignored -> "Untitled " + nextUntitledNumber++
            );
        }

        tab.setText(
                displayName + (document.isModified() ? " *" : "")
        );

        String tooltipText = document.getFilePath()
                .map(path -> path.toAbsolutePath().toString())
                .orElse("Unsaved maze document");

        tab.setTooltip(
                new Tooltip(tooltipText)
        );
    }

    // -----------------------------------------------------------------
    // DOCUMENT COMMAND API
    // -----------------------------------------------------------------

    /** Returns whether the active pane has a document that can be closed. */
    public boolean canCloseCurrentDocument() {

        return activePane != null
                && activePane.displayedDocument != null;
    }

    /**
     * Returns whether next/previous document navigation is meaningful in
     * the currently focused pane.
     *
     * Navigation intentionally stays pane-local so shortcuts never switch
     * focus to a different split workspace.
     */
    public boolean canNavigateDocuments() {

        return activePane != null
                && activePane.tabPane.getTabs().size() > 1;
    }

    /** Closes the selected document in the currently focused pane. */
    public boolean closeCurrentDocument() {

        return closeDocument(
                activePane == null
                        ? null
                        : activePane.displayedDocument
        );
    }

    /** Selects the next tab in the currently focused pane, wrapping at the end. */
    public boolean selectNextDocument() {
        return selectRelativeTab(activePane, 1);
    }

    /** Selects the previous tab in the currently focused pane, wrapping at the beginning. */
    public boolean selectPreviousDocument() {
        return selectRelativeTab(activePane, -1);
    }

    private boolean selectRelativeTab(
            PaneState pane,
            int direction
    ) {

        if (pane == null) {
            return false;
        }

        int count = pane.tabPane.getTabs().size();

        if (count < 2) {
            return false;
        }

        int currentIndex =
                pane.tabPane.getSelectionModel().getSelectedIndex();

        if (currentIndex < 0) {
            currentIndex = 0;
        }

        int nextIndex = Math.floorMod(
                currentIndex + direction,
                count
        );

        if (nextIndex == currentIndex) {
            return false;
        }

        pane.tabPane.getSelectionModel().select(nextIndex);

        return true;
    }

    // -----------------------------------------------------------------
    // PUBLIC ACCESS
    // -----------------------------------------------------------------

    /** Returns the TabPane belonging to the currently focused workspace pane. */
    public TabPane getTabPane() {
        return activePane == null ? null : activePane.tabPane;
    }

    /** Returns the document selected in the currently focused pane. */
    public MazeDocument getDisplayedDocument() {
        return activePane == null ? null : activePane.displayedDocument;
    }

    /** Returns the total number of open document tabs across both panes. */
    public int getOpenTabCount() {
        return documentPanes.size();
    }

    public List<MazeDocument> getOpenDocuments() {

        List<MazeDocument> result = new ArrayList<>();

        for (PaneState pane : getPanes()) {
            result.addAll(pane.documents.values());
        }

        return List.copyOf(result);
    }

    public MazeCanvas getCanvasForDocument(
            MazeDocument document
    ) {

        if (document == null) {
            return getCanvasForActivePane();
        }

        PaneState pane =
                documentPanes.get(document.getId());

        return pane == null
                ? getCanvasForActivePane()
                : pane.canvas;
    }

    public MazeCanvas getCanvasForActivePane() {
        return activePane == null ? null : activePane.canvas;
    }

    /**
     * Returns whether a document currently occupies the selected tab in
     * its own pane. A document can be visible in the inactive pane too.
     */
    public boolean isDocumentDisplayed(MazeDocument document) {

        if (document == null) {
            return false;
        }

        PaneState pane =
                documentPanes.get(document.getId());

        return pane != null
                && pane.displayedDocument == document;
    }

    public MazeDocument getDocumentForCanvas(
            MazeCanvas canvas
    ) {

        if (canvas == null) {
            return null;
        }

        for (PaneState pane : getPanes()) {

            if (pane.canvas == canvas) {
                return pane.displayedDocument;
            }
        }

        return null;
    }

    public List<MazeCanvas> getCanvases() {

        List<MazeCanvas> result =
                new ArrayList<>(2);

        for (PaneState pane : getPanes()) {
            result.add(pane.canvas);
        }

        return List.copyOf(result);
    }

    public MazeCanvas getPrimaryCanvas() {
        return panes.isEmpty() ? null : panes.get(0).canvas;
    }

    public void focusActivePane() {

        if (activePane != null) {
            activePane.tabPane.requestFocus();
        }
    }
}