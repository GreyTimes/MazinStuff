package com.greytimes.mazinstuff.view.shell;

import com.greytimes.mazinstuff.model.configuration.EntranceExitMode;
import com.greytimes.mazinstuff.model.topology.TopologyType;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.stage.Stage;

import java.util.Locale;

public final class MazeMenuBarBuilder {

    private MazeMenuBarBuilder() {}

    public record Context(
            Stage stage,
            MazeToolbarBuilder.Commands commands,
            Button export, Button benchmark, Button themeCustomizer,
            Button dailyChallenge, Button shareCode, Button about,
            ComboBox<TopologyType> topology,
            ComboBox<String> generationAlgorithm, ComboBox<String> solver,
            Slider width, ComboBox<EntranceExitMode> entranceExit,
            Node sidebar, Node toolbar, Node statusBar,
            TabPane sidebarTabs, Tab editorTab
    ) {}

    public static MenuBar create(Context c) {
        var cmd = c.commands();
        MenuBar bar = new MenuBar();

        // FILE
        Menu file = new Menu("File");
        file.getItems().addAll(
                button("New Maze", cmd.newMaze()),
                new SeparatorMenuItem(),
                button("Open...", cmd.open()),
                disabled("Open Recent"),
                new SeparatorMenuItem(),
                button("Save", cmd.save()),
                button("Save As...", cmd.saveAs()),
                new SeparatorMenuItem(),
                disabled("Close Maze"),
                disabled("Close All"),
                new SeparatorMenuItem(),
                c.stage() == null ? disabled("Exit")
                        : action("Exit", c.stage()::close)
        );

        // EDIT
        Menu edit = new Menu("Edit");
        edit.getItems().addAll(
                disabled("Undo"), disabled("Redo"),
                new SeparatorMenuItem(), disabled("Select All")
        );

        // VIEW
        Menu view = new Menu("View");
        CheckMenuItem sidebar = visibilityItem("Show Sidebar", c.sidebar());
        CheckMenuItem toolbar = visibilityItem("Show Toolbar", c.toolbar());
        CheckMenuItem status = visibilityItem("Show Status Bar", c.statusBar());

        Menu zoom = new Menu("Zoom");
        zoom.getItems().addAll(
                button("Zoom In", cmd.zoomIn()),
                button("Zoom Out", cmd.zoomOut()),
                button("Fit Maze to View", cmd.fit())
        );

        view.getItems().addAll(
                sidebar, toolbar, status,
                new SeparatorMenuItem(), zoom, fullscreenItem(c.stage())
        );

        // MAZE
        Menu maze = new Menu("Maze");
        Menu topology = new Menu("Topology");

        for (TopologyType value : c.topology().getItems()) {
            topology.getItems().add(action(displayName(value.name()), () -> {
                selectEditor(c);
                c.topology().setValue(value);
            }));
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
            algorithms.getItems().add(action(algorithm,
                    () -> c.generationAlgorithm().setValue(algorithm)));
        }

        generate.getItems().addAll(
                algorithms, new SeparatorMenuItem(),
                button("Generate", cmd.generate()),
                button("Pause", cmd.pause()),
                button("Resume", cmd.resume()),
                button("Stop", cmd.stop())
        );

        // SOLVE
        Menu solve = new Menu("Solve");
        Menu solvers = new Menu("Solver");

        for (String solver : c.solver().getItems()) {
            solvers.getItems().add(action(solver,
                    () -> c.solver().setValue(solver)));
        }

        MenuItem solveAction = action("Solve", () -> {
            if (!cmd.solve().isSelected()) cmd.solve().fire();
        });
        solveAction.disableProperty().bind(
                cmd.solve().disableProperty().or(cmd.solve().selectedProperty())
        );

        solve.getItems().addAll(
                solvers, new SeparatorMenuItem(),
                solveAction,
                button("Show / Hide Solution", cmd.solve())
        );

        // PLAY
        Menu play = new Menu("Play");
        MenuItem start = action("Start Play Mode", () -> {
            if (!cmd.playMode().isSelected()) cmd.playMode().fire();
        });
        start.disableProperty().bind(
                cmd.playMode().disableProperty().or(cmd.playMode().selectedProperty())
        );

        MenuItem stop = action("Stop Play Mode", () -> {
            if (cmd.playMode().isSelected()) cmd.playMode().fire();
        });
        stop.disableProperty().bind(
                cmd.playMode().disableProperty().or(cmd.playMode().selectedProperty().not())
        );

        MenuItem reset = action("Reset Player", () -> {
            if (cmd.playMode().isSelected()) {
                cmd.playMode().fire();
                cmd.playMode().fire();
            }
        });
        reset.disableProperty().bind(
                cmd.playMode().disableProperty().or(cmd.playMode().selectedProperty().not())
        );

        play.getItems().addAll(start, stop, reset);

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
        CheckMenuItem[] visibility = {sidebar, toolbar, status};

        MenuItem resetWorkspace = action("Reset Workspace", () -> {
            for (int i = 0; i < visibility.length; i++) {
                setVisible(switch (i) {
                    case 0 -> c.sidebar();
                    case 1 -> c.toolbar();
                    default -> c.statusBar();
                }, true);
                visibility[i].setSelected(true);
            }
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
                file, edit, view, maze, generate, solve, play, tools, window, help
        );

        return bar;
    }

    private static MenuItem action(String text, Runnable callback) {
        MenuItem item = new MenuItem(text);
        item.setOnAction(event -> callback.run());
        return item;
    }

    private static MenuItem button(String text, ButtonBase target) {
        MenuItem item = action(text, target::fire);
        item.disableProperty().bind(target.disableProperty());
        return item;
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
                (obs, oldValue, value) -> item.setSelected(value)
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