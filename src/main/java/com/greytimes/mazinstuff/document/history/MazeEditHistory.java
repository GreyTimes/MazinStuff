package com.greytimes.mazinstuff.document.history;

import com.greytimes.mazinstuff.document.history.commands.ResetMazeEditsCommand;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Maintains undo and redo history for one maze document.
 *
 * This class has no JavaFX dependencies.
 */
public final class MazeEditHistory {

    private final Deque<MazeEditCommand> undoStack =
            new ArrayDeque<>();

    private final Deque<MazeEditCommand> redoStack =
            new ArrayDeque<>();

    private final Set<Runnable> listeners =
            new LinkedHashSet<>();

    private final Runnable modificationCallback;

    public MazeEditHistory(Runnable modificationCallback) {
        this.modificationCallback = Objects.requireNonNull(
                modificationCallback,
                "Modification callback cannot be null."
        );
    }

    /**
     * Executes a new command and records it for undo.
     *
     * A new command invalidates all previously undone operations.
     */
    public void execute(MazeEditCommand command) {

        Objects.requireNonNull(
                command,
                "Edit command cannot be null."
        );

        command.execute();

        undoStack.push(command);

        redoStack.clear();

        notifyStateChanged();
    }

    /**
     * Reverses the most recently executed command.
     *
     * @return true when an operation was undone.
     */
    public boolean undo() {

        if (!canUndo()) {
            return false;
        }

        MazeEditCommand command = undoStack.pop();

        try {
            command.undo();
        } catch (RuntimeException exception) {
            undoStack.push(command);
            throw exception;
        }

        redoStack.push(command);

        notifyStateChanged();

        return true;
    }

    /**
     * Reapplies the most recently undone command.
     *
     * @return true when an operation was redone.
     */
    public boolean redo() {

        if (!canRedo()) {
            return false;
        }

        MazeEditCommand command = redoStack.pop();

        try {
            command.execute();
        } catch (RuntimeException exception) {
            redoStack.push(command);
            throw exception;
        }

        undoStack.push(command);

        notifyStateChanged();

        return true;
    }

    /**
     * Reverses all current edits as one undoable operation.
     *
     * Undoing this operation restores all previously applied edits.
     */
    public boolean resetEdits() {

        if (undoStack.isEmpty()) {
            return false;
        }

        // ArrayDeque iteration starts with the newest command.
        List<MazeEditCommand> commands =
                new ArrayList<>(undoStack);

        // Reset command expects chronological order.
        Collections.reverse(commands);

        ResetMazeEditsCommand resetCommand =
                new ResetMazeEditsCommand(commands);

        // Execute before changing the stacks. If an operation
        // fails, the existing history remains available.
        resetCommand.execute();

        undoStack.clear();

        redoStack.clear();

        undoStack.push(resetCommand);

        notifyStateChanged();

        return true;
    }

    /**
     * Discards both undo and redo history.
     *
     * Used when the document receives a completely new grid.
     */
    public void clear() {

        if (undoStack.isEmpty() && redoStack.isEmpty()) {
            return;
        }

        undoStack.clear();

        redoStack.clear();

        notifyStateChanged();
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    public int getUndoCount() {
        return undoStack.size();
    }

    public int getRedoCount() {
        return redoStack.size();
    }

    public String getUndoDescription() {
        return canUndo()
                ? undoStack.peek().description()
                : "";
    }

    public String getRedoDescription() {
        return canRedo()
                ? redoStack.peek().description()
                : "";
    }

    /**
     * Registers a callback for history-state changes.
     */
    public void addStateChangeListener(Runnable listener) {

        listeners.add(
                Objects.requireNonNull(
                        listener,
                        "History listener cannot be null."
                )
        );
    }

    public void removeStateChangeListener(Runnable listener) {
        listeners.remove(listener);
    }

    private void notifyStateChanged() {

        // Editing, undoing and redoing all make the document
        // potentially different from its last saved version.
        modificationCallback.run();

        for (Runnable listener : List.copyOf(listeners)) {
            listener.run();
        }
    }
}