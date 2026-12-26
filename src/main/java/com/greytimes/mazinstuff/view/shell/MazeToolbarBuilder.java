package com.greytimes.mazinstuff.view.shell;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Separator;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;
import javafx.scene.control.ToggleButton;
import javafx.scene.shape.SVGPath;

/**
 * Creates the application's main toolbar.
 *
 * The Commands record contains the controls shared by the toolbar,
 * menu bar and centralized application command manager.
 */
public final class MazeToolbarBuilder {

    private MazeToolbarBuilder() {
    }

    /**
     * Shared toolbar controls.
     *
     * The thirteen-argument constructor is retained so existing
     * MazeUIBuilder construction remains compatible.
     */
    public record Commands(
            Button newMaze,
            Button open,
            Button save,
            Button saveAs,
            Button generate,
            Button pause,
            Button resume,
            Button stop,
            ToggleButton solve,
            ToggleButton playMode,
            Button zoomIn,
            Button zoomOut,
            Button fit,
            Button undo,
            Button redo
    ) {

        /**
         * Backwards-compatible constructor for the existing UI builder.
         */
        public Commands(
                Button newMaze,
                Button open,
                Button save,
                Button saveAs,
                Button generate,
                Button pause,
                Button resume,
                Button stop,
                ToggleButton solve,
                ToggleButton playMode,
                Button zoomIn,
                Button zoomOut,
                Button fit
        ) {
            this(
                    newMaze,
                    open,
                    save,
                    saveAs,
                    generate,
                    pause,
                    resume,
                    stop,
                    solve,
                    playMode,
                    zoomIn,
                    zoomOut,
                    fit,
                    new Button("Undo"),
                    new Button("Redo")
            );
        }
    }

    /**
     * Builds the main toolbar.
     */
    public static ToolBar create(Commands commands) {
        ToolBar toolbar = new ToolBar();

        toolbar.setId("main-toolbar");
        toolbar.setPadding(new Insets(5, 8, 5, 8));

        // FILE

        configure(commands.newMaze(), "M12 5v14 M5 12h14", "New Maze", "Ctrl+N");
        configure(commands.open(), "M3 6h7l2 2h9v10H3z", "Open", "Ctrl+O");
        configure(commands.save(), "M4 3h14l3 3v15H3V3z M7 3v6h10V3 M7 21v-8h10v8", "Save", "Ctrl+S");
        configure(commands.saveAs(), "M4 3h14l3 3v15H3V3z M7 3v6h10V3 M7 21v-8h10v8", "Save As", "Ctrl+Shift+S");

        toolbar.getItems().addAll(
                commands.newMaze(),
                commands.open(),
                commands.save(),
                commands.saveAs(),
                new Separator()
        );

        // EDIT

        configure(commands.undo(), "M9 14 4 9l5-5 M4 9h10a6 6 0 0 1 0 12h-2", "Undo", "Ctrl+Z");
        configure(commands.redo(), "M15 14 20 9l-5-5 M20 9H10a6 6 0 0 0 0 12h2", "Redo", "Ctrl+Y");

        toolbar.getItems().addAll(
                commands.undo(),
                commands.redo(),
                new Separator()
        );

        // GENERATION

        configure(commands.generate(), "M8 5v14l11-7z", "Generate Maze", null);
        configure(commands.pause(), "M7 5h4v14H7z M15 5h4v14h-4z", "Pause Generation", null);
        configure(commands.resume(), "M8 5v14l11-7z", "Resume Generation", null);
        configure(commands.stop(), "M6 6h12v12H6z", "Stop Generation", null);

        toolbar.getItems().addAll(
                commands.generate(),
                commands.pause(),
                commands.resume(),
                commands.stop(),
                new Separator()
        );

        // SOLVE AND PLAY

        configure(commands.solve(), "M5 3h14v18H5z M8 8h8 M8 12h8 M8 16h5", "Show / Hide Solution", null);
        configure(commands.playMode(), "M8 5v14l11-7z", "Playable Mode", null);

        toolbar.getItems().addAll(
                commands.solve(),
                commands.playMode(),
                new Separator()
        );

        // VIEWPORT

        configure(commands.zoomIn(), "M12 5v14 M5 12h14", "Zoom In", "Ctrl++");
        configure(commands.zoomOut(), "M5 12h14", "Zoom Out", "Ctrl+-");
        configure(commands.fit(), "M4 8V4h4 M16 4h4v4 M20 16v4h-4 M8 20H4v-4", "Fit Maze to View", null);

        toolbar.getItems().addAll(
                commands.zoomIn(),
                commands.zoomOut(),
                commands.fit()
        );

        return toolbar;
    }

    private static void configure(
            Button button,
            String path,
            String tooltip,
            String shortcut
    ) {
        if (button == null) {
            return;
        }

        button.setGraphic(createIcon(path));
        button.setTooltip(new Tooltip(
                shortcut == null
                        ? tooltip
                        : tooltip + " (" + shortcut + ")"
        ));
        button.setAccessibleText(tooltip);
        button.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        button.setFocusTraversable(false);
    }

    private static void configure(
            ToggleButton button,
            String path,
            String tooltip,
            String shortcut
    ) {
        if (button == null) {
            return;
        }

        button.setGraphic(createIcon(path));
        button.setTooltip(new Tooltip(
                shortcut == null
                        ? tooltip
                        : tooltip + " (" + shortcut + ")"
        ));
        button.setAccessibleText(tooltip);
        button.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        button.setFocusTraversable(false);
    }

    private static SVGPath createIcon(String path) {
        SVGPath icon = new SVGPath();

        icon.setContent(path);
        icon.setScaleX(0.9);
        icon.setScaleY(0.9);
        icon.setStyle("-fx-fill: -fx-text-base-color;");

        return icon;
    }
}