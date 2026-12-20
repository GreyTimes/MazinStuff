package com.greytimes.mazinstuff.document;

import com.greytimes.mazinstuff.gameplay.Player;
import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Represents one independently managed maze document.
 *
 * A document owns all state belonging to one maze:
 * - Grid and topology.
 * - Player and player position.
 * - Solution path and solver selection.
 * - Generation configuration and seed.
 * - Fog-of-war configuration.
 * - Gameplay state.
 * - Generation progress and status.
 * - File metadata.
 *
 * This class deliberately has no dependency on JavaFX.
 */
public final class MazeDocument {

    // IDENTITY

    private final UUID id;

    // MAZE STATE

    private MazeGrid grid;

    private final Player player;

    private List<Cell> solutionPath = List.of();

    // GENERATION CONFIGURATION

    private MazeGenerationSettings generationSettings;

    private long seed;

    private String solverAlgorithm =
            "Breadth-First Search (BFS)";

    private boolean solutionVisible;

    // GAMEPLAY SETTINGS

    private boolean fogOfWarEnabled;

    private int fogRadius;

    private boolean playModeEnabled;

    private boolean customSelectionPending;

    // GENERATION RUNTIME STATE

    private boolean generationRunning;

    private boolean generationPaused;

    private String generationStatus = "Ready.";

    private Cell generationHead;

    // FILE METADATA

    private Path filePath;

    private boolean modified;

    // CONSTRUCTORS

    /**
     * Creates a new empty document using a generated seed.
     */
    public MazeDocument() {
        this(System.currentTimeMillis());
    }

    /**
     * Creates a new empty document using the supplied seed.
     *
     * This constructor is also useful for deterministic tests.
     */
    public MazeDocument(long seed) {

        this.id = UUID.randomUUID();

        this.player = new Player();

        this.generationSettings =
                MazeGenerationSettings.defaults();

        this.seed = seed;

        this.fogOfWarEnabled = false;

        this.fogRadius = 2;

        this.playModeEnabled = false;

        this.customSelectionPending = false;

        this.generationRunning = false;

        this.generationPaused = false;

        this.generationStatus = "Ready.";

        this.solutionVisible = false;

        this.modified = false;
    }

    // IDENTITY

    public UUID getId() {
        return id;
    }

    // GRID

    public MazeGrid getGrid() {
        return grid;
    }

    /**
     * Assigns a grid to this document.
     *
     * Replacing the grid invalidates the previous player position,
     * solution and generation head because they belong to the old grid.
     */
    public void setGrid(MazeGrid grid) {

        if (this.grid == grid) {
            return;
        }

        this.grid = grid;

        player.reset();

        solutionPath = List.of();

        solutionVisible = false;

        generationHead = null;

        customSelectionPending = false;

        markModified();
    }

    // PLAYER

    public Player getPlayer() {
        return player;
    }

    // SOLUTION

    public List<Cell> getSolutionPath() {
        return solutionPath;
    }

    /**
     * Sets the solution path belonging to this document.
     *
     * Every cell must belong to this document's current grid.
     * Passing null or an empty list clears the solution.
     */
    public void setSolutionPath(List<Cell> solutionPath) {

        if (solutionPath == null || solutionPath.isEmpty()) {
            this.solutionPath = List.of();
            return;
        }

        if (grid == null) {
            throw new IllegalStateException(
                    "Cannot assign a solution without a maze grid."
            );
        }

        List<Cell> copiedPath = List.copyOf(solutionPath);

        for (Cell cell : copiedPath) {

            if (!grid.getAllCells().contains(cell)) {
                throw new IllegalArgumentException(
                        "Solution contains a cell that does not belong "
                                + "to this document's grid."
                );
            }
        }

        this.solutionPath = copiedPath;
    }

    public boolean isSolutionVisible() {
        return solutionVisible;
    }

    public void setSolutionVisible(boolean visible) {
        this.solutionVisible = visible;
    }

    // GENERATION CONFIGURATION

    public MazeGenerationSettings getGenerationSettings() {
        return generationSettings;
    }

    public void setGenerationSettings(
            MazeGenerationSettings generationSettings
    ) {

        Objects.requireNonNull(
                generationSettings,
                "Generation settings cannot be null."
        );

        if (this.generationSettings.equals(generationSettings)) {
            return;
        }

        this.generationSettings = generationSettings;

        markModified();
    }

    // SEED

    public long getSeed() {
        return seed;
    }

    public void setSeed(long seed) {

        if (this.seed == seed) {
            return;
        }

        this.seed = seed;

        markModified();
    }

    // SOLVER SELECTION

    public String getSolverAlgorithm() {
        return solverAlgorithm;
    }

    public void setSolverAlgorithm(String solverAlgorithm) {

        if (solverAlgorithm == null || solverAlgorithm.isBlank()) {
            throw new IllegalArgumentException(
                    "Solver algorithm cannot be empty."
            );
        }

        String normalized = solverAlgorithm.trim();

        if (this.solverAlgorithm.equals(normalized)) {
            return;
        }

        this.solverAlgorithm = normalized;

        markModified();
    }

    // FOG OF WAR

    public boolean isFogOfWarEnabled() {
        return fogOfWarEnabled;
    }

    public void setFogOfWarEnabled(boolean enabled) {

        if (this.fogOfWarEnabled == enabled) {
            return;
        }

        this.fogOfWarEnabled = enabled;

        markModified();
    }

    public int getFogRadius() {
        return fogRadius;
    }

    public void setFogRadius(int fogRadius) {

        if (fogRadius < 1) {
            throw new IllegalArgumentException(
                    "Fog radius must be at least one."
            );
        }

        if (this.fogRadius == fogRadius) {
            return;
        }

        this.fogRadius = fogRadius;

        markModified();
    }

    // GAMEPLAY STATE

    /**
     * Whether playable mode is enabled for this document.
     *
     * This is runtime state and does not affect the saved-file
     * modification indicator.
     */
    public boolean isPlayModeEnabled() {
        return playModeEnabled;
    }

    public void setPlayModeEnabled(boolean enabled) {
        this.playModeEnabled = enabled;
    }

    /**
     * True when generation completed with custom entrance/exit
     * selection still waiting for the user.
     */
    public boolean isCustomSelectionPending() {
        return customSelectionPending;
    }

    public void setCustomSelectionPending(boolean pending) {
        this.customSelectionPending = pending;
    }

    // GENERATION RUNTIME STATE

    public boolean isGenerationRunning() {
        return generationRunning;
    }

    public void setGenerationRunning(boolean running) {
        this.generationRunning = running;

        if (!running) {
            generationPaused = false;
        }
    }

    public boolean isGenerationPaused() {
        return generationPaused;
    }

    public void setGenerationPaused(boolean paused) {
        this.generationPaused = paused;
    }

    public String getGenerationStatus() {
        return generationStatus;
    }

    public void setGenerationStatus(String status) {

        this.generationStatus =
                status == null || status.isBlank()
                        ? "Ready."
                        : status;
    }

    /**
     * Returns the current generation head for this document.
     *
     * The head is a cell from this document's grid. The view can
     * display it when this document becomes active.
     */
    public Cell getGenerationHead() {
        return generationHead;
    }

    public void setGenerationHead(Cell generationHead) {

        if (generationHead != null
                && grid != null
                && !grid.getAllCells().contains(generationHead)) {

            throw new IllegalArgumentException(
                    "Generation head does not belong to this document's grid."
            );
        }

        this.generationHead = generationHead;
    }

    // FILE METADATA

    public Optional<Path> getFilePath() {
        return Optional.ofNullable(filePath);
    }

    public String getDisplayName() {
        return filePath == null
                ? "Untitled"
                : filePath.getFileName().toString();
    }

    public boolean isModified() {
        return modified;
    }

    public void markModified() {
        modified = true;
    }

    /**
     * Records a successful save or load operation.
     *
     * The path is stored in normalized absolute form.
     * The document is then considered unmodified.
     */
    public void markSaved(Path filePath) {

        this.filePath = Objects.requireNonNull(
                filePath,
                "File path cannot be null."
        ).toAbsolutePath().normalize();

        this.modified = false;
    }
}