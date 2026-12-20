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

public final class MazeDocumentTabManager {

    private final WorkspaceManager workspaceManager;

    private final MazeCanvas mazeCanvas;

    private final StackPane workspaceContainer;

    private final Consumer<MazeDocument> beforeDocumentSwitch;

    private final Consumer<MazeDocument> documentActivated;

    private final Predicate<MazeDocument> confirmCloseDocument;

    private Consumer<MazeDocument> documentClosing =
            document -> { };

    private final TabPane tabPane = new TabPane();

    private final StackPane emptyWorkspace = new StackPane();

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

    private int nextUntitledNumber = 1;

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
                "Document-activated callback cannot be null."
        );

        this.confirmCloseDocument = Objects.requireNonNull(
                confirmCloseDocument,
                "Document-close confirmation callback cannot be null."
        );

        configureTabPane();

        configureEmptyWorkspace();

        installSelectionListener();

        workspaceContainer.getChildren().setAll(
                emptyWorkspace
        );
    }

    // CALLBACKS

    public void setDocumentClosingCallback(
            Consumer<MazeDocument> documentClosing
    ) {

        this.documentClosing = Objects.requireNonNull(
                documentClosing,
                "Document-closing callback cannot be null."
        );
    }

    // TAB PANE

    private void configureTabPane() {

        tabPane.setTabClosingPolicy(
                TabPane.TabClosingPolicy.ALL_TABS
        );

        tabPane.setMinSize(0, 0);
    }

    private void configureEmptyWorkspace() {

        Label title = new Label("No Maze Open");

        title.setStyle(
                "-fx-font-size: 19px; -fx-font-weight: bold;"
        );

        Label description = new Label(
                "Create a new maze or open an existing .maze file."
        );

        description.setStyle("-fx-opacity: 0.7;");

        VBox message = new VBox(
                8,
                title,
                description
        );

        message.setAlignment(Pos.CENTER);

        emptyWorkspace.getChildren().setAll(message);
    }

    private void installSelectionListener() {

        tabPane.getSelectionModel()
                .selectedItemProperty()
                .addListener((observable, oldTab, newTab) -> {

                    if (internalSelectionChange) {
                        return;
                    }

                    MazeDocument selectedDocument =
                            findDocumentForTab(newTab);

                    if (selectedDocument != null) {
                        activateDocument(
                                selectedDocument,
                                true
                        );
                    }
                });
    }

    // INITIAL DOCUMENT

    public void addInitialDocument(MazeDocument document) {

        Objects.requireNonNull(
                document,
                "Initial document cannot be null."
        );

        if (documents.containsKey(document.getId())) {
            return;
        }

        createTab(document);

        showTabs();

        selectTabWithoutNotification(
                tabs.get(document.getId())
        );

        activateDocument(
                document,
                false
        );
    }

    // DOCUMENT CREATION

    public MazeDocument createNewDocument() {

        if (displayedDocument != null) {
            beforeDocumentSwitch.accept(displayedDocument);
        }

        MazeDocument document =
                workspaceManager.createDocument();

        createTab(document);

        showTabs();

        selectTabWithoutNotification(
                tabs.get(document.getId())
        );

        activateDocument(
                document,
                false
        );

        return document;
    }

    /**
     * Returns the existing document for a path when it is already open.
     * Otherwise creates and activates a new document tab.
     *
     * The caller should only populate the returned document when it
     * has just been created. MazeFileManager checks duplicate paths
     * before invoking this callback.
     */
    public MazeDocument openDocumentForFile(Path filePath) {

        Objects.requireNonNull(
                filePath,
                "File path cannot be null."
        );

        Path normalizedPath = filePath
                .toAbsolutePath()
                .normalize();

        for (MazeDocument document : documents.values()) {

            boolean samePath = document.getFilePath()
                    .map(path -> path.toAbsolutePath()
                            .normalize()
                            .equals(normalizedPath))
                    .orElse(false);

            if (samePath) {

                selectDocument(document);

                return document;
            }
        }

        return createNewDocument();
    }

    private void createTab(MazeDocument document) {

        UUID documentId = document.getId();

        if (tabs.containsKey(documentId)) {
            return;
        }

        documents.put(
                documentId,
                document
        );

        if ("Untitled".equals(document.getDisplayName())) {

            untitledNames.put(
                    documentId,
                    "Untitled " + nextUntitledNumber++
            );
        }

        StackPane contentHost = new StackPane();

        contentHost.setMinSize(0, 0);

        Tab tab = new Tab();

        tab.setClosable(true);

        tab.setContent(contentHost);

        tab.setOnCloseRequest(event -> {

            event.consume();

            closeDocument(document);
        });

        tabs.put(
                documentId,
                tab
        );

        contentHosts.put(
                documentId,
                contentHost
        );

        internalSelectionChange = true;

        try {
            tabPane.getTabs().add(tab);
        } finally {
            internalSelectionChange = false;
        }

        refreshTabTitle(document);
    }

    // DOCUMENT SELECTION

    public boolean selectDocument(MazeDocument document) {

        if (document == null) {
            return false;
        }

        Tab tab = tabs.get(document.getId());

        if (tab == null) {
            return false;
        }

        showTabs();

        tabPane.getSelectionModel().select(tab);

        return displayedDocument == document;
    }

    // DOCUMENT CLOSURE

    public boolean closeDocument(MazeDocument document) {

        if (document == null) {
            return false;
        }

        UUID documentId = document.getId();

        if (!documents.containsKey(documentId)) {
            return false;
        }

        /*
         * Confirmation is performed before any task or resource
         * belonging to this document is stopped.
         */
        if (!confirmCloseDocument.test(document)) {
            return false;
        }

        boolean wasDisplayed =
                displayedDocument == document;

        if (wasDisplayed) {

            beforeDocumentSwitch.accept(document);

            detachCanvasFromDocument(document);
        }

        // RELEASE THE DOCUMENT'S RESOURCES

        documentClosing.accept(document);

        Tab tab = tabs.get(documentId);

        internalSelectionChange = true;

        try {

            if (tab != null) {
                tabPane.getTabs().remove(tab);
            }

            tabs.remove(documentId);

            contentHosts.remove(documentId);

            documents.remove(documentId);

            untitledNames.remove(documentId);

            workspaceManager.closeDocument(documentId);

        } finally {
            internalSelectionChange = false;
        }

        MazeDocument nextDocument =
                workspaceManager.getActiveDocument();

        if (nextDocument != null
                && !documents.containsKey(nextDocument.getId())) {
            nextDocument = null;
        }

        if (nextDocument == null) {

            detachCanvasFromDocument(displayedDocument);

            displayedDocument = null;

            showEmptyWorkspace();

            documentActivated.accept(null);

            return true;
        }

        showTabs();

        selectTabWithoutNotification(
                tabs.get(nextDocument.getId())
        );

        activateDocument(
                nextDocument,
                false
        );

        return true;
    }

    /**
     * Closes every open document.
     *
     * Each modified document is confirmed separately using the
     * same Save / Discard / Cancel callback as an individual close.
     *
     * Returns false immediately when the user cancels a close.
     */
    public boolean closeAllDocuments() {

        List<MazeDocument> documentsToClose =
                new ArrayList<>(documents.values());

        for (MazeDocument document : documentsToClose) {

            if (documents.containsKey(document.getId())) {

                if (!closeDocument(document)) {
                    return false;
                }
            }
        }

        return documents.isEmpty();
    }

    // DOCUMENT ACTIVATION

    private void activateDocument(
            MazeDocument document,
            boolean notifyBeforeSwitch
    ) {

        if (document == null) {
            return;
        }

        if (displayedDocument == document) {

            workspaceManager.activateDocument(
                    document.getId()
            );

            return;
        }

        MazeDocument previousDocument =
                displayedDocument;

        if (notifyBeforeSwitch
                && previousDocument != null) {

            beforeDocumentSwitch.accept(
                    previousDocument
            );
        }

        workspaceManager.activateDocument(
                document.getId()
        );

        detachCanvasFromDocument(previousDocument);

        displayedDocument = document;

        showTabs();

        StackPane contentHost =
                contentHosts.get(document.getId());

        if (contentHost != null) {
            contentHost.getChildren().setAll(mazeCanvas);
        }

        documentActivated.accept(document);
    }

    private void detachCanvasFromDocument(
            MazeDocument document
    ) {

        if (document == null) {
            return;
        }

        StackPane contentHost =
                contentHosts.get(document.getId());

        if (contentHost != null) {
            contentHost.getChildren().remove(mazeCanvas);
        }
    }

    // SELECTION HELPERS

    private void selectTabWithoutNotification(Tab tab) {

        internalSelectionChange = true;

        try {

            if (tab != null) {
                tabPane.getSelectionModel().select(tab);
            } else {
                tabPane.getSelectionModel().clearSelection();
            }

        } finally {
            internalSelectionChange = false;
        }
    }

    private MazeDocument findDocumentForTab(Tab tab) {

        if (tab == null) {
            return null;
        }

        for (Map.Entry<UUID, Tab> entry : tabs.entrySet()) {

            if (entry.getValue() == tab) {
                return documents.get(entry.getKey());
            }
        }

        return null;
    }

    // WORKSPACE PRESENTATION

    private void showTabs() {

        if (!workspaceContainer.getChildren().contains(tabPane)) {
            workspaceContainer.getChildren().setAll(tabPane);
        }
    }

    private void showEmptyWorkspace() {
        workspaceContainer.getChildren().setAll(emptyWorkspace);
    }

    // TAB TITLES

    public void refreshTabTitles() {

        for (MazeDocument document : documents.values()) {
            refreshTabTitle(document);
        }
    }

    private void refreshTabTitle(MazeDocument document) {

        UUID documentId = document.getId();

        Tab tab = tabs.get(documentId);

        if (tab == null) {
            return;
        }

        String displayName = document.getDisplayName();

        if ("Untitled".equals(displayName)) {

            displayName = untitledNames.computeIfAbsent(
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

    // KEYBOARD SHORTCUTS

    /**
     * Supported shortcuts:
     *
     * Ctrl+Tab        Next tab
     * Ctrl+Shift+Tab  Previous tab
     * Ctrl+PageDown   Next tab
     * Ctrl+PageUp     Previous tab
     * Ctrl+W          Close active tab
     */
    public boolean handleKeyboardShortcut(KeyEvent event) {

        if (event == null
                || !event.isControlDown()
                || tabs.isEmpty()) {
            return false;
        }

        KeyCode code = event.getCode();

        if (code == KeyCode.TAB) {

            selectRelativeTab(
                    event.isShiftDown() ? -1 : 1
            );

            return true;
        }

        if (code == KeyCode.PAGE_DOWN) {

            selectRelativeTab(1);

            return true;
        }

        if (code == KeyCode.PAGE_UP) {

            selectRelativeTab(-1);

            return true;
        }

        if (code == KeyCode.W && !event.isShiftDown()) {

            closeDocument(displayedDocument);

            return true;
        }

        return false;
    }

    private void selectRelativeTab(int direction) {

        int count = tabPane.getTabs().size();

        if (count == 0) {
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

        tabPane.getSelectionModel().select(nextIndex);
    }

    // PUBLIC ACCESS

    public TabPane getTabPane() {
        return tabPane;
    }

    public MazeDocument getDisplayedDocument() {
        return displayedDocument;
    }

    public int getOpenTabCount() {
        return tabs.size();
    }

    public List<MazeDocument> getOpenDocuments() {
        return List.copyOf(documents.values());
    }
}