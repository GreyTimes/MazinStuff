package com.greytimes.mazinstuff.document.history;

/**
 * One reversible operation applied to a maze document.
 *
 * Commands store only the state necessary to reverse their operation.
 */
public interface MazeEditCommand {

    /**
     * Applies the operation.
     *
     * Redo must reapply the same result, not toggle the operation.
     */
    void execute();

    /**
     * Reverses the operation.
     */
    void undo();

    /**
     * Human-readable description of the operation.
     */
    String description();
}