package com.greytimes.mazinstuff.controller;

import com.greytimes.mazinstuff.document.MazeDocument;
import com.greytimes.mazinstuff.document.history.commands.TogglePassageCommand;
import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.view.rendering.MazeCanvas;

import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Handles direct maze editing interactions.
 *
 * Right-click two adjacent cells to toggle the passage between them.
 * Every edit is stored in the owning document's edit history.
 */
public final class MazeEditingController {

    private final Supplier<MazeDocument> documentSupplier;

    private final Consumer<String> statusUpdater;

    private Function<MazeDocument, MazeCanvas> canvasResolver =
            ignored -> null;

    private final Set<MazeCanvas> registeredCanvases =
            Collections.newSetFromMap(new IdentityHashMap<>());

    /**
     * The first cell selected for each document.
     */
    private final Map<UUID, Cell> selectedCells = new java.util.HashMap<>();

    public MazeEditingController(
            Supplier<MazeDocument> documentSupplier,
            Consumer<String> statusUpdater
    ) {
        this.documentSupplier = Objects.requireNonNull(
                documentSupplier,
                "Document supplier cannot be null."
        );

        this.statusUpdater = Objects.requireNonNull(
                statusUpdater,
                "Status updater cannot be null."
        );
    }

    /**
     * Resolves the canvas belonging to a document.
     *
     * This is required by the multi-document and split-pane workspace.
     */
    public void setCanvasResolver(
            Function<MazeDocument, MazeCanvas> canvasResolver
    ) {
        this.canvasResolver = Objects.requireNonNull(
                canvasResolver,
                "Canvas resolver cannot be null."
        );
    }

    /**
     * Installs the editing handler on a canvas.
     *
     * addEventHandler is used rather than setOnMouseClicked so this
     * controller does not overwrite the gameplay controller's handler.
     */
    public void registerCanvas(MazeCanvas canvas) {
        if (canvas == null || !registeredCanvases.add(canvas)) {
            return;
        }

        canvas.addEventHandler(
                MouseEvent.MOUSE_CLICKED,
                event -> handleMouseClick(canvas, event)
        );
    }

    private void handleMouseClick(
            MazeCanvas canvas,
            MouseEvent event
    ) {
        if (event.getButton() != MouseButton.SECONDARY) {
            return;
        }

        MazeDocument document = documentSupplier.get();

        if (document == null || canvasFor(document) != canvas) {
            return;
        }

        MazeGrid grid = document.getGrid();

        if (grid == null
                || document.isGenerationRunning()
                || document.isPlayModeEnabled()
                || document.isCustomSelectionPending()) {
            return;
        }

        Cell clickedCell = canvas.findCellAt(
                event.getX(),
                event.getY()
        );

        if (clickedCell == null) {
            clearSelection(document, canvas);
            return;
        }

        handleCellSelection(document, canvas, grid, clickedCell);

        event.consume();
    }

    private void handleCellSelection(
            MazeDocument document,
            MazeCanvas canvas,
            MazeGrid grid,
            Cell clickedCell
    ) {
        UUID documentId = document.getId();

        Cell selectedCell = selectedCells.get(documentId);

        // FIRST CLICK: SELECT THE FIRST CELL

        if (selectedCell == null) {
            selectedCells.put(documentId, clickedCell);

            canvas.setHighlightedCells(List.of(clickedCell));

            statusUpdater.accept(
                    "First cell selected. Right-click an adjacent cell to toggle the passage."
            );

            return;
        }

        // CLICKING THE SAME CELL CANCELS THE SELECTION

        if (selectedCell == clickedCell) {
            clearSelection(document, canvas);

            statusUpdater.accept(
                    "Passage selection cancelled."
            );

            return;
        }

        // NON-ADJACENT CELL: USE IT AS THE NEW FIRST CELL

        if (!selectedCell.getNeighbors().containsKey(clickedCell)
                || !clickedCell.getNeighbors().containsKey(selectedCell)) {

            selectedCells.put(documentId, clickedCell);

            canvas.setHighlightedCells(List.of(clickedCell));

            statusUpdater.accept(
                    "That cell is not adjacent. A new first cell has been selected."
            );

            return;
        }

        // SECOND CLICK: TOGGLE THE PASSAGE

        boolean passageWasOpen =
                selectedCell.isPassageOpenTo(clickedCell);

        try {
            document.getEditHistory().execute(
                    new TogglePassageCommand(
                            grid,
                            selectedCell,
                            clickedCell
                    )
            );

            statusUpdater.accept(
                    passageWasOpen
                            ? "Passage closed."
                            : "Passage opened."
            );

        } catch (IllegalArgumentException ex) {
            statusUpdater.accept(
                    "Could not edit passage: " + ex.getMessage()
            );

        } finally {
            clearSelection(document, canvas);
            canvas.draw();
        }
    }

    private MazeCanvas canvasFor(MazeDocument document) {
        MazeCanvas canvas = canvasResolver.apply(document);

        return canvas;
    }

    private void clearSelection(
            MazeDocument document,
            MazeCanvas canvas
    ) {
        if (document != null) {
            selectedCells.remove(document.getId());
        }

        if (canvas != null) {
            canvas.setHighlightedCells(List.of());
        }
    }

    /**
     * Clears any pending selection when a document is closed.
     */
    public void closeDocument(MazeDocument document) {
        if (document == null) {
            return;
        }

        selectedCells.remove(document.getId());

        MazeCanvas canvas = canvasFor(document);

        if (canvas != null) {
            canvas.setHighlightedCells(List.of());
        }
    }
}