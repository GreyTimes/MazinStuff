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
 * A document owns all state belonging to one maze, including
 * its grid, player, solution, generation settings, seed,
 * fog-of-war configuration and associated file metadata.
 *
 * It deliberately has no dependency on JavaFX or the view layer.
 */
public final class MazeDocument {

    // IDENTITY

    private final UUID id;

    // MAZE STATE

    private MazeGrid grid;
    private final Player player;

    private List<Cell> solutionPath = List.of();

    // GENERATION STATE

    private MazeGenerationSettings generationSettings;
    private long seed;

    // GAMEPLAY SETTINGS

    private boolean fogOfWarEnabled;
    private int fogRadius;

    // FILE METADATA

    private Path filePath;
    private boolean modified;

    // CONSTRUCTORS

    /**
     * Creates a new empty maze document using a generated seed.
     */
    public MazeDocument() {
        this(System.currentTimeMillis());
    }

    /**
     * Creates a new empty maze document using the supplied seed.
     *
     * This constructor is also useful for deterministic tests.
     */
    public MazeDocument(long seed) {
        this.id = UUID.randomUUID();

        this.player = new Player();

        this.generationSettings = MazeGenerationSettings.defaults();
        this.seed = seed;

        this.fogOfWarEnabled = false;
        this.fogRadius = 2;

        this.modified = false;
    }

    // IDENTITY

    /**
     * Returns the unique identity of this document.
     */
    public UUID getId() {
        return id;
    }

    // GRID

    /**
     * Returns this document's maze grid.
     *
     * The grid is null until a maze is generated or loaded.
     */
    public MazeGrid getGrid() {
        return grid;
    }

    /**
     * Assigns a grid to this document.
     *
     * Replacing the grid resets the player and invalidates
     * the previous solution because both belong to the old grid.
     */
    public void setGrid(MazeGrid grid) {
        if (this.grid == grid) {
            return;
        }

        this.grid = grid;

        player.reset();
        solutionPath = List.of();

        markModified();
    }

    // PLAYER

    /**
     * Returns the player owned exclusively by this document.
     */
    public Player getPlayer() {
        return player;
    }

    // SOLUTION

    /**
     * Returns the solution path of this document.
     *
     * The returned list is immutable.
     */
    public List<Cell> getSolutionPath() {
        return solutionPath;
    }

    /**
     * Sets the solution path belonging to this document.
     *
     * Every cell must belong to this document's current grid.
     * Passing null clears the solution.
     *
     * Solutions are derived state and do not affect the
     * document's modified/saved status.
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
                        "Solution contains a cell that does not belong to this document's grid."
                );
            }
        }

        this.solutionPath = copiedPath;
    }

    // GENERATION SETTINGS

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

    // FILE METADATA

    /**
     * Returns the associated file path, if this document
     * has previously been saved or loaded.
     */
    public Optional<Path> getFilePath() {
        return Optional.ofNullable(filePath);
    }

    /**
     * Returns the document's display name.
     *
     * Unsaved documents are displayed as "Untitled".
     */
    public String getDisplayName() {
        return filePath == null
                ? "Untitled"
                : filePath.getFileName().toString();
    }

    /**
     * Returns whether the document contains unsaved changes.
     */
    public boolean isModified() {
        return modified;
    }

    /**
     * Marks this document as modified.
     *
     * This can be used after modifying the grid directly,
     * since MazeGrid is intentionally kept reusable.
     */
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