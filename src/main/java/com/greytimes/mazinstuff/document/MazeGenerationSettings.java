package com.greytimes.mazinstuff.document;

import com.greytimes.mazinstuff.model.configuration.EntranceExitMode;
import com.greytimes.mazinstuff.model.topology.TopologyType;

import java.util.Objects;

/**
 * Immutable generation configuration belonging to a MazeDocument.
 *
 * These settings describe how the document's maze was generated.
 * Application-wide preferences, such as the theme, do not belong here.
 */
public record MazeGenerationSettings(
        TopologyType topology,
        int width,
        int height,
        EntranceExitMode entranceExitMode,
        String algorithm,
        double complexityFactor
) {

    public static final String DEFAULT_ALGORITHM =
            "Recursive Backtracker (DFS)";

    public MazeGenerationSettings {
        Objects.requireNonNull(topology, "Topology cannot be null.");
        Objects.requireNonNull(
                entranceExitMode,
                "Entrance/exit mode cannot be null."
        );

        algorithm = Objects.requireNonNull(
                algorithm,
                "Generation algorithm cannot be null."
        ).trim();

        if (algorithm.isEmpty()) {
            throw new IllegalArgumentException(
                    "Generation algorithm cannot be empty."
            );
        }

        if (width < 1 || height < 1) {
            throw new IllegalArgumentException(
                    "Maze dimensions must be positive."
            );
        }

        if (!Double.isFinite(complexityFactor)
                || complexityFactor < 0.0
                || complexityFactor > 1.0) {
            throw new IllegalArgumentException(
                    "Complexity factor must be between 0.0 and 1.0."
            );
        }
    }

    /**
     * Returns the default settings used when creating a new document.
     */
    public static MazeGenerationSettings defaults() {
        return new MazeGenerationSettings(
                TopologyType.RECTANGULAR,
                20,
                20,
                EntranceExitMode.LEFT_TO_RIGHT,
                DEFAULT_ALGORITHM,
                0.5
        );
    }
}