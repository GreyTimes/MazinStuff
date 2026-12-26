package com.greytimes.mazinstuff.document;

import com.greytimes.mazinstuff.document.history.MazeEditHistory;
import com.greytimes.mazinstuff.gameplay.Player;
import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.topology.TopologyType;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * Owns the complete state of one open maze document.
 *
 * Each document has its own maze, player, generation state,
 * solution, file metadata and edit history.
 */
public final class MazeDocument {

    private static final String DEFAULT_SOLVER_ALGORITHM =
            "Breadth-First Search (BFS)";

    private final UUID id = UUID.randomUUID();

    private final Player player = new Player();

    private final MazeEditHistory editHistory;

    private MazeGrid grid;

    private List<Cell> solutionPath = List.of();

    private MazeGenerationSettings generationSettings;

    private long seed;

    private String solverAlgorithm =
            DEFAULT_SOLVER_ALGORITHM;

    private boolean solutionVisible;

    private boolean playModeEnabled;

    private boolean fogOfWarEnabled;

    private int fogRadius = 2;

    private boolean customSelectionPending;

    private boolean generationRunning;

    private boolean generationPaused;

    private String generationStatus = "Ready";

    private Cell generationHead;

    private Path filePath;

    private boolean modified;

    // CONSTRUCTORS

    public MazeDocument() {
        this(new Random().nextLong());
    }

    public MazeDocument(long seed) {
        this.seed = seed;

        generationSettings = new MazeGenerationSettings(
                TopologyType.RECTANGULAR,
                20,
                20,
                com.greytimes.mazinstuff.model.configuration.EntranceExitMode.LEFT_TO_RIGHT,
                MazeGenerationSettings.DEFAULT_ALGORITHM,
                0.5
        );

        editHistory = new MazeEditHistory(this::markModified);
    }

    // ID

    public UUID getId() {
        return id;
    }

    // GRID

    public MazeGrid getGrid() {
        return grid;
    }

    /**
     * Replaces this document's maze.
     *
     * A replacement grid invalidates the old player's position,
     * solution, generation head and edit history.
     */
    public void setGrid(MazeGrid grid) {
        this.grid = grid;

        player.reset();

        solutionPath = List.of();
        solutionVisible = false;

        generationHead = null;

        customSelectionPending = false;

        editHistory.clear();

        markModified();
    }

    // PLAYER

    public Player getPlayer() {
        return player;
    }

    // EDIT HISTORY

    public MazeEditHistory getEditHistory() {
        return editHistory;
    }

    // SOLUTION

    public List<Cell> getSolutionPath() {
        return solutionPath;
    }

    /**
     * Stores a solution path belonging to this document's grid.
     *
     * A solution from another document must not be assigned here.
     */
    public void setSolutionPath(List<Cell> solutionPath) {
        if (solutionPath == null) {
            this.solutionPath = List.of();
            return;
        }

        if (grid == null && !solutionPath.isEmpty()) {
            throw new IllegalArgumentException(
                    "A solution cannot be assigned without a maze grid."
            );
        }

        for (Cell cell : solutionPath) {
            if (cell == null || !grid.getAllCells().contains(cell)) {
                throw new IllegalArgumentException(
                        "The solution path contains a cell that does not belong to this document."
                );
            }
        }

        this.solutionPath = List.copyOf(solutionPath);
    }

    public boolean isSolutionVisible() {
        return solutionVisible;
    }

    public void setSolutionVisible(boolean solutionVisible) {
        this.solutionVisible = solutionVisible;
    }

    // GENERATION SETTINGS

    public MazeGenerationSettings getGenerationSettings() {
        return generationSettings;
    }

    public void setGenerationSettings(
            MazeGenerationSettings generationSettings
    ) {
        this.generationSettings = Objects.requireNonNull(
                generationSettings,
                "Generation settings cannot be null."
        );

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

    // SOLVER

    public String getSolverAlgorithm() {
        return solverAlgorithm;
    }

    public void setSolverAlgorithm(String solverAlgorithm) {
        if (solverAlgorithm == null || solverAlgorithm.isBlank()) {
            throw new IllegalArgumentException(
                    "Solver algorithm cannot be blank."
            );
        }

        this.solverAlgorithm = solverAlgorithm;
        markModified();
    }

    // PLAY MODE

    public boolean isPlayModeEnabled() {
        return playModeEnabled;
    }

    public void setPlayModeEnabled(boolean playModeEnabled) {
        this.playModeEnabled = playModeEnabled;
    }

    // FOG OF WAR

    public boolean isFogOfWarEnabled() {
        return fogOfWarEnabled;
    }

    public void setFogOfWarEnabled(boolean fogOfWarEnabled) {
        this.fogOfWarEnabled = fogOfWarEnabled;
    }

    public int getFogRadius() {
        return fogRadius;
    }

    public void setFogRadius(int fogRadius) {
        if (fogRadius <= 0) {
            throw new IllegalArgumentException(
                    "Fog radius must be positive."
            );
        }

        this.fogRadius = fogRadius;
    }

    // CUSTOM ENTRANCE / EXIT SELECTION

    public boolean isCustomSelectionPending() {
        return customSelectionPending;
    }

    public void setCustomSelectionPending(boolean customSelectionPending) {
        this.customSelectionPending = customSelectionPending;
    }

    // GENERATION RUNTIME STATE

    public boolean isGenerationRunning() {
        return generationRunning;
    }

    public void setGenerationRunning(boolean generationRunning) {
        this.generationRunning = generationRunning;

        if (!generationRunning) {
            generationPaused = false;
        }
    }

    public boolean isGenerationPaused() {
        return generationPaused;
    }

    public void setGenerationPaused(boolean generationPaused) {
        this.generationPaused = generationPaused;
    }

    public String getGenerationStatus() {
        return generationStatus;
    }

    public void setGenerationStatus(String generationStatus) {
        this.generationStatus = generationStatus == null
                ? ""
                : generationStatus;
    }

    public Cell getGenerationHead() {
        return generationHead;
    }

    public void setGenerationHead(Cell generationHead) {
        if (generationHead != null
                && (grid == null
                || !grid.getAllCells().contains(generationHead))) {
            throw new IllegalArgumentException(
                    "The generation head must belong to this document's maze."
            );
        }

        this.generationHead = generationHead;
    }

    // FILE METADATA

    public Optional<Path> getFilePath() {
        return Optional.ofNullable(filePath);
    }

    /**
     * Returns the visible document name.
     *
     * Untitled documents use the default name. Saved documents use
     * the file name without modifying the underlying path.
     */
    public String getDisplayName() {
        if (filePath == null || filePath.getFileName() == null) {
            return "Untitled";
        }

        return filePath.getFileName().toString();
    }

    /**
     * Marks this document as saved at the specified path.
     */
    public void markSaved(Path filePath) {
        this.filePath = Objects.requireNonNull(
                filePath,
                "Saved file path cannot be null."
        ).toAbsolutePath().normalize();

        modified = false;
    }

    // MODIFIED STATE

    public boolean isModified() {
        return modified;
    }

    public void markModified() {
        modified = true;
    }

    public void clearModified() {
        modified = false;
    }
}