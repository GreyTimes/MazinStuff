package com.greytimes.mazinstuff.document.history;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MazeEditHistoryTest {

    private static final class ValueCommand implements MazeEditCommand {

        private final int[] value;

        private final int before;
        private final int after;

        ValueCommand(int[] value, int before, int after) {
            this.value = value;
            this.before = before;
            this.after = after;
        }

        @Override
        public void execute() {
            value[0] = after;
        }

        @Override
        public void undo() {
            value[0] = before;
        }

        @Override
        public String description() {
            return "Change value";
        }
    }

    @Test
    void executeUndoAndRedoShouldWork() {

        int[] value = {0};

        MazeEditHistory history =
                new MazeEditHistory(() -> { });

        history.execute(
                new ValueCommand(value, 0, 10)
        );

        assertEquals(10, value[0]);

        assertTrue(history.canUndo());
        assertFalse(history.canRedo());

        assertTrue(history.undo());

        assertEquals(0, value[0]);

        assertFalse(history.canUndo());
        assertTrue(history.canRedo());

        assertTrue(history.redo());

        assertEquals(10, value[0]);

        assertTrue(history.canUndo());
        assertFalse(history.canRedo());
    }

    @Test
    void newCommandShouldClearRedoHistory() {

        int[] value = {0};

        MazeEditHistory history =
                new MazeEditHistory(() -> { });

        history.execute(
                new ValueCommand(value, 0, 10)
        );

        history.undo();

        assertTrue(history.canRedo());

        history.execute(
                new ValueCommand(value, 0, 20)
        );

        assertEquals(20, value[0]);

        assertFalse(history.canRedo());

        assertTrue(history.canUndo());
    }

    @Test
    void multipleUndoOperationsShouldWorkInReverseOrder() {

        int[] value = {0};

        MazeEditHistory history =
                new MazeEditHistory(() -> { });

        history.execute(new ValueCommand(value, 0, 1));
        history.execute(new ValueCommand(value, 1, 2));
        history.execute(new ValueCommand(value, 2, 3));

        assertEquals(3, value[0]);

        history.undo();

        assertEquals(2, value[0]);

        history.undo();

        assertEquals(1, value[0]);

        history.undo();

        assertEquals(0, value[0]);

        assertFalse(history.canUndo());
    }

    @Test
    void resetShouldBeOneUndoableOperation() {

        int[] value = {0};

        MazeEditHistory history =
                new MazeEditHistory(() -> { });

        history.execute(new ValueCommand(value, 0, 1));
        history.execute(new ValueCommand(value, 1, 2));
        history.execute(new ValueCommand(value, 2, 3));

        assertEquals(3, value[0]);

        assertTrue(history.resetEdits());

        assertEquals(0, value[0]);

        assertEquals(1, history.getUndoCount());
        assertEquals(0, history.getRedoCount());

        // Undoing Reset restores all three edits.
        history.undo();

        assertEquals(3, value[0]);

        // Redoing Reset reverses them again.
        history.redo();

        assertEquals(0, value[0]);
    }

    @Test
    void clearShouldRemoveBothHistories() {

        int[] value = {0};

        MazeEditHistory history =
                new MazeEditHistory(() -> { });

        history.execute(new ValueCommand(value, 0, 1));

        history.undo();

        assertTrue(history.canRedo());

        history.clear();

        assertFalse(history.canUndo());
        assertFalse(history.canRedo());

        assertEquals(0, history.getUndoCount());
        assertEquals(0, history.getRedoCount());
    }

    @Test
    void stateChangeListenersShouldBeNotified() {

        int[] value = {0};
        int[] notifications = {0};

        MazeEditHistory history =
                new MazeEditHistory(() -> { });

        history.addStateChangeListener(
                () -> notifications[0]++
        );

        history.execute(
                new ValueCommand(value, 0, 1)
        );

        history.undo();

        history.redo();

        assertEquals(3, notifications[0]);
    }
}