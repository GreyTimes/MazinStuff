package com.greytimes.mazinstuff.document.history.commands;

import com.greytimes.mazinstuff.document.history.MazeEditCommand;

import java.util.List;
import java.util.Objects;

/**
 * Reverses a collection of previously executed commands.
 *
 * Undoing this command reapplies those commands in their
 * original execution order.
 */
public final class ResetMazeEditsCommand implements MazeEditCommand {

    private final List<MazeEditCommand> commands;

    public ResetMazeEditsCommand(List<MazeEditCommand> commands) {

        this.commands = List.copyOf(
                Objects.requireNonNull(
                        commands,
                        "Command collection cannot be null."
                )
        );
    }

    @Override
    public void execute() {

        // Reverse chronological order.
        for (int i = commands.size() - 1; i >= 0; i--) {
            commands.get(i).undo();
        }
    }

    @Override
    public void undo() {

        // Original chronological order.
        for (MazeEditCommand command : commands) {
            command.execute();
        }
    }

    @Override
    public String description() {
        return "Reset maze edits";
    }
}