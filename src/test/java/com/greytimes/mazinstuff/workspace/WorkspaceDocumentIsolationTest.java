
package com.greytimes.mazinstuff.workspace;

import com.greytimes.mazinstuff.document.MazeDocument;
import com.greytimes.mazinstuff.document.MazeGenerationSettings;
import com.greytimes.mazinstuff.model.configuration.EntranceExitMode;
import com.greytimes.mazinstuff.model.grid.MazeGrid;
import com.greytimes.mazinstuff.model.topology.TopologyType;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WorkspaceDocumentIsolationTest {

    @Test
    void documentsMustRemainIndependentWhenActiveDocumentChanges() {

        WorkspaceManager workspace = new WorkspaceManager();

        // CREATE TWO DOCUMENTS

        MazeDocument first = workspace.createDocument();
        MazeDocument second = workspace.createDocument();

        // ASSIGN INDEPENDENT GRIDS

        MazeGrid firstGrid = new MazeGrid(10, 10);
        MazeGrid secondGrid = new MazeGrid(20, 20);

        first.setGrid(firstGrid);
        second.setGrid(secondGrid);

        // MODIFY FIRST DOCUMENT

        first.setSeed(111L);
        first.setFogOfWarEnabled(true);
        first.setFogRadius(5);

        first.setGenerationSettings(
                new MazeGenerationSettings(
                        TopologyType.RECTANGULAR,
                        10,
                        10,
                        EntranceExitMode.LEFT_TO_RIGHT,
                        "Randomized Prim's",
                        0.8
                )
        );

        first.getPlayer().spawn(firstGrid);

        // MODIFY SECOND DOCUMENT DIFFERENTLY

        second.setSeed(222L);
        second.setFogOfWarEnabled(false);
        second.setFogRadius(2);

        second.getPlayer().reset();

        // VERIFY INDEPENDENT STATE

        assertEquals(111L, first.getSeed());
        assertEquals(222L, second.getSeed());

        assertEquals(100, first.getGrid().getCellCount());
        assertEquals(400, second.getGrid().getCellCount());

        assertTrue(first.isFogOfWarEnabled());
        assertFalse(second.isFogOfWarEnabled());

        assertEquals(5, first.getFogRadius());
        assertEquals(2, second.getFogRadius());

        assertNotNull(first.getPlayer().getCurrentCell());
        assertNull(second.getPlayer().getCurrentCell());

        // SWITCH ACTIVE DOCUMENT

        assertTrue(workspace.activateDocument(second.getId()));
        assertSame(second, workspace.getActiveDocument());

        // MODIFY SECOND AFTER SWITCHING

        second.setSeed(333L);

        // FIRST DOCUMENT MUST REMAIN UNCHANGED

        assertEquals(111L, first.getSeed());
        assertEquals(333L, second.getSeed());

        assertSame(firstGrid, first.getGrid());
        assertSame(secondGrid, second.getGrid());

        // SWITCH BACK

        assertTrue(workspace.activateDocument(first.getId()));
        assertSame(first, workspace.getActiveDocument());

        assertEquals(111L, workspace.getActiveDocument().getSeed());
    }

    @Test
    void closingDocumentMustNotModifyRemainingDocuments() {

        WorkspaceManager workspace = new WorkspaceManager();

        MazeDocument first = workspace.createDocument();
        MazeDocument second = workspace.createDocument();

        first.setGrid(new MazeGrid(10, 10));
        second.setGrid(new MazeGrid(20, 20));

        first.setSeed(100L);
        second.setSeed(200L);

        assertTrue(workspace.activateDocument(first.getId()));

        assertTrue(workspace.closeDocument(first.getId()));

        assertSame(second, workspace.getActiveDocument());

        assertEquals(200L, second.getSeed());
        assertEquals(400, second.getGrid().getCellCount());

        assertEquals(1, workspace.getOpenDocumentCount());
    }
}
