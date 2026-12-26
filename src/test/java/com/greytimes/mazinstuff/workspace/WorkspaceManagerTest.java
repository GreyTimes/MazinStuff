package com.greytimes.mazinstuff.workspace;

import com.greytimes.mazinstuff.document.MazeDocument;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class WorkspaceManagerTest {

    @Test
    void creatingDocumentRegistersItAndMakesItActive() {

        WorkspaceManager workspace = new WorkspaceManager();

        MazeDocument document = workspace.createDocument();

        assertEquals(1, workspace.getOpenDocumentCount());
        assertSame(document, workspace.getActiveDocument());
        assertEquals(
                document.getId(),
                workspace.getActiveDocumentId().orElseThrow()
        );
        assertSame(
                document,
                workspace.findDocument(document.getId()).orElseThrow()
        );
    }

    @Test
    void creatingSeveralDocumentsKeepsEachDocumentRegistered() {

        WorkspaceManager workspace = new WorkspaceManager();

        MazeDocument first = workspace.createDocument();
        MazeDocument second = workspace.createDocument();
        MazeDocument third = workspace.createDocument();

        assertEquals(3, workspace.getOpenDocumentCount());
        assertNotSame(first, second);
        assertNotSame(second, third);
        assertNotSame(first, third);

        assertEquals(
                List.of(first, second, third),
                workspace.getOpenDocuments()
        );

        assertSame(third, workspace.getActiveDocument());
    }

    @Test
    void registeringExistingDocumentDoesNotReplaceCurrentActiveDocument() {

        WorkspaceManager workspace = new WorkspaceManager();
        MazeDocument first = new MazeDocument(100L);
        MazeDocument second = new MazeDocument(200L);

        workspace.addDocument(first);

        assertSame(first, workspace.getActiveDocument());

        workspace.addDocument(second);

        assertSame(first, workspace.getActiveDocument());
        assertEquals(2, workspace.getOpenDocumentCount());
    }

    @Test
    void registeringSameDocumentTwiceIsIdempotent() {

        WorkspaceManager workspace = new WorkspaceManager();
        MazeDocument document = new MazeDocument(300L);

        workspace.addDocument(document);
        workspace.addDocument(document);

        assertEquals(1, workspace.getOpenDocumentCount());
        assertSame(document, workspace.getActiveDocument());
    }

    @Test
    void openDocumentsAreReturnedInOpeningOrderAsImmutableSnapshot() {

        WorkspaceManager workspace = new WorkspaceManager();

        MazeDocument first = workspace.createDocument();
        MazeDocument second = workspace.createDocument();
        MazeDocument third = workspace.createDocument();

        List<MazeDocument> snapshot = workspace.getOpenDocuments();

        assertEquals(List.of(first, second, third), snapshot);

        assertThrows(
                UnsupportedOperationException.class,
                snapshot::clear
        );

        workspace.closeDocument(second.getId());

        // The returned list is a snapshot, not a live view of the workspace.
        assertEquals(List.of(first, second, third), snapshot);
        assertEquals(List.of(first, third), workspace.getOpenDocuments());
    }

    @Test
    void findDocumentReturnsEmptyForNullOrUnknownIdentity() {

        WorkspaceManager workspace = new WorkspaceManager();
        MazeDocument document = workspace.createDocument();

        assertTrue(workspace.findDocument(null).isEmpty());
        assertTrue(workspace.findDocument(UUID.randomUUID()).isEmpty());
        assertSame(
                document,
                workspace.findDocument(document.getId()).orElseThrow()
        );
    }

    @Test
    void activatingUnknownOrNullIdentityDoesNotChangeActiveDocument() {

        WorkspaceManager workspace = new WorkspaceManager();
        MazeDocument first = workspace.createDocument();
        MazeDocument second = workspace.createDocument();

        assertSame(second, workspace.getActiveDocument());

        assertFalse(workspace.activateDocument(UUID.randomUUID()));
        assertFalse(workspace.activateDocument(null));

        assertSame(second, workspace.getActiveDocument());

        assertTrue(workspace.activateDocument(first.getId()));

        assertSame(first, workspace.getActiveDocument());
        assertEquals(first.getId(), workspace.getActiveDocumentId().orElseThrow());
    }

    @Test
    void closingInactiveDocumentLeavesActiveDocumentUnchanged() {

        WorkspaceManager workspace = new WorkspaceManager();
        MazeDocument first = workspace.createDocument();
        MazeDocument second = workspace.createDocument();
        MazeDocument third = workspace.createDocument();

        assertSame(third, workspace.getActiveDocument());

        assertTrue(workspace.closeDocument(first.getId()));

        assertEquals(2, workspace.getOpenDocumentCount());
        assertSame(third, workspace.getActiveDocument());
        assertTrue(workspace.findDocument(first.getId()).isEmpty());
    }

    @Test
    void closingActiveDocumentSelectsFirstRemainingDocumentInOpeningOrder() {

        WorkspaceManager workspace = new WorkspaceManager();
        MazeDocument first = workspace.createDocument();
        MazeDocument second = workspace.createDocument();
        MazeDocument third = workspace.createDocument();

        assertTrue(workspace.activateDocument(third.getId()));
        assertSame(third, workspace.getActiveDocument());

        assertTrue(workspace.closeDocument(third.getId()));

        assertEquals(2, workspace.getOpenDocumentCount());
        assertSame(first, workspace.getActiveDocument());
        assertEquals(first.getId(), workspace.getActiveDocumentId().orElseThrow());
        assertTrue(workspace.findDocument(third.getId()).isEmpty());

        assertTrue(workspace.activateDocument(second.getId()));
        assertTrue(workspace.closeDocument(second.getId()));

        assertSame(first, workspace.getActiveDocument());
    }

    @Test
    void closingLastDocumentLeavesWorkspaceWithoutAnActiveDocument() {

        WorkspaceManager workspace = new WorkspaceManager();
        MazeDocument document = workspace.createDocument();

        assertTrue(workspace.closeDocument(document.getId()));

        assertEquals(0, workspace.getOpenDocumentCount());
        assertTrue(workspace.getOpenDocuments().isEmpty());
        assertNull(workspace.getActiveDocument());
        assertTrue(workspace.getActiveDocumentId().isEmpty());
    }

    @Test
    void closingNullOrUnknownIdentityReturnsFalseWithoutChangingWorkspace() {

        WorkspaceManager workspace = new WorkspaceManager();
        MazeDocument document = workspace.createDocument();

        assertFalse(workspace.closeDocument(null));
        assertFalse(workspace.closeDocument(UUID.randomUUID()));

        assertEquals(1, workspace.getOpenDocumentCount());
        assertSame(document, workspace.getActiveDocument());
    }

    @Test
    void registeringNullDocumentIsRejected() {

        WorkspaceManager workspace = new WorkspaceManager();

        assertThrows(
                NullPointerException.class,
                () -> workspace.addDocument(null)
        );

        assertEquals(0, workspace.getOpenDocumentCount());
        assertNull(workspace.getActiveDocument());
    }
}