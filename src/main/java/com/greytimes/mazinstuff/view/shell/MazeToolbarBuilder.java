
package com.greytimes.mazinstuff.view.shell;

import javafx.geometry.Orientation;
import javafx.scene.control.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

public final class MazeToolbarBuilder {

    private MazeToolbarBuilder() {}

    public record Commands(
            Button newMaze, Button open, Button save, Button saveAs,
            Button generate, Button pause, Button resume, Button stop,
            ToggleButton solve, ToggleButton playMode,
            Button zoomIn, Button zoomOut, Button fit
    ) {}

    public static ToolBar create(Commands c) {
        ToolBar bar = new ToolBar(
                tool("new", "New Maze", c.newMaze()),
                tool("open", "Open Maze", c.open()),
                tool("save", "Save", c.save()),
                tool("save-as", "Save As", c.saveAs()),
                new Separator(Orientation.VERTICAL),

                tool("generate", "Generate Maze", c.generate()),
                tool("pause", "Pause Generation", c.pause()),
                tool("resume", "Resume Generation", c.resume()),
                tool("stop", "Stop Generation", c.stop()),
                new Separator(Orientation.VERTICAL),

                tool("solve", "Show / Hide Solution", c.solve()),
                tool("play", "Play Mode", c.playMode()),
                tool("undo", "Undo (not available yet)", null),
                tool("redo", "Redo (not available yet)", null),
                new Separator(Orientation.VERTICAL),

                tool("zoom-in", "Zoom In", c.zoomIn()),
                tool("zoom-out", "Zoom Out", c.zoomOut()),
                tool("fit", "Fit Maze to View", c.fit())
        );

        bar.setId("main-toolbar");
        return bar;
    }

    private static Button tool(
            String iconName,
            String tooltip,
            ButtonBase command
    ) {
        Button button = new Button();
        SVGPath graphic = new SVGPath();

        graphic.setContent(iconPath(iconName));
        graphic.setFill(Color.TRANSPARENT);
        graphic.setStroke(Color.web("#64748B"));
        graphic.setStrokeWidth(1.8);
        graphic.setStrokeLineCap(StrokeLineCap.ROUND);
        graphic.setStrokeLineJoin(StrokeLineJoin.ROUND);
        graphic.setMouseTransparent(true);

        button.setGraphic(graphic);
        button.setTooltip(new Tooltip(tooltip));
        button.setAccessibleText(tooltip);
        button.setId("toolbar-" + iconName);
        button.setMinSize(38, 34);
        button.setPrefSize(38, 34);
        button.setFocusTraversable(false);

        if (command == null) {
            button.setDisable(true);
        } else {
            button.disableProperty().bind(command.disableProperty());
            button.setOnAction(event -> command.fire());
        }

        return button;
    }

    private static String iconPath(String name) {
        return switch (name) {
            case "new" ->
                    "M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z " +
                            "M14 2v6h6 M12 11v6 M9 14h6";

            case "open" ->
                    "M3 7a2 2 0 0 1 2-2h5l2 2h7a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z " +
                            "M3 11h18";

            case "save" ->
                    "M5 3h12l4 4v14H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z " +
                            "M8 3v6h8V3 M8 21v-8h8v8";

            case "save-as" ->
                    "M5 3h12l4 4v7 M8 3v6h8 M5 21h7 " +
                            "M17 18l4-4 2 2-4 4-3 1z";

            case "generate", "resume" ->
                    "M8 5l12 7-12 7z";

            case "pause" ->
                    "M8 5v14 M16 5v14";

            case "stop" ->
                    "M6 6h12v12H6z";

            case "solve" ->
                    "M10 4a6 6 0 1 0 0 12a6 6 0 0 0 0-12z " +
                            "M15 15l6 6 M7 10l2 2 4-4";

            case "play" ->
                    "M12 12a4 4 0 1 0 0-8a4 4 0 0 0 0 8z " +
                            "M5 21a7 7 0 0 1 14 0";

            case "undo" ->
                    "M9 14l-5-5 5-5 M4 9h10a6 6 0 0 1 0 12h-2";

            case "redo" ->
                    "M15 4l5 5-5 5 M20 9H10a6 6 0 0 0 0 12h2";

            case "zoom-in" ->
                    "M10 4a6 6 0 1 0 0 12a6 6 0 0 0 0-12z " +
                            "M15 15l6 6 M10 7v6 M7 10h6";

            case "zoom-out" ->
                    "M10 4a6 6 0 1 0 0 12a6 6 0 0 0 0-12z " +
                            "M15 15l6 6 M7 10h6";

            case "fit" ->
                    "M8 3H3v5 M3 3l7 7 M16 3h5v5 M21 3l-7 7 " +
                            "M3 16v5h5 M3 21l7-7 M21 16v5h-5 M21 21l-7-7";

            default -> throw new IllegalArgumentException(
                    "Unknown toolbar icon: " + name
            );
        };
    }
}
