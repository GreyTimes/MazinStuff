package com.greytimes.mazinstuff.view.shell;

import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.MenuBar;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Scale;

import java.util.Locale;
import java.util.Map;

/**
 * Centralized, dependency-free vector icon system for application controls.
 *
 * Icons use a shared 24-unit view box and are rendered through JavaFX SVGPath,
 * so they remain sharp at different UI scales and display resolutions.
 */
public final class ApplicationIcons {

    private static final double ICON_SIZE = 18.0;

    private static final Map<String, String> ICON_PATHS = Map.ofEntries(
            Map.entry("plus", "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6z"),
            Map.entry("folder", "M10 4 12 6h8v13H4V5h5z M4 8h16"),
            Map.entry("save", "M5 3h12l4 4v14H3V5c0-1.1.9-2 2-2zm1 2v5h10V5H6zm1 9v5h10v-5H7zm8-8h1v3h-1z"),
            Map.entry("play", "M8 5v14l11-7z"),
            Map.entry("pause", "M6 5h4v14H6z M14 5h4v14h-4z"),
            Map.entry("stop", "M6 6h12v12H6z"),
            Map.entry("route", "M7 3a4 4 0 1 0 0 8 4 4 0 0 0 0-8zm0 2a2 2 0 1 1 0 4 2 2 0 0 1 0-4zm10 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zm0 2a2 2 0 1 1 0 4 2 2 0 0 1 0-4zM8 10h3c2 0 3 1 3 3v1h-2v-1c0-1-.5-1-1-1H8z"),
            Map.entry("zoom-in", "M10 3a7 7 0 1 0 4.4 12.4L20 21l1-1-5.6-5.6A7 7 0 0 0 10 3zm0 2a5 5 0 1 1 0 10 5 5 0 0 1 0-10zm-1 1h2v3h3v2h-3v3H9v-3H6V9h3z"),
            Map.entry("zoom-out", "M10 3a7 7 0 1 0 4.4 12.4L20 21l1-1-5.6-5.6A7 7 0 0 0 10 3zm0 2a5 5 0 1 1 0 10 5 5 0 0 1 0-10zm-3 4h6v2H7z"),
            Map.entry("fit", "M4 4h6v2H6v4H4zm10 0h6v6h-2V6h-4zM4 14h2v4h4v2H4zm14 0h2v6h-6v-2h4z"),
            Map.entry("gamepad", "M7 8h10a5 5 0 0 1 4.8 6.4l-.7 2.4a2 2 0 0 1-3.3 1l-2.1-1.8H9.3l-2.1 1.8a2 2 0 0 1-3.3-1l-.7-2.4A5 5 0 0 1 7 8zm1 3v2h2v2h2v-2h2v-2h-2V9h-2v2zm8 1h2v2h-2z"),
            Map.entry("eye", "M12 5c-5 0-9 4.5-10 7 1 2.5 5 7 10 7s9-4.5 10-7c-1-2.5-5-7-10-7zm0 12a5 5 0 1 1 0-10 5 5 0 0 1 0 10zm0-2a3 3 0 1 0 0-6 3 3 0 0 0 0 6z"),
            Map.entry("moon", "M20 15.5A8.5 8.5 0 0 1 8.5 4 9 9 0 1 0 20 15.5z"),
            Map.entry("sun", "M12 4V2h-1v2zm0 18v-2h-1v2zM4 11H2v1h2zm18 0h-2v1h2zM5.2 5.9 3.8 4.5l-.7.7 1.4 1.4zm15 12.2-1.4-1.4-.7.7 1.4 1.4zM18.8 5.9l1.4-1.4-.7-.7-1.4 1.4zM3.8 19.5l1.4-1.4-.7-.7-1.4 1.4zM12 7a5 5 0 1 0 0 10 5 5 0 0 0 0-10z"),
            Map.entry("shuffle", "M17 3h5v5h-2V6.4l-3.1 3.1-1.4-1.4L18.6 5H17zM2 7h3.5c2.2 0 3.6 1.2 5 3l2.9 4c1 1.4 1.7 2 3.1 2h.5v-2l5 3-5 3v-2h-.5c-2.3 0-3.7-1.2-5.1-3.1l-2.9-4C7.5 9.5 6.9 9 5.5 9H2zm0 8h3.5c.8 0 1.3-.2 1.8-.7l1.3 1.8C7.6 17 6.7 17 5.5 17H2z"),
            Map.entry("calendar", "M7 2h2v3h6V2h2v3h3v16H4V5h3zm-1 8v9h12v-9zm2-5v1H6v2h12V6h-2V5h-6v1z"),
            Map.entry("copy", "M8 3h12v14H8zm-4 4h2v12h10v2H4z"),
            Map.entry("image", "M4 4h16v16H4zm2 2v12h12V6zm2 10 3-4 2 2 2-3 3 5zm2-7a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3z"),
            Map.entry("chart", "M4 19h16v2H2V3h2zm3-2V9h3v8zm5 0V5h3v12zm5 0v-6h3v6z"),
            Map.entry("palette", "M12 3a9 9 0 1 0 0 18h1.5a2.5 2.5 0 0 0 1.5-4.5c-.7-.5-.4-1.5.5-1.5H18a3 3 0 0 0 3-3c0-5-4-9-9-9zm-4 11a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3zm2-5a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3zm5 0a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3z"),
            Map.entry("info", "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm0 2a8 8 0 1 1 0 16 8 8 0 0 1 0-16zm-1 6h2v8h-2zm0-3h2v2h-2z"),
            Map.entry("external", "M14 3h7v7h-2V6.4l-8.3 8.3-1.4-1.4L17.6 5H14zM5 5h6v2H5v12h12v-6h2v8H3V5z"),
            Map.entry("panels", "M3 4h18v16H3zm2 2v12h5V6zm7 0v5h7V6zm0 7v5h7v-5z"),
            Map.entry("chevron-down", "M5 8l7 7 7-7 1.4 1.4-8.4 8.4-8.4-8.4z"),
            Map.entry("chevron-up", "M5 16l7-7 7 7 1.4-1.4-8.4-8.4-8.4 8.4z"),
            Map.entry("move", "M12 2 8 6h3v5H6V8l-4 4 4 4v-3h5v5H8l4 4 4-4h-3v-5h5v3l4-4-4-4v3h-5V6h3z"),
            Map.entry("close", "M18.3 5.7 12 12l6.3 6.3-1.4 1.4L10.6 13.4 4.3 19.7 2.9 18.3 9.2 12 2.9 5.7l1.4-1.4 6.3 6.3 6.3-6.3z"),
            Map.entry("split-horizontal", "M3 4h18v16H3zm2 2v12h6V6zm8 0v12h6V6z"),
            Map.entry("split-vertical", "M3 4h18v16H3zm2 2v5h14V6zm0 7v5h14v-5z"),
            Map.entry("refresh", "M12 4a8 8 0 1 1-7.5 10.8l1.9-.7A6 6 0 1 0 7.6 7L10 9H4V3l2.2 2.2A8 8 0 0 1 12 4z"),
            Map.entry("maximize", "M4 4h7v2H6v5H4zm9 0h7v7h-2V6h-5zM4 13h2v5h5v2H4zm14 0h2v7h-7v-2h5z")
    );

    private ApplicationIcons() {
    }

    /** Decorates matching buttons outside the existing top menu and main toolbar. */
    public static void decorate(Node root) {
        if (root == null) {
            return;
        }

        decorateNode(root);
    }

    private static void decorateNode(Node node) {
        // Preserve the established top menu and main toolbar completely.
        if (node instanceof MenuBar || "main-toolbar".equals(node.getId())) {
            return;
        }

        if (node instanceof ButtonBase button) {
            decorateButton(button);
        }

        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                decorateNode(child);
            }
        }
    }

    private static void decorateButton(ButtonBase button) {
        if (button.getProperties().containsKey(ApplicationIcons.class)) {
            return;
        }

        String text = button.getText();
        if (text == null || text.isBlank()) {
            return;
        }

        String iconName = iconForText(text);
        if (iconName == null) {
            return;
        }

        button.getProperties().put(ApplicationIcons.class, Boolean.TRUE);
        button.textProperty().addListener(
                (observable, oldText, newText) ->
                        updateButtonIcon(button, newText)
        );

        updateButtonIcon(button, text);

        button.setContentDisplay(ContentDisplay.LEFT);
        button.setGraphicTextGap(7.0);
        button.getStyleClass().add("app-icon-button");

        if (text.toLowerCase(Locale.ROOT).startsWith("generate")) {
            button.getStyleClass().add("app-primary-action");
        }
    }

    private static void updateButtonIcon(
            ButtonBase button,
            String text
    ) {
        String iconName = iconForText(text);

        button.setGraphic(
                iconName == null
                        ? null
                        : createIcon(iconName, ICON_SIZE)
        );
    }

    private static String iconForText(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }

        String value = text.toLowerCase(Locale.ROOT).trim();

        if (value.startsWith("new")) return "plus";
        if (value.startsWith("open") || value.startsWith("load")) return "folder";
        if (value.startsWith("save")) return "save";
        if (value.startsWith("generate")) return "play";
        if (value.startsWith("pause")) return "pause";
        if (value.startsWith("resume") || value.startsWith("start play")) return "play";
        if (value.startsWith("stop")) return "stop";
        if (value.equals("solve") || value.contains("solution")) return "route";
        if (value.startsWith("zoom in")) return "zoom-in";
        if (value.startsWith("zoom out")) return "zoom-out";
        if (value.equals("fit") || value.startsWith("fit maze")) return "fit";
        if (value.contains("playable mode")) return "gamepad";
        if (value.contains("fog of war")) return "eye";
        if (value.startsWith("theme:")) return value.contains("dark") ? "moon" : "sun";
        if (value.startsWith("randomize seed")) return "shuffle";
        if (value.startsWith("maze of the day") || value.startsWith("daily challenge")) return "calendar";
        if (value.startsWith("copy share") || value.startsWith("copy")) return "copy";
        if (value.startsWith("export image")) return "image";
        if (value.startsWith("benchmark") || value.startsWith("performance dashboard")) return "chart";
        if (value.startsWith("customize colors") || value.startsWith("theme customizer")) return "palette";
        if (value.startsWith("about")) return "info";
        if (value.equals("float")) return "external";
        if (value.equals("dock")) return "panels";
        if (value.startsWith("move")) return "move";
        if (value.startsWith("close")) return "close";
        if (value.startsWith("split right")) return "split-horizontal";
        if (value.startsWith("split down")) return "split-vertical";
        if (value.startsWith("reset player")) return "refresh";
        if (value.startsWith("restore default workspace")) return "panels";
        if (value.contains("fullscreen")) return "maximize";

        return null;
    }

    private static StackPane createIcon(
            String name,
            double size
    ) {
        String pathData = ICON_PATHS.get(name);
        if (pathData == null) {
            throw new IllegalArgumentException(
                    "Unknown application icon: " + name
            );
        }

        SVGPath path = new SVGPath();
        path.setContent(pathData);
        path.getStyleClass().add("app-icon-graphic");

        double scale = (size / 24.0) * 0.88;

        Group scaledPath = new Group(path);
        scaledPath.getTransforms().add(
                new Scale(scale, scale)
        );

        StackPane icon = new StackPane(scaledPath);

        icon.setMinSize(size, size);
        icon.setPrefSize(size, size);
        icon.setMaxSize(size, size);
        icon.setMouseTransparent(true);
        icon.getStyleClass().add("app-icon");

        return icon;
    }
}