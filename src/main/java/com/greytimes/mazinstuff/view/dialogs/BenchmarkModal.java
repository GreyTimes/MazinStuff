package com.greytimes.mazinstuff.view.dialogs;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import com.greytimes.mazinstuff.model.benchmark.BenchmarkResult;
import com.greytimes.mazinstuff.model.topology.TopologyType;
import com.greytimes.mazinstuff.service.BenchmarkRunner;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

public final class BenchmarkModal {

    private BenchmarkModal() { }

    public static void display(Stage owner) {
        Stage modal = new Stage();

        modal.initModality(Modality.APPLICATION_MODAL);
        modal.initOwner(owner);
        modal.setTitle("MazinStuff Performance Dashboard");

        // TOPOLOGY SELECTION

        ComboBox<TopologyType> topoCombo =
                new ComboBox<>(
                        FXCollections.observableArrayList(
                                TopologyType.values()
                        )
                );

        topoCombo.setValue(TopologyType.RECTANGULAR);

        // ITERATIONS

        Spinner<Integer> iterSpinner =
                new Spinner<>(1, 20, 5);

        iterSpinner.setEditable(true);
        iterSpinner.setPrefWidth(80);

        // BUTTONS

        Button runBtn = new Button("Run Batch Benchmarks");
        runBtn.setStyle("-fx-base: #00bcd4; -fx-font-weight: bold;");
        Button exportCsvBtn = new Button("Export Results to CSV");
        exportCsvBtn.setDisable(true);

        // STATUS

        Label statusLabel = new Label("Select a topology and run the benchmarks.");

        // TOOLBAR

        HBox toolbar = new HBox(
                10,
                new Label("Topology:"),
                topoCombo,
                new Label("Iterations (1-20):"),
                iterSpinner,
                runBtn,
                exportCsvBtn
        );

        toolbar.setPadding(new Insets(10));

        // RESULTS TABLE

        TableView<BenchmarkResult> table = new TableView<>();
        ObservableList<BenchmarkResult> dataList = FXCollections.observableArrayList();
        TableColumn<BenchmarkResult, String> colGen = new TableColumn<>("Generator");
        colGen.setCellValueFactory(new PropertyValueFactory<>("generatorName"));
        TableColumn<BenchmarkResult, String> colSolver = new TableColumn<>("Solver");
        colSolver.setCellValueFactory(new PropertyValueFactory<>("solverName"));
        TableColumn<BenchmarkResult, Integer> colWidth = new TableColumn<>("Width / Radius");
        colWidth.setCellValueFactory(new PropertyValueFactory<>("width"));
        TableColumn<BenchmarkResult, Integer> colHeight = new TableColumn<>("Height / Rings");
        colHeight.setCellValueFactory(new PropertyValueFactory<>("height"));
        TableColumn<BenchmarkResult, Double> colGridTime = new TableColumn<>("Grid Build (ms)");
        colGridTime.setCellValueFactory(new PropertyValueFactory<>("gridConstructionTimeMs"));
        TableColumn<BenchmarkResult, Double> colGenTime = new TableColumn<>("Generation (ms)");
        colGenTime.setCellValueFactory(new PropertyValueFactory<>("generationTimeMs"));
        TableColumn<BenchmarkResult, Double> colSolveTime = new TableColumn<>("Solving (ms)");
        colSolveTime.setCellValueFactory(new PropertyValueFactory<>("solvingTimeMs"));
        TableColumn<BenchmarkResult, Integer> colNodes = new TableColumn<>("Nodes Visited");
        colNodes.setCellValueFactory(new PropertyValueFactory<>("nodesVisited"));
        TableColumn<BenchmarkResult, Integer> colPathLength = new TableColumn<>("Path Length");
        colPathLength.setCellValueFactory(new PropertyValueFactory<>("pathLength"));
        TableColumn<BenchmarkResult, Double> colRatio = new TableColumn<>("Path / Reachable");
        colRatio.setCellValueFactory(new PropertyValueFactory<>("pathEfficiencyRatio"));
        TableColumn<BenchmarkResult, Integer> colGenSuccess = new TableColumn<>("Gen OK");
        colGenSuccess.setCellValueFactory(new PropertyValueFactory<>("successfulGenerationIterations"));
        TableColumn<BenchmarkResult, Integer> colGenFailure = new TableColumn<>("Gen Failed");
        colGenFailure.setCellValueFactory(new PropertyValueFactory<>("failedGenerationIterations"));
        TableColumn<BenchmarkResult, Integer> colSolveSuccess = new TableColumn<>("Solve OK");
        colSolveSuccess.setCellValueFactory(new PropertyValueFactory<>("successfulSolveIterations"));
        TableColumn<BenchmarkResult, Integer> colSolveFailure = new TableColumn<>("Solve Failed");
        colSolveFailure.setCellValueFactory(new PropertyValueFactory<>("failedSolveIterations"));

        table.getColumns().addAll(
                colGen,
                colSolver,
                colWidth,
                colHeight,
                colGridTime,
                colGenTime,
                colSolveTime,
                colNodes,
                colPathLength,
                colRatio,
                colGenSuccess,
                colGenFailure,
                colSolveSuccess,
                colSolveFailure
        );

        table.setItems(dataList);

        // PREFERRED COLUMN WIDTHS

        colGen.setPrefWidth(165);
        colSolver.setPrefWidth(170);

        colWidth.setPrefWidth(95);
        colHeight.setPrefWidth(95);

        colGridTime.setPrefWidth(110);
        colGenTime.setPrefWidth(115);
        colSolveTime.setPrefWidth(105);

        colNodes.setPrefWidth(95);
        colPathLength.setPrefWidth(90);
        colRatio.setPrefWidth(110);

        VBox.setVgrow(table, javafx.scene.layout.Priority.ALWAYS);

        // RUN BENCHMARKS

        runBtn.setOnAction(event -> {

            // Commit and validate editable spinner input
            // while still on the JavaFX application thread.

            int iterations;

            try {
                iterations = Integer.parseInt(iterSpinner.getEditor().getText().trim());
            } catch (NumberFormatException ex) {
                showError(modal, "Invalid iteration count", "Enter a whole number between 1 and 20.");
                return;
            }

            if (iterations < 1 || iterations > 20) {
                showError(modal, "Invalid iteration count", "The iteration count must be between 1 and 20.");
                return;
            }

            iterSpinner.getValueFactory().setValue(iterations);

            // Capture JavaFX control values BEFORE starting
            // the background thread.

            TopologyType selectedTopology = topoCombo.getValue();

            if (selectedTopology == null) {
                selectedTopology = TopologyType.RECTANGULAR;
            }

            long benchmarkSeed = System.nanoTime();

            List<String> generators = List.of(
                    "Recursive Backtracker (DFS)",
                    "Randomized Prim's",
                    "Randomized Kruskal's",
                    "Aldous-Broder",
                    "Wilson's"
            );

            List<String> solvers = List.of(
                    "Breadth-First Search (BFS)",
                    "Depth-First Search (DFS)",
                    "Dijkstra's Algorithm"
            );

            // UPDATE UI

            runBtn.setDisable(true);
            topoCombo.setDisable(true);
            iterSpinner.setDisable(true);
            exportCsvBtn.setDisable(true);

            dataList.clear();

            statusLabel.setText(
                    "Running benchmarks: "
                            + selectedTopology
                            + " | "
                            + iterations
                            + " measured iterations + warm-up..."
            );

            // BACKGROUND BENCHMARK THREAD

            TopologyType topologyForThread = selectedTopology;
            Thread benchmarkThread = new Thread(() -> {
                try {
                    List<BenchmarkResult> results =
                            BenchmarkRunner.runBatch(
                                    generators,
                                    solvers,
                                    topologyForThread,
                                    iterations,
                                    benchmarkSeed
                            );

                    // RETURN TO JAVAFX THREAD

                    Platform.runLater(() -> {

                        dataList.setAll(results);
                        runBtn.setDisable(false);
                        topoCombo.setDisable(false);
                        iterSpinner.setDisable(false);
                        exportCsvBtn.setDisable(results.isEmpty());

                        if (results.isEmpty()) {
                            statusLabel.setText("No benchmark results were generated.");

                            showWarning(modal, "No Results", "No benchmark results were generated."
                            );

                        } else {
                            statusLabel.setText("Completed: " + results.size() + " benchmark result rows.");
                        }
                    });

                } catch (Exception ex) {
                    Platform.runLater(() -> {
                        runBtn.setDisable(false);
                        topoCombo.setDisable(false);
                        iterSpinner.setDisable(false);
                        exportCsvBtn.setDisable(dataList.isEmpty());
                        statusLabel.setText("Benchmark execution failed.");

                        showError(
                                modal,
                                "Benchmark Error",
                                ex.getMessage() != null
                                        ? ex.getMessage()
                                        : ex.toString()
                        );
                    });
                }

            }, "MazinStuff-Benchmark");

            benchmarkThread.setDaemon(true);

            benchmarkThread.setUncaughtExceptionHandler(
                    (thread, throwable) ->
                            Platform.runLater(() -> {
                                runBtn.setDisable(false);
                                topoCombo.setDisable(false);
                                iterSpinner.setDisable(false);
                                statusLabel.setText("Unexpected benchmark thread failure.");

                                showError(
                                        modal,
                                        "Critical Benchmark Error",
                                        throwable.toString()
                                );
                            })
            );

            benchmarkThread.start();
        });

        // EXPORT CSV

        exportCsvBtn.setOnAction(event -> {

            if (dataList.isEmpty()) {
                showWarning(
                        modal,
                        "No Results",
                        "There are no benchmark results to export."
                );
                return;
            }

            FileChooser fileChooser = new FileChooser();
            fileChooser.setTitle("Export Benchmark Results");

            fileChooser.getExtensionFilters().add(
                    new FileChooser.ExtensionFilter(
                            "CSV Files (*.csv)",
                            "*.csv"
                    )
            );

            fileChooser.setInitialFileName("mazinstuff_benchmarks.csv");
            File file = fileChooser.showSaveDialog(modal);

            if (file == null) {
                return;
            }

            try {
                StringBuilder csv = new StringBuilder();
                csv.append(BenchmarkResult.getCsvHeader()).append(System.lineSeparator());

                for (BenchmarkResult result : dataList) {
                    csv.append(result.toCsvRow()).append(System.lineSeparator());
                }

                Files.writeString(file.toPath(), csv.toString(), StandardCharsets.UTF_8);
                showInformation(modal, "Export Successful", "Benchmark results exported successfully.");

            } catch (IOException | SecurityException ex) {
                showError(
                        modal,
                        "Export Error",
                        ex.getMessage() != null
                                ? ex.getMessage()
                                : ex.toString()
                );
            }
        });

        // LAYOUT

        VBox root = new VBox(10, toolbar, statusLabel, table);
        root.setPadding(new Insets(10));
        Scene scene = new Scene(root, 1250, 620);

        modal.setScene(scene);
        modal.setMinWidth(950);
        modal.setMinHeight(450);
        modal.show();
    }

    // ALERT HELPERS

    private static void showError(Stage owner, String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);

        alert.initOwner(owner);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);

        alert.showAndWait();
    }

    private static void showWarning(Stage owner, String title, String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING);

        alert.initOwner(owner);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);

        alert.showAndWait();
    }

    private static void showInformation(Stage owner, String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);

        alert.initOwner(owner);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);

        alert.showAndWait();
    }
}
