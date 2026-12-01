package com.greytimes.mazinstuff.workspace;

import com.greytimes.mazinstuff.document.MazeDocument;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WorkspaceManagerTest {

    @Test
    void workspaceShouldInitiallyHaveNoDocuments() {
        WorkspaceManager workspace = new WorkspaceManager();

        assertEquals(0, workspace.getOpenDocumentCount());
        assertTrue(workspace.getOpenDocuments().isEmpty());
        assertNull(workspace.getActiveDocument());
        assertTrue(workspace.getActiveDocumentId().isEmpty());
    }

    @Test
    void creatingDocumentShouldRegisterAndActivateIt() {
        WorkspaceManager workspace = new WorkspaceManager();

        MazeDocument document = workspace.createDocument();

        assertEquals(1, workspace.getOpenDocumentCount());

        assertSame(
                document,
                workspace.getActiveDocument()
        );

        assertTrue(
                workspace.findDocument(document.getId()).isPresent()
        );
    }

    @Test
    void workspaceShouldManageMultipleIndependentDocuments() {
        WorkspaceManager workspace = new WorkspaceManager();

        MazeDocument first = workspace.createDocument();
        MazeDocument second = workspace.createDocument();

        assertEquals(2, workspace.getOpenDocumentCount());

        assertEquals(
                2,
                workspace.getOpenDocuments().size()
        );

        assertNotEquals(first.getId(), second.getId());

        assertSame(second, workspace.getActiveDocument());

        assertSame(
                first,
                workspace.findDocument(first.getId()).orElseThrow()
        );

        assertSame(
                second,
                workspace.findDocument(second.getId()).orElseThrow()
        );
    }

    @Test
    void workspaceShouldActivateDocumentByIdentity() {
        WorkspaceManager workspace = new WorkspaceManager();

        MazeDocument first = workspace.createDocument();
        MazeDocument second = workspace.createDocument();

        assertSame(second, workspace.getActiveDocument());

        boolean activated = workspace.activateDocument(first.getId());

        assertTrue(activated);
        assertSame(first, workspace.getActiveDocument());
    }

    @Test
    void workspaceShouldRejectUnknownDocumentActivation() {
        WorkspaceManager workspace = new WorkspaceManager();

        MazeDocument document = workspace.createDocument();

        boolean activated = workspace.activateDocument(
                java.util.UUID.randomUUID()
        );

        assertFalse(activated);
        assertSame(document, workspace.getActiveDocument());
    }

    @Test
    void addingExistingDocumentShouldRegisterIt() {
        WorkspaceManager workspace = new WorkspaceManager();

        MazeDocument document = new MazeDocument(123L);

        workspace.addDocument(document);

        assertEquals(1, workspace.getOpenDocumentCount());
        assertSame(document, workspace.getActiveDocument());
    }

    @Test
    void addingSameDocumentTwiceShouldNotDuplicateIt() {
        WorkspaceManager workspace = new WorkspaceManager();

        MazeDocument document = new MazeDocument(123L);

        workspace.addDocument(document);
        workspace.addDocument(document);

        assertEquals(1, workspace.getOpenDocumentCount());
    }

    @Test
    void closingActiveDocumentShouldActivateAnotherDocument() {
        WorkspaceManager workspace = new WorkspaceManager();

        MazeDocument first = workspace.createDocument();
        MazeDocument second = workspace.createDocument();

        assertSame(second, workspace.getActiveDocument());

        boolean closed = workspace.closeDocument(second.getId());

        assertTrue(closed);

        assertEquals(1, workspace.getOpenDocumentCount());
        assertSame(first, workspace.getActiveDocument());

        assertTrue(
                workspace.findDocument(second.getId()).isEmpty()
        );
    }

    @Test
    void closingLastDocumentShouldLeaveWorkspaceEmpty() {
        WorkspaceManager workspace = new WorkspaceManager();

        MazeDocument document = workspace.createDocument();

        boolean closed = workspace.closeDocument(document.getId());

        assertTrue(closed);

        assertEquals(0, workspace.getOpenDocumentCount());
        assertNull(workspace.getActiveDocument());
    }

    @Test
    void closingUnknownDocumentShouldNotChangeWorkspace() {
        WorkspaceManager workspace = new WorkspaceManager();

        MazeDocument document = workspace.createDocument();

        boolean closed = workspace.closeDocument(
                java.util.UUID.randomUUID()
        );

        assertFalse(closed);

        assertEquals(1, workspace.getOpenDocumentCount());
        assertSame(document, workspace.getActiveDocument());
    }
}