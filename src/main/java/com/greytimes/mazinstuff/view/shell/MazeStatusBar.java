package com.greytimes.mazinstuff.view.shell;

import com.greytimes.mazinstuff.document.MazeDocument;
import com.greytimes.mazinstuff.document.MazeGenerationSettings;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.topology.TopologyType;
import com.greytimes.mazinstuff.view.rendering.MazeCanvas;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;

import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;

import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Separator;
import javafx.scene.control.Tooltip;

import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import javafx.util.Duration;

import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Updates the existing application status bar with information about
 * the active document, generation state, gameplay and viewport.
 *
 * The existing HBox is retained as the root node, so the View menu's
 * visibility control continues to work without modification.
 *
 * Document and canvas information is supplied by MazeGeneratorApp.
 */
public final class MazeStatusBar {

    private static final double REFRESH_INTERVAL_MS = 250.0;

    private static final double STATUS_BAR_HEIGHT = 32.0;

    private final HBox host;

    private final Supplier<MazeDocument> documentSupplier;

    private final Supplier<MazeCanvas> canvasSupplier;

    private final Label statusLabel =
            new Label("Ready");

    private final ProgressIndicator generationIndicator =
            new ProgressIndicator();

    private final Label documentLabel =
            new Label("No document open");

    private final Label topologyLabel =
            new Label("No maze");

    private final Label algorithmLabel =
            new Label("Algorithm: —");

    private final Label activityLabel =
            new Label();

    private final Label zoomLabel =
            new Label("Zoom: —");

    private final Region spacer =
            new Region();

    private final Timeline refreshTimeline;

    public MazeStatusBar(
            HBox host,
            Supplier<MazeDocument> documentSupplier,
            Supplier<MazeCanvas> canvasSupplier
    ) {

        this.host = Objects.requireNonNull(
                host,
                "Status bar host cannot be null."
        );

        this.documentSupplier = Objects.requireNonNull(
                documentSupplier,
                "Document supplier cannot be null."
        );

        this.canvasSupplier = Objects.requireNonNull(
                canvasSupplier,
                "Canvas supplier cannot be null."
        );

        configureHost();
        configureLabels();
        configureProgressIndicator();
        buildLayout();

        refreshTimeline = new Timeline(
                new KeyFrame(
                        Duration.millis(REFRESH_INTERVAL_MS),
                        event -> refresh()
                )
        );

        refreshTimeline.setCycleCount(
                Timeline.INDEFINITE
        );

        host.visibleProperty().addListener(
                (observable, oldValue, visible) -> {

                    if (visible) {

                        refreshTimeline.playFromStart();

                    } else {

                        refreshTimeline.pause();
                    }
                }
        );

        refresh();

        if (host.isVisible()) {
            refreshTimeline.play();
        }
    }

    // --------------------------------------------------
    // INITIALIZATION
    // --------------------------------------------------

    private void configureHost() {

        host.setId("status-bar");

        host.getStyleClass().add(
                "application-status-bar"
        );

        host.setAlignment(Pos.CENTER_LEFT);

        host.setSpacing(9);

        host.setPadding(
                new Insets(4, 10, 4, 10)
        );

        host.setMinHeight(STATUS_BAR_HEIGHT);
        host.setPrefHeight(STATUS_BAR_HEIGHT);
        host.setMaxHeight(STATUS_BAR_HEIGHT);
    }

    private void configureLabels() {

        configureLabel(
                statusLabel,
                125,
                "Application readiness and generation state"
        );

        configureLabel(
                documentLabel,
                150,
                "Active document name"
        );

        configureLabel(
                topologyLabel,
                230,
                "Maze topology and dimensions"
        );

        configureLabel(
                algorithmLabel,
                190,
                "Selected generation algorithm"
        );

        configureLabel(
                activityLabel,
                180,
                "Gameplay steps and solution path length"
        );

        configureLabel(
                zoomLabel,
                75,
                "Current viewport zoom"
        );

        HBox.setHgrow(
                spacer,
                Priority.ALWAYS
        );
    }

    private static void configureLabel(
            Label label,
            double preferredWidth,
            String accessibleDescription
    ) {

        label.setMinWidth(0);

        label.setPrefWidth(preferredWidth);

        label.setMaxWidth(preferredWidth);

        label.setTextOverrun(
                OverrunStyle.ELLIPSIS
        );

        label.setAccessibleText(
                accessibleDescription
        );

        label.setStyle(
                "-fx-font-size: 11px;"
        );
    }

    private void configureProgressIndicator() {

        generationIndicator.setMinSize(14, 14);

        generationIndicator.setPrefSize(14, 14);

        generationIndicator.setMaxSize(14, 14);

        generationIndicator.setProgress(
                ProgressIndicator.INDETERMINATE_PROGRESS
        );

        generationIndicator.setVisible(false);

        generationIndicator.setManaged(false);

        generationIndicator.setTooltip(
                new Tooltip("Maze generation is running.")
        );
    }

    private void buildLayout() {

        /*
         * Replace the old static Ready / Maze Workspace labels,
         * but keep their HBox parent. The View menu already controls
         * that parent node's visibility.
         */
        host.getChildren().setAll(
                statusLabel,
                generationIndicator,
                verticalSeparator(),
                documentLabel,
                verticalSeparator(),
                topologyLabel,
                verticalSeparator(),
                algorithmLabel,
                spacer,
                activityLabel,
                verticalSeparator(),
                zoomLabel
        );
    }

    private static Separator verticalSeparator() {

        Separator separator = new Separator(
                Orientation.VERTICAL
        );

        separator.setPadding(
                new Insets(3, 1, 3, 1)
        );

        return separator;
    }

    // --------------------------------------------------
    // REFRESH
    // --------------------------------------------------

    /**
     * Refreshes all information from the currently active document
     * and canvas.
     */
    public void refresh() {

        MazeDocument document = documentSupplier.get();

        MazeCanvas canvas = canvasSupplier.get();

        if (document == null) {

            displayNoDocument(canvas);

            return;
        }

        updateApplicationState(document);

        updateDocumentName(document);

        updateTopology(document);

        updateAlgorithm(document);

        updateActivity(document);

        updateZoom(canvas);
    }

    private void displayNoDocument(MazeCanvas canvas) {

        statusLabel.setText("Ready");

        statusLabel.setTooltip(
                new Tooltip("Application ready.")
        );

        generationIndicator.setVisible(false);

        generationIndicator.setManaged(false);

        documentLabel.setText("No document open");

        documentLabel.setTooltip(
                new Tooltip("No active maze document.")
        );

        topologyLabel.setText("No maze");

        topologyLabel.setTooltip(null);

        algorithmLabel.setText("Algorithm: —");

        algorithmLabel.setTooltip(null);

        activityLabel.setText("");

        activityLabel.setVisible(false);

        activityLabel.setManaged(false);

        updateZoom(canvas);
    }

    // --------------------------------------------------
    // APPLICATION STATE
    // --------------------------------------------------

    private void updateApplicationState(
            MazeDocument document
    ) {

        boolean generating =
                document.isGenerationRunning();

        boolean paused =
                document.isGenerationPaused();

        String status = resolveStatus(document);

        statusLabel.setText(status);

        String details = document.getGenerationStatus();

        statusLabel.setTooltip(
                new Tooltip(
                        details == null || details.isBlank()
                                ? status
                                : status + "\n" + details
                )
        );

        boolean showProgress =
                generating && !paused;

        generationIndicator.setVisible(showProgress);

        generationIndicator.setManaged(showProgress);
    }

    private static String resolveStatus(
            MazeDocument document
    ) {

        if (document.isGenerationRunning()) {

            return document.isGenerationPaused()
                    ? "Generation paused"
                    : "Generating";
        }

        if (document.isCustomSelectionPending()) {
            return "Choose START / END";
        }

        if (document.isPlayModeEnabled()) {
            return "Playing";
        }

        String generationStatus =
                document.getGenerationStatus();

        if (generationStatus != null) {

            String normalized =
                    generationStatus.toLowerCase(Locale.ROOT);

            if (normalized.contains("failed")
                    || normalized.contains("failure")
                    || normalized.contains("error")) {

                return "Generation failed";
            }
        }

        return "Ready";
    }

    // --------------------------------------------------
    // DOCUMENT
    // --------------------------------------------------

    private void updateDocumentName(
            MazeDocument document
    ) {

        String name = document.getDisplayName();

        if (name == null || name.isBlank()) {
            name = "Untitled";
        }

        if (document.isModified()) {
            name += " *";
        }

        documentLabel.setText(name);

        documentLabel.setTooltip(
                new Tooltip(name)
        );
    }

    // --------------------------------------------------
    // TOPOLOGY / DIMENSIONS
    // --------------------------------------------------

    private void updateTopology(
            MazeDocument document
    ) {

        MazeGrid grid = document.getGrid();

        String description;

        if (grid != null) {

            description = describeGrid(grid);

        } else {

            description = describePlannedGrid(document);
        }

        topologyLabel.setText(description);

        topologyLabel.setTooltip(
                new Tooltip(description)
        );
    }

    private static String describeGrid(
            MazeGrid grid
    ) {

        TopologyType topology =
                grid.getTopology();

        int cellCount =
                grid.getCellCount();

        return switch (topology) {

            case RECTANGULAR ->
                    "Rectangular · "
                            + grid.cols
                            + " × "
                            + grid.rows
                            + " · "
                            + cellCount
                            + " cells";

            case CIRCULAR ->
                    "Circular · "
                            + grid.cols
                            + " sectors · "
                            + grid.rows
                            + " rings · "
                            + cellCount
                            + " cells";

            case HEXAGONAL ->
                    "Hexagonal · "
                            + cellCount
                            + " cells";

            case TRIANGULAR ->
                    "Triangular · "
                            + cellCount
                            + " cells";
        };
    }

    private static String describePlannedGrid(
            MazeDocument document
    ) {

        MazeGenerationSettings settings =
                document.getGenerationSettings();

        if (settings == null) {
            return "No maze";
        }

        TopologyType topology =
                settings.topology();

        return switch (topology) {

            case RECTANGULAR ->
                    "Rectangular · "
                            + settings.width()
                            + " × "
                            + settings.height()
                            + " planned";

            case CIRCULAR ->
                    "Circular · "
                            + settings.width()
                            + " sectors · "
                            + settings.height()
                            + " rings planned";

            case HEXAGONAL ->
                    "Hexagonal · "
                            + settings.width()
                            + " configured";

            case TRIANGULAR ->
                    "Triangular · "
                            + settings.width()
                            + " configured";
        };
    }

    // --------------------------------------------------
    // GENERATION ALGORITHM
    // --------------------------------------------------

    private void updateAlgorithm(
            MazeDocument document
    ) {

        MazeGenerationSettings settings =
                document.getGenerationSettings();

        String algorithm = settings == null
                ? null
                : settings.algorithm();

        if (algorithm == null || algorithm.isBlank()) {

            algorithmLabel.setText("Algorithm: —");

            algorithmLabel.setTooltip(
                    new Tooltip("No generation algorithm selected.")
            );

            return;
        }

        algorithmLabel.setText(
                "Algorithm: " + algorithm
        );

        algorithmLabel.setTooltip(
                new Tooltip(algorithm)
        );
    }

    // --------------------------------------------------
    // GAMEPLAY / SOLUTION
    // --------------------------------------------------

    private void updateActivity(
            MazeDocument document
    ) {

        StringBuilder text = new StringBuilder();

        if (document.isPlayModeEnabled()) {

            text.append("Steps: ")
                    .append(document.getPlayer().getSteps());
        }

        if (document.isSolutionVisible()
                && !document.getSolutionPath().isEmpty()) {

            if (!text.isEmpty()) {
                text.append("  ·  ");
            }

            text.append("Path: ")
                    .append(document.getSolutionPath().size())
                    .append(" steps");
        }

        boolean hasActivity = !text.isEmpty();

        activityLabel.setText(text.toString());

        activityLabel.setVisible(hasActivity);

        activityLabel.setManaged(hasActivity);

        activityLabel.setTooltip(
                hasActivity
                        ? new Tooltip(text.toString())
                        : null
        );
    }

    // --------------------------------------------------
    // VIEWPORT ZOOM
    // --------------------------------------------------

    private void updateZoom(
            MazeCanvas canvas
    ) {

        if (canvas == null) {

            zoomLabel.setText("Zoom: —");

            zoomLabel.setTooltip(null);

            return;
        }

        double zoom = canvas.getZoomFactor();

        if (!Double.isFinite(zoom)) {

            zoomLabel.setText("Zoom: —");

            return;
        }

        String value = String.format(
                Locale.ROOT,
                "Zoom: %.0f%%",
                zoom * 100.0
        );

        zoomLabel.setText(value);

        zoomLabel.setTooltip(
                new Tooltip(value)
        );
    }

    // --------------------------------------------------
    // LIFECYCLE
    // --------------------------------------------------

    /**
     * Stops periodic updates when the application is shutting down.
     */
    public void dispose() {

        refreshTimeline.stop();
    }
}