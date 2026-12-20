package com.greytimes.mazinstuff.controller;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/**
 * Persists the most recently opened or saved maze files.
 *
 * Recent paths are stored in the user's Java Preferences node,
 * so the list survives application restarts.
 */
public final class RecentMazeFiles {

    private static final int MAX_RECENT_FILES = 12;

    private static final String COUNT_KEY = "recent.count";

    private static final String FILE_KEY_PREFIX = "recent.file.";

    private final Preferences preferences;

    public RecentMazeFiles() {
        this(
                Preferences.userNodeForPackage(
                        RecentMazeFiles.class
                )
        );
    }

    /**
     * Constructor with injectable preferences for testing.
     */
    public RecentMazeFiles(Preferences preferences) {

        this.preferences = Objects.requireNonNull(
                preferences,
                "Preferences cannot be null."
        );
    }

    /**
     * Returns recent files in most-recent-first order.
     *
     * Paths which no longer point to regular files are removed.
     */
    public synchronized List<Path> getRecentFiles() {

        int count = Math.max(
                0,
                Math.min(
                        MAX_RECENT_FILES,
                        preferences.getInt(COUNT_KEY, 0)
                )
        );

        List<Path> result = new ArrayList<>();

        Set<Path> uniquePaths = new LinkedHashSet<>();

        for (int i = 0; i < count; i++) {

            String storedPath = preferences.get(
                    FILE_KEY_PREFIX + i,
                    null
            );

            if (storedPath == null || storedPath.isBlank()) {
                continue;
            }

            try {

                Path path = Path.of(storedPath)
                        .toAbsolutePath()
                        .normalize();

                if (Files.isRegularFile(path)
                        && uniquePaths.add(path)) {

                    result.add(path);
                }

            } catch (InvalidPathException ignored) {
                // Ignore invalid old preference entries.
            }
        }

        if (result.size() != count) {
            store(result);
        }

        return List.copyOf(result);
    }

    /**
     * Adds a file to the beginning of the recent list.
     *
     * An already-listed path is moved to the first position.
     */
    public synchronized void add(Path file) {

        Objects.requireNonNull(
                file,
                "File path cannot be null."
        );

        Path normalized = file.toAbsolutePath().normalize();

        List<Path> updated = new ArrayList<>();

        updated.add(normalized);

        for (Path existing : getRecentFiles()) {

            if (existing.equals(normalized)) {
                continue;
            }

            if (updated.size() >= MAX_RECENT_FILES) {
                break;
            }

            updated.add(existing);
        }

        store(updated);
    }

    /**
     * Removes one path from the recent list.
     */
    public synchronized void remove(Path file) {

        if (file == null) {
            return;
        }

        Path normalized = file.toAbsolutePath().normalize();

        List<Path> updated = new ArrayList<>();

        for (Path existing : getRecentFiles()) {

            if (!existing.equals(normalized)) {
                updated.add(existing);
            }
        }

        store(updated);
    }

    /**
     * Clears all recent-file entries.
     */
    public synchronized void clear() {
        store(List.of());
    }

    private void store(List<Path> paths) {

        int count = Math.min(
                MAX_RECENT_FILES,
                paths.size()
        );

        for (int i = 0; i < count; i++) {

            preferences.put(
                    FILE_KEY_PREFIX + i,
                    paths.get(i).toString()
            );
        }

        int previousCount = preferences.getInt(COUNT_KEY, 0);

        for (int i = count; i < previousCount; i++) {
            preferences.remove(FILE_KEY_PREFIX + i);
        }

        preferences.putInt(COUNT_KEY, count);

        try {
            preferences.flush();
        } catch (BackingStoreException exception) {
            System.err.println(
                    "Could not persist recent maze files: "
                            + exception.getMessage()
            );
        }
    }
}