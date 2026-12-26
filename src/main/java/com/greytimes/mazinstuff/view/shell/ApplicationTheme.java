package com.greytimes.mazinstuff.view.shell;

import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.scene.Scene;
import javafx.scene.control.ToggleButton;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

import java.net.URL;
import java.util.Objects;

/**
 * Installs the application-wide JavaFX theme and keeps owned windows in sync.
 *
 * This theme styles application chrome only. Maze colors and rendering presets
 * remain owned by MazeThemeConfig.
 */
public final class ApplicationTheme {

    private static final String DARK_CLASS = "app-theme-dark";
    private static final String LIGHT_CLASS = "app-theme-light";
    private static final String STYLESHEET = "/application-theme.css";

    private ApplicationTheme() {
    }

    /**
     * Installs the application stylesheet and binds its mode to the theme toggle.
     * Owned floating windows, dialogs and popup windows receive the same theme.
     */
    public static void install(
            Scene scene,
            ToggleButton themeToggle,
            Stage owner
    ) {
        Objects.requireNonNull(scene, "Scene cannot be null.");
        Objects.requireNonNull(themeToggle, "Theme toggle cannot be null.");

        apply(scene, themeToggle.isSelected());
        decorateAfterLayout(scene);

        themeToggle.selectedProperty().addListener(
                (observable, oldValue, darkMode) ->
                        applyToOwnedWindows(scene, owner, darkMode)
        );

        if (owner != null) {
            owner.sceneProperty().addListener(
                    (observable, oldScene, newScene) -> {
                        if (newScene != null) {
                            apply(newScene, themeToggle.isSelected());
                            decorateAfterLayout(newScene);
                        }
                    }
            );

            // Floating panels, dialogs and popups create their own Scene objects.
            // Apply the current theme as soon as each owned window is shown.
            ListChangeListener<Window> windowListener = change -> {
                while (change.next()) {
                    if (!change.wasAdded()) {
                        continue;
                    }
                    for (Window window : change.getAddedSubList()) {
                        if (window == owner || !isOwnedBy(window, owner)) {
                            continue;
                        }
                        Scene ownedScene = window.getScene();
                        if (ownedScene != null) {
                            apply(ownedScene, themeToggle.isSelected());
                            decorateAfterLayout(ownedScene);
                        }
                    }
                }
            };

            Window.getWindows().addListener(windowListener);
            owner.addEventHandler(
                    WindowEvent.WINDOW_HIDDEN,
                    event -> Window.getWindows().removeListener(windowListener)
            );
        }
    }

    /** Applies the application stylesheet and the selected theme class. */
    public static void apply(Scene scene, boolean darkMode) {
        if (scene == null) {
            return;
        }

        URL stylesheetResource = ApplicationTheme.class.getResource(STYLESHEET);
        if (stylesheetResource == null) {
            throw new IllegalStateException(
                    "Missing application stylesheet: " + STYLESHEET
            );
        }

        String stylesheet = stylesheetResource.toExternalForm();
        if (!scene.getStylesheets().contains(stylesheet)) {
            scene.getStylesheets().add(stylesheet);
        }

        scene.getRoot().getStyleClass().removeAll(
                DARK_CLASS,
                LIGHT_CLASS
        );
        scene.getRoot().getStyleClass().add(
                darkMode ? DARK_CLASS : LIGHT_CLASS
        );
    }

    private static void applyToOwnedWindows(
            Scene primaryScene,
            Stage owner,
            boolean darkMode
    ) {
        apply(primaryScene, darkMode);
        if (owner == null) {
            return;
        }

        for (Window window : Window.getWindows()) {
            if (window != owner
                    && isOwnedBy(window, owner)
                    && window.getScene() != null) {
                apply(window.getScene(), darkMode);
            }
        }
    }

    private static void decorateAfterLayout(Scene scene) {
        if (scene == null) {
            return;
        }
        ApplicationIcons.decorate(scene.getRoot());
        Platform.runLater(() -> ApplicationIcons.decorate(scene.getRoot()));
    }

    private static boolean isOwnedBy(Window candidate, Stage owner) {
        Window current = candidate;
        while (current != null) {
            if (current == owner) {
                return true;
            }
            if (current instanceof Stage stage) {
                current = stage.getOwner();
            } else if (current instanceof PopupWindow popupWindow) {
                current = popupWindow.getOwnerWindow();
            } else {
                current = null;
            }
        }
        return false;
    }
}