package com.greytimes.mazinstuff.view.shell;

import com.greytimes.mazinstuff.controller.MazeFileManager;
import com.greytimes.mazinstuff.document.MazeDocument;
import com.greytimes.mazinstuff.workspace.WorkspaceManager;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;

import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tooltip;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;

import javafx.stage.Stage;

import java.nio.file.Path;

import java.util.List;
import java.util.Objects;

/**
 * Installs the complete document file lifecycle menu.
 *
 * The existing menu bar is retained. Only its File menu is replaced.
 */
public final class MazeFileMenuBuilder {

    private final Stage owner;

    private final MazeFileManager fileManager;

    private final MazeDocumentTabManager tabManager;

    private final WorkspaceManager workspaceManager;

    private final Runnable createNewDocument;

    private final Runnable exitApplication;

    private final Menu fileMenu = new Menu("File");

    private final Menu openRecentMenu = new Menu("Open Recent");

    private final MenuItem saveItem = new MenuItem("Save");

    private final MenuItem saveAsItem = new MenuItem("Save As...");

    private final MenuItem closeItem = new MenuItem("Close Maze");

    private final MenuItem closeAllItem = new MenuItem("Close All");

    public MazeFileMenuBuilder(
            Stage owner,
            Scene scene,
            MazeFileManager fileManager,
            MazeDocumentTabManager tabManager,
            WorkspaceManager workspaceManager,
            Runnable createNewDocument,
            Runnable exitApplication
    ) {

        this.owner = Objects.requireNonNull(
                owner,
                "Stage cannot be null."
        );

        Objects.requireNonNull(
                scene,
                "Scene cannot be null."
        );

        this.fileManager = Objects.requireNonNull(
                fileManager,
                "File manager cannot be null."
        );

        this.tabManager = Objects.requireNonNull(
                tabManager,
                "Tab manager cannot be null."
        );

        this.workspaceManager = Objects.requireNonNull(
                workspaceManager,
                "Workspace manager cannot be null."
        );

        this.createNewDocument = Objects.requireNonNull(
                createNewDocument,
                "New-document callback cannot be null."
        );

        this.exitApplication = Objects.requireNonNull(
                exitApplication,
                "Exit callback cannot be null."
        );

        MenuBar menuBar = findMenuBar(scene.getRoot());

        if (menuBar == null) {
            throw new IllegalStateException(
                    "Could not find the application's MenuBar."
            );
        }

        configureMenuItems();

        buildFileMenu();

        replaceExistingFileMenu(menuBar);

        fileMenu.setOnShowing(
                event -> refreshMenuState()
        );

        openRecentMenu.setOnShowing(
                event -> refreshRecentFiles()
        );

        refreshMenuState();
    }

    // MENU BUILDING

    private void buildFileMenu() {

        MenuItem newMazeItem =
                new MenuItem("New Maze");

        newMazeItem.setAccelerator(
                shortcut(KeyCode.N)
        );

        newMazeItem.setOnAction(
                event -> createNewDocument.run()
        );

        MenuItem openMazeItem =
                new MenuItem("Open Maze...");

        openMazeItem.setAccelerator(
                shortcut(KeyCode.O)
        );

        openMazeItem.setOnAction(
                event -> fileManager.openCurrent()
        );

        saveItem.setAccelerator(
                shortcut(KeyCode.S)
        );

        saveItem.setOnAction(
                event -> fileManager.saveCurrent()
        );

        saveAsItem.setAccelerator(
                shortcut(KeyCode.S, KeyCombination.SHIFT_DOWN)
        );

        saveAsItem.setOnAction(
                event -> fileManager.saveAsCurrent()
        );

        closeItem.setAccelerator(
                shortcut(KeyCode.W)
        );

        closeItem.setOnAction(
                event -> closeActiveDocument()
        );

        closeAllItem.setAccelerator(
                shortcut(KeyCode.W, KeyCombination.SHIFT_DOWN)
        );

        closeAllItem.setOnAction(
                event -> tabManager.closeAllDocuments()
        );

        MenuItem exitItem =
                new MenuItem("Exit");

        exitItem.setAccelerator(
                shortcut(KeyCode.Q)
        );

        exitItem.setOnAction(
                event -> exitApplication.run()
        );

        fileMenu.getItems().setAll(
                newMazeItem,
                openMazeItem,
                openRecentMenu,
                new SeparatorMenuItem(),
                saveItem,
                saveAsItem,
                new SeparatorMenuItem(),
                closeItem,
                closeAllItem,
                new SeparatorMenuItem(),
                exitItem
        );
    }

    private void configureMenuItems() {

        saveItem.setDisable(true);

        saveAsItem.setDisable(true);

        closeItem.setDisable(true);

        closeAllItem.setDisable(true);
    }

    private void replaceExistingFileMenu(MenuBar menuBar) {

        menuBar.getMenus().removeIf(
                menu -> "File".equalsIgnoreCase(menu.getText())
        );

        menuBar.getMenus().add(
                0,
                fileMenu
        );
    }

    // RECENT FILES

    /**
     * Rebuilds the Open Recent submenu.
     *
     * This is public so MazeFileManager can refresh it immediately
     * after a successful save or load.
     */
    public void refreshRecentFiles() {

        List<Path> recentFiles =
                fileManager.getRecentFiles();

        openRecentMenu.getItems().clear();

        if (recentFiles.isEmpty()) {

            MenuItem emptyItem =
                    new MenuItem("No Recent Files");

            emptyItem.setDisable(true);

            openRecentMenu.getItems().add(emptyItem);

            openRecentMenu.setDisable(true);

            return;
        }

        openRecentMenu.setDisable(false);

        for (Path path : recentFiles) {

            String label = path.getFileName() == null
                    ? path.toString()
                    : path.getFileName().toString();

            MenuItem item = new MenuItem(label);

            item.setOnAction(
                    event -> fileManager.openFile(path)
            );

            openRecentMenu.getItems().add(item);
        }

        openRecentMenu.getItems().add(
                new SeparatorMenuItem()
        );

        MenuItem clearItem =
                new MenuItem("Clear Recent Files");

        clearItem.setOnAction(
                event -> {
                    fileManager.clearRecentFiles();
                    refreshRecentFiles();
                }
        );

        openRecentMenu.getItems().add(clearItem);
    }

    // MENU STATE

    private void refreshMenuState() {

        MazeDocument activeDocument =
                workspaceManager.getActiveDocument();

        boolean hasDocument = activeDocument != null;

        boolean hasMaze = hasDocument
                && activeDocument.getGrid() != null;

        saveItem.setDisable(!hasMaze);

        saveAsItem.setDisable(!hasMaze);

        closeItem.setDisable(!hasDocument);

        closeAllItem.setDisable(
                tabManager.getOpenTabCount() == 0
        );

        refreshRecentFiles();
    }

    // DOCUMENT CLOSING

    private void closeActiveDocument() {

        MazeDocument activeDocument =
                workspaceManager.getActiveDocument();

        if (activeDocument != null) {
            tabManager.closeDocument(activeDocument);
        }
    }

    // MENU BAR LOOKUP

    private static MenuBar findMenuBar(Node node) {

        if (node instanceof MenuBar menuBar) {
            return menuBar;
        }

        if (node instanceof Parent parent) {

            for (Node child : parent.getChildrenUnmodifiable()) {

                MenuBar result = findMenuBar(child);

                if (result != null) {
                    return result;
                }
            }
        }

        return null;
    }

    // KEYBOARD SHORTCUTS

    private static KeyCodeCombination shortcut(
            KeyCode keyCode,
            KeyCombination.Modifier... modifiers
    ) {

        KeyCombination.Modifier[] allModifiers =
                new KeyCombination.Modifier[modifiers.length + 1];

        allModifiers[0] = KeyCombination.SHORTCUT_DOWN;

        System.arraycopy(
                modifiers,
                0,
                allModifiers,
                1,
                modifiers.length
        );

        return new KeyCodeCombination(
                keyCode,
                allModifiers
        );
    }

    public Menu getFileMenu() {
        return fileMenu;
    }

    public Menu getOpenRecentMenu() {
        return openRecentMenu;
    }
}