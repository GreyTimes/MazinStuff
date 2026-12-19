package com.greytimes.mazinstuff.view;

import com.greytimes.mazinstuff.model.configuration.EntranceExitMode;
import com.greytimes.mazinstuff.model.topology.TopologyType;

import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import java.util.Locale;

public final class MazeMenuBarBuilder {

    private MazeMenuBarBuilder() {}

    public record Context(
            Stage stage,
            Button generate, Button open, Button save, Button export,
            Button benchmark, Button themeCustomizer,
            Button dailyChallenge, Button shareCode, Button about,
            ComboBox<TopologyType> topology,
            ComboBox<String> generationAlgorithm, ComboBox<String> solver,
            Slider width,
            ComboBox<EntranceExitMode> entranceExit,
            ToggleButton solution, ToggleButton playMode,
            Node sidebar, Node toolbar, Node statusBar,
            TabPane sidebarTabs, Tab editorTab
    ) {}

    public static MenuBar create(Context c) {
        MenuBar bar = new MenuBar();

        // FILE
        Menu file = new Menu("File");
        file.getItems().addAll(
                button("New Maze", c.generate()),
                new SeparatorMenuItem(),
                button("Open...", c.open()),
                disabled("Open Recent"),
                new SeparatorMenuItem(),
                disabled("Save"),
                button("Save As...", c.save()),
                new SeparatorMenuItem(),
                disabled("Close Maze"),
                disabled("Close All"),
                new SeparatorMenuItem(),
                c.stage() == null
                        ? disabled("Exit")
                        : action("Exit", c.stage()::close)
        );

        // EDIT
        Menu edit = new Menu("Edit");
        edit.getItems().addAll(
                disabled("Undo"),
                disabled("Redo"),
                new SeparatorMenuItem(),
                disabled("Select All")
        );

        // VIEW
        Menu view = new Menu("View");
        CheckMenuItem sidebar = visibilityItem("Show Sidebar", c.sidebar());
        CheckMenuItem toolbar = visibilityItem("Show Toolbar", c.toolbar());
        CheckMenuItem status = visibilityItem("Show Status Bar", c.statusBar());

        Menu zoom = new Menu("Zoom");
        zoom.getItems().addAll(
                disabled("Zoom In"),
                disabled("Zoom Out"),
                disabled("Reset Zoom")
        );

        CheckMenuItem fullscreen = fullscreenItem(c.stage());

        view.getItems().addAll(
                sidebar, toolbar, status,
                new SeparatorMenuItem(),
                zoom, fullscreen
        );

        // MAZE
        Menu maze = new Menu("Maze");
        Menu topology = new Menu("Topology");

        for (TopologyType value : c.topology().getItems()) {
            topology.getItems().add(action(
                    displayName(value.name()),
                    () -> {
                        selectEditor(c);
                        c.topology().setValue(value);
                    }
            ));
        }

        maze.getItems().addAll(
                disabled("Maze Properties..."),
                topology,
                action("Dimensions...", () -> {
                    selectEditor(c);
                    c.width().requestFocus();
                }),
                action("Entrance / Exit Settings...", () -> {
                    selectEditor(c);
                    c.entranceExit().requestFocus();
                })
        );

        // GENERATE
        Menu generate = new Menu("Generate");
        Menu algorithms = new Menu("Algorithm");

        for (String algorithm : c.generationAlgorithm().getItems()) {
            algorithms.getItems().add(action(
                    algorithm,
                    () -> c.generationAlgorithm().setValue(algorithm)
            ));
        }

        generate.getItems().addAll(
                algorithms,
                new SeparatorMenuItem(),
                button("Generate", c.generate()),
                disabled("Pause"),
                disabled("Resume"),
                disabled("Stop")
        );

        // SOLVE
        Menu solve = new Menu("Solve");
        Menu solvers = new Menu("Solver");

        for (String solver : c.solver().getItems()) {
            solvers.getItems().add(action(
                    solver,
                    () -> c.solver().setValue(solver)
            ));
        }

        MenuItem solveAction = action("Solve", () -> {
            if (!c.solution().isSelected()) c.solution().fire();
        });
        solveAction.disableProperty().bind(c.solution().selectedProperty());

        solve.getItems().addAll(
                solvers,
                new SeparatorMenuItem(),
                solveAction,
                button("Show / Hide Solution", c.solution())
        );

        // PLAY
        Menu play = new Menu("Play");

        MenuItem startPlay = action("Start Play Mode", () -> {
            if (!c.playMode().isSelected()) c.playMode().fire();
        });
        startPlay.disableProperty().bind(c.playMode().selectedProperty());

        MenuItem stopPlay = action("Stop Play Mode", () -> {
            if (c.playMode().isSelected()) c.playMode().fire();
        });
        stopPlay.disableProperty().bind(c.playMode().selectedProperty().not());

        MenuItem resetPlayer = action("Reset Player", () -> {
            if (c.playMode().isSelected()) {
                c.playMode().fire();
                c.playMode().fire();
            }
        });
        resetPlayer.disableProperty().bind(c.playMode().selectedProperty().not());

        play.getItems().addAll(startPlay, stopPlay, resetPlayer);

        // TOOLS
        Menu tools = new Menu("Tools");
        tools.getItems().addAll(
                button("Theme Customizer...", c.themeCustomizer()),
                button("Benchmarking...", c.benchmark()),
                new SeparatorMenuItem(),
                button("Daily Challenge", c.dailyChallenge()),
                button("Copy Share Code", c.shareCode())
        );

        // WINDOW
        Menu window = new Menu("Window");
        MenuItem resetWorkspace = action("Reset Workspace", () -> {
            setVisible(c.sidebar(), true);
            setVisible(c.toolbar(), true);
            setVisible(c.statusBar(), true);
            sidebar.setSelected(true);
            toolbar.setSelected(true);
            status.setSelected(true);
            selectEditor(c);
        });

        window.getItems().addAll(
                disabled("Next Tab"),
                disabled("Previous Tab"),
                disabled("Split View"),
                new SeparatorMenuItem(),
                resetWorkspace
        );

        // HELP
        Menu help = new Menu("Help");
        help.getItems().addAll(
                disabled("Documentation"),
                action("Keyboard Shortcuts...", MazeMenuBarBuilder::showShortcuts),
                new SeparatorMenuItem(),
                button("About MazinStuff", c.about())
        );

        bar.getMenus().addAll(
                file, edit, view, maze, generate,
                solve, play, tools, window, help
        );

        return bar;
    }

    private static MenuItem action(String text, Runnable callback) {
        MenuItem item = new MenuItem(text);
        item.setOnAction(event -> callback.run());
        return item;
    }

    private static MenuItem button(String text, ButtonBase target) {
        return action(text, target::fire);
    }

    private static MenuItem disabled(String text) {
        MenuItem item = new MenuItem(text);
        item.setDisable(true);
        return item;
    }

    private static CheckMenuItem visibilityItem(String text, Node node) {
        CheckMenuItem item = new CheckMenuItem(text);
        item.setSelected(node.isVisible());
        item.setOnAction(event -> setVisible(node, item.isSelected()));
        return item;
    }

    private static void setVisible(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private static CheckMenuItem fullscreenItem(Stage stage) {
        CheckMenuItem item = new CheckMenuItem("Fullscreen");

        if (stage == null) {
            item.setDisable(true);
            return item;
        }

        item.setSelected(stage.isFullScreen());
        item.setOnAction(event -> stage.setFullScreen(item.isSelected()));
        stage.fullScreenProperty().addListener(
                (obs, oldValue, newValue) -> item.setSelected(newValue)
        );

        return item;
    }

    private static void selectEditor(Context c) {
        c.sidebarTabs().getSelectionModel().select(c.editorTab());
    }

    private static String displayName(String name) {
        String value = name.replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private static void showShortcuts() {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Keyboard Shortcuts");
        alert.setHeaderText("Maze Controls");
        alert.setContentText(
                "W / A / S / D: Move the player.\n\n" +
                        "For geometric mazes, you can also click an available " +
                        "highlighted neighboring cell."
        );
        alert.showAndWait();
    }
}