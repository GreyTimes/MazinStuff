package com.greytimes.mazinstuff.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import java.util.List;
import java.util.UUID;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.*;

class RecentMazeFilesTest {

    @TempDir
    Path temporaryDirectory;

    private Preferences preferences;

    private RecentMazeFiles recentFiles;

    @BeforeEach
    void setUp() {

        preferences = Preferences.userRoot().node(
                "mazinstuff-tests/" + UUID.randomUUID()
        );

        recentFiles = new RecentMazeFiles(preferences);
    }

    @AfterEach
    void tearDown() throws BackingStoreException {

        preferences.removeNode();

        preferences.flush();
    }

    @Test
    void addStoresMostRecentFirst() throws Exception {

        Path first = Files.createFile(
                temporaryDirectory.resolve("first.maze")
        );

        Path second = Files.createFile(
                temporaryDirectory.resolve("second.maze")
        );

        recentFiles.add(first);

        recentFiles.add(second);

        assertEquals(
                List.of(
                        second.toAbsolutePath().normalize(),
                        first.toAbsolutePath().normalize()
                ),
                recentFiles.getRecentFiles()
        );
    }

    @Test
    void addingExistingPathMovesItToFirstPosition() throws Exception {

        Path first = Files.createFile(
                temporaryDirectory.resolve("first.maze")
        );

        Path second = Files.createFile(
                temporaryDirectory.resolve("second.maze")
        );

        recentFiles.add(first);

        recentFiles.add(second);

        recentFiles.add(first);

        assertEquals(
                List.of(
                        first.toAbsolutePath().normalize(),
                        second.toAbsolutePath().normalize()
                ),
                recentFiles.getRecentFiles()
        );

        assertEquals(
                2,
                recentFiles.getRecentFiles().size()
        );
    }

    @Test
    void recentFilesSurviveManagerRecreation() throws Exception {

        Path file = Files.createFile(
                temporaryDirectory.resolve("saved.maze")
        );

        recentFiles.add(file);

        RecentMazeFiles recreated =
                new RecentMazeFiles(preferences);

        assertEquals(
                List.of(file.toAbsolutePath().normalize()),
                recreated.getRecentFiles()
        );
    }

    @Test
    void removeDeletesOnlySpecifiedPath() throws Exception {

        Path first = Files.createFile(
                temporaryDirectory.resolve("first.maze")
        );

        Path second = Files.createFile(
                temporaryDirectory.resolve("second.maze")
        );

        recentFiles.add(first);

        recentFiles.add(second);

        recentFiles.remove(first);

        assertEquals(
                List.of(second.toAbsolutePath().normalize()),
                recentFiles.getRecentFiles()
        );
    }

    @Test
    void clearRemovesAllRecentFiles() throws Exception {

        Path file = Files.createFile(
                temporaryDirectory.resolve("saved.maze")
        );

        recentFiles.add(file);

        recentFiles.clear();

        assertTrue(recentFiles.getRecentFiles().isEmpty());
    }

    @Test
    void missingFilesAreRemovedFromRecentList() throws Exception {

        Path file = Files.createFile(
                temporaryDirectory.resolve("temporary.maze")
        );

        recentFiles.add(file);

        Files.delete(file);

        assertTrue(recentFiles.getRecentFiles().isEmpty());
    }
}