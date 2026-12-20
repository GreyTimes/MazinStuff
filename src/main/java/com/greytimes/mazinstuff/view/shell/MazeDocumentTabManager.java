package com.greytimes.mazinstuff.view.shell;

import com.greytimes.mazinstuff.document.MazeDocument;
import com.greytimes.mazinstuff.view.rendering.MazeCanvas;
import com.greytimes.mazinstuff.workspace.WorkspaceManager;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Manages the JavaFX tabs representing open maze documents.
 *
 * Each tab is associated with one distinct MazeDocument.
 *
 * The application uses one shared MazeCanvas. When the selected
 * tab changes, that Canvas is moved into the selected tab's
 * viewport and displays the selected document's state.
 *
 * The actual maze state remains owned by MazeDocument.
 */
public final class MazeDocumentTabManager {

    // DEPENDENCIES

    private final WorkspaceManager workspaceManager;
    private final MazeCanvas mazeCanvas;
    private final StackPane workspaceContainer;

    private final Consumer<MazeDocument> beforeDocumentSwitch;
    private final Consumer<MazeDocument> documentActivated;
    private final Predicate<MazeDocument> confirmCloseDocument;

    // UI

    private final TabPane tabPane = new TabPane();

    private final StackPane emptyWorkspace = new StackPane();

    // TAB STORAGE

    private final Map<UUID, Tab> tabs =
            new LinkedHashMap<>();

    private final Map<UUID, StackPane> contentHosts =
            new LinkedHashMap<>();

    private final Map<UUID, String> untitledNames =
            new LinkedHashMap<>();

    // STATE

    private MazeDocument displayedDocument;

    private boolean internalSelectionChange;

    private int nextUntitledNumber = 1;

    // CONSTRUCTOR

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

        this.mazeCanvas = Objects.requireNonNull(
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
                "Document activation callback cannot be null."
        );

        this.confirmCloseDocument = Objects.requireNonNull(
                confirmCloseDocument,
                "Document close callback cannot be null."
        );

        initializeTabPane();
        initializeEmptyWorkspace();
        initializeWorkspaceContainer();
        initializeSelectionListener();
    }

    // --------------------------------------------------
    // INITIALIZATION
    // --------------------------------------------------

    private void initializeTabPane() {

        tabPane.setId("maze-document-tabs");

        tabPane.setTabClosingPolicy(
                TabPane.TabClosingPolicy.ALL_TABS
        );

        tabPane.setTabDragPolicy(
                TabPane.TabDragPolicy.REORDER
        );

        tabPane.setMinSize(0, 0);
    }

    private void initializeEmptyWorkspace() {

        Label title = new Label("No Maze Open");

        title.setStyle(
                "-fx-font-size: 19px; " +
                        "-fx-font-weight: bold;"
        );

        Label description = new Label(
                "Create a new maze or open an existing .maze file " +
                        "using the application toolbar."
        );

        description.setWrapText(true);
        description.setMaxWidth(360);
        description.setAlignment(Pos.CENTER);

        VBox content = new VBox(
                10,
                title,
                description
        );

        content.setAlignment(Pos.CENTER);

        emptyWorkspace.getChildren().setAll(content);
        emptyWorkspace.setId("empty-maze-workspace");
    }

    private void initializeWorkspaceContainer() {

        /*
         * MazeUIBuilder originally places the shared MazeCanvas
         * directly inside this StackPane.
         *
         * Replace that child with the tab interface. The Canvas
         * will be placed inside the selected document's viewport.
         */

        workspaceContainer.getChildren().setAll(
                tabPane,
                emptyWorkspace
        );

        updateWorkspaceVisibility();
    }

    private void initializeSelectionListener() {

        tabPane.getSelectionModel()
                .selectedItemProperty()
                .addListener((obs, oldTab, newTab) -> {

                    if (internalSelectionChange || newTab == null) {
                        return;
                    }

                    MazeDocument document =
                            findDocumentForTab(newTab);

                    if (document != null) {
                        activateDocument(document, false);
                    }
                });
    }

    // --------------------------------------------------
    // INITIAL DOCUMENT
    // --------------------------------------------------

    /**
     * Registers and displays the application's initial document.
     *
     * The document may already have been registered by
     * WorkspaceManager.createDocument().
     */
    public void addInitialDocument(MazeDocument document) {

        Objects.requireNonNull(
                document,
                "Initial document cannot be null."
        );

        workspaceManager.addDocument(document);

        createTab(document);

        activateDocument(document, true);
    }

    // --------------------------------------------------
    // DOCUMENT CREATION
    // --------------------------------------------------

    /**
     * Creates a new independent MazeDocument and opens it
     * in a new tab.
     *
     * The previously active document is not replaced.
     */
    public MazeDocument createNewDocument() {

        MazeDocument previousDocument =
                workspaceManager.getActiveDocument();

        if (previousDocument != null) {
            beforeDocumentSwitch.accept(previousDocument);
        }

        MazeDocument document =
                workspaceManager.createDocument();

        createTab(document);

        /*
         * WorkspaceManager.createDocument() has already made
         * this document active. We therefore skip the second
         * before-switch callback.
         */
        activateDocument(document, true);

        return document;
    }

    // --------------------------------------------------
    // TAB CREATION
    // --------------------------------------------------

    private void createTab(MazeDocument document) {

        UUID documentId = document.getId();

        if (tabs.containsKey(documentId)) {
            return;
        }

        StackPane contentHost = new StackPane();

        contentHost.setMinSize(0, 0);
        contentHost.setAlignment(Pos.CENTER);

        Tab tab = new Tab();

        tab.setClosable(true);
        tab.setContent(contentHost);

        tab.setOnCloseRequest(event -> {

            /*
             * Closing is handled here because the document
             * manager must also update WorkspaceManager.
             */
            event.consume();

            closeDocument(document);
        });

        tabs.put(documentId, tab);
        contentHosts.put(documentId, contentHost);

        tabPane.getTabs().add(tab);

        refreshTabTitle(document);
        updateWorkspaceVisibility();
    }

    // --------------------------------------------------
    // DOCUMENT ACTIVATION
    // --------------------------------------------------

    /**
     * Selects an already-open document.
     */
    public boolean selectDocument(MazeDocument document) {

        if (document == null || !tabs.containsKey(document.getId())) {
            return false;
        }

        activateDocument(document, false);

        return true;
    }

    /**
     * Changes the active document and moves the shared Canvas
     * into that document's viewport.
     *
     * @param switchAlreadyPrepared true when the caller has
     *                              already handled the previous
     *                              document's deactivation.
     */
    private void activateDocument(
            MazeDocument document,
            boolean switchAlreadyPrepared
    ) {

        if (document == null) {
            return;
        }

        UUID documentId = document.getId();

        Tab tab = tabs.get(documentId);

        if (tab == null) {
            return;
        }

        boolean changingDocument =
                displayedDocument != document;

        if (changingDocument && !switchAlreadyPrepared
                && displayedDocument != null) {

            beforeDocumentSwitch.accept(displayedDocument);
        }

        if (!workspaceManager.activateDocument(documentId)) {
            return;
        }

        if (changingDocument) {

            displayedDocument = document;

            attachCanvasToDocument(document);

            documentActivated.accept(document);
        }

        selectTabOnly(tab);

        updateWorkspaceVisibility();
        refreshTabTitle(document);
    }

    // --------------------------------------------------
    // CANVAS MANAGEMENT
    // --------------------------------------------------

    /**
     * Moves the existing Canvas into the selected document tab.
     *
     * No additional MazeCanvas or shared MazeGrid is created.
     */
    private void attachCanvasToDocument(MazeDocument document) {

        StackPane targetHost =
                contentHosts.get(document.getId());

        if (targetHost == null) {
            return;
        }

        detachCanvasFromCurrentParent();

        targetHost.getChildren().setAll(mazeCanvas);
        StackPane.setAlignment(mazeCanvas, Pos.CENTER);
    }

    private void detachCanvasFromCurrentParent() {

        if (mazeCanvas.getParent() instanceof Pane parent) {
            parent.getChildren().remove(mazeCanvas);
        }
    }

    // --------------------------------------------------
    // DOCUMENT CLOSURE
    // --------------------------------------------------

    private void closeDocument(MazeDocument document) {

        if (document == null) {
            return;
        }

        /*
         * The callback may activate the document when the user
         * chooses Save for a non-active tab.
         */
        if (!confirmCloseDocument.test(document)) {
            return;
        }

        UUID documentId = document.getId();

        boolean wasDisplayed =
                displayedDocument == document;

        if (wasDisplayed) {
            beforeDocumentSwitch.accept(document);
        }

        Tab tab = tabs.remove(documentId);

        contentHosts.remove(documentId);
        untitledNames.remove(documentId);

        /*
         * Prevent the automatic selection change caused by
         * removing a tab from activating an unintended document.
         */
        internalSelectionChange = true;

        try {

            if (tab != null) {
                tabPane.getTabs().remove(tab);
            }

        } finally {
            internalSelectionChange = false;
        }

        workspaceManager.closeDocument(documentId);

        if (wasDisplayed) {
            displayedDocument = null;
        }

        MazeDocument nextDocument =
                workspaceManager.getActiveDocument();

        if (nextDocument == null) {

            detachCanvasFromCurrentParent();

            documentActivated.accept(null);

        } else if (displayedDocument != nextDocument) {

            /*
             * WorkspaceManager chooses the first remaining
             * document when the active document is closed.
             */
            activateDocument(nextDocument, true);

        } else {

            /*
             * Closing an inactive tab must not change the
             * currently displayed document.
             */
            Tab activeTab = tabs.get(nextDocument.getId());

            if (activeTab != null) {
                selectTabOnly(activeTab);
            }
        }

        updateWorkspaceVisibility();
        refreshTabTitles();
    }

    // --------------------------------------------------
    // TAB SELECTION
    // --------------------------------------------------

    private void selectTabOnly(Tab tab) {

        if (tab == null) {
            return;
        }

        internalSelectionChange = true;

        try {

            tabPane.getSelectionModel().select(tab);

        } finally {
            internalSelectionChange = false;
        }
    }

    private MazeDocument findDocumentForTab(Tab targetTab) {

        if (targetTab == null) {
            return null;
        }

        for (Map.Entry<UUID, Tab> entry : tabs.entrySet()) {

            if (entry.getValue() == targetTab) {

                return workspaceManager
                        .findDocument(entry.getKey())
                        .orElse(null);
            }
        }

        return null;
    }

    // --------------------------------------------------
    // KEYBOARD NAVIGATION
    // --------------------------------------------------

    /**
     * Handles document-tab keyboard shortcuts.
     *
     * Ctrl+Tab       -> next document
     * Ctrl+Shift+Tab -> previous document
     * Ctrl+PageDown  -> next document
     * Ctrl+PageUp    -> previous document
     * Ctrl+W         -> close active document
     *
     * @return true when the event was handled.
     */
    public boolean handleKeyboardShortcut(KeyEvent event) {

        if (event == null || !event.isControlDown()) {
            return false;
        }

        KeyCode code = event.getCode();

        if (code == KeyCode.TAB
                || code == KeyCode.PAGE_DOWN) {

            selectRelativeDocument(
                    event.isShiftDown() ? -1 : 1
            );

            event.consume();

            return true;
        }

        if (code == KeyCode.PAGE_UP) {

            selectRelativeDocument(-1);

            event.consume();

            return true;
        }

        if (code == KeyCode.W) {

            MazeDocument activeDocument =
                    workspaceManager.getActiveDocument();

            if (activeDocument != null) {
                closeDocument(activeDocument);
            }

            event.consume();

            return true;
        }

        return false;
    }

    private void selectRelativeDocument(int direction) {

        int count = tabPane.getTabs().size();

        if (count < 2) {
            return;
        }

        int currentIndex =
                tabPane.getSelectionModel().getSelectedIndex();

        if (currentIndex < 0) {
            currentIndex = 0;
        }

        int nextIndex = Math.floorMod(
                currentIndex + direction,
                count
        );

        Tab nextTab = tabPane.getTabs().get(nextIndex);

        MazeDocument document = findDocumentForTab(nextTab);

        if (document != null) {
            activateDocument(document, false);
        }
    }

    // --------------------------------------------------
    // TAB TITLES
    // --------------------------------------------------

    /**
     * Refreshes all tab titles.
     *
     * Unsaved documents receive an asterisk.
     */
    public void refreshTabTitles() {

        for (UUID documentId : tabs.keySet()) {

            workspaceManager.findDocument(documentId)
                    .ifPresent(this::refreshTabTitle);
        }
    }

    private void refreshTabTitle(MazeDocument document) {

        if (document == null) {
            return;
        }

        Tab tab = tabs.get(document.getId());

        if (tab == null) {
            return;
        }

        String displayName = document.getDisplayName();

        /*
         * Multiple unsaved documents should not all appear
         * under an indistinguishable "Untitled" tab name.
         */
        if ("Untitled".equals(displayName)) {

            displayName = untitledNames.computeIfAbsent(
                    document.getId(),
                    ignored -> "Untitled " + nextUntitledNumber++
            );
        }

        if (document.isModified()) {
            displayName += " *";
        }

        tab.setText(displayName);

        tab.setTooltip(
                new Tooltip(
                        document.getFilePath()
                                .map(path -> path.toString())
                                .orElse("Unsaved maze document")
                )
        );
    }

    // --------------------------------------------------
    // EMPTY WORKSPACE
    // --------------------------------------------------

    private void updateWorkspaceVisibility() {

        boolean hasDocuments = !tabs.isEmpty();

        tabPane.setVisible(hasDocuments);
        tabPane.setManaged(hasDocuments);

        emptyWorkspace.setVisible(!hasDocuments);
        emptyWorkspace.setManaged(!hasDocuments);
    }

    // --------------------------------------------------
    // PUBLIC ACCESS
    // --------------------------------------------------

    public TabPane getTabPane() {
        return tabPane;
    }

    public MazeDocument getDisplayedDocument() {
        return displayedDocument;
    }

    public int getOpenTabCount() {
        return tabs.size();
    }
}