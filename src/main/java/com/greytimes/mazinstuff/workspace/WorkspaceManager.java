package com.greytimes.mazinstuff.workspace;

import com.greytimes.mazinstuff.document.MazeDocument;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Manages the documents currently open in the application.
 *
 * Responsibilities:
 * - Creating and registering documents.
 * - Tracking the active document.
 * - Activating documents by identity.
 * - Closing documents.
 *
 * The manager does not depend on JavaFX or the view layer.
 */
public final class WorkspaceManager {

    // DOCUMENT STORAGE

    /*
     * LinkedHashMap preserves document opening order.
     * This gives us deterministic document ordering for
     * the future tab interface.
     */
    private final Map<UUID, MazeDocument> documents =
            new LinkedHashMap<>();

    private UUID activeDocumentId;

    // DOCUMENT CREATION

    /**
     * Creates a new document and makes it active.
     */
    public MazeDocument createDocument() {
        MazeDocument document = new MazeDocument();

        addDocument(document);
        activeDocumentId = document.getId();

        return document;
    }

    /**
     * Registers an existing document.
     *
     * This is useful when opening a document from a file.
     * The document becomes active only when the workspace
     * currently has no active document.
     */
    public void addDocument(MazeDocument document) {
        Objects.requireNonNull(
                document,
                "Cannot register a null document."
        );

        UUID documentId = document.getId();

        MazeDocument existing = documents.get(documentId);

        if (existing == document) {
            return;
        }

        if (existing != null) {
            throw new IllegalArgumentException(
                    "A different document with this identity is already open."
            );
        }

        documents.put(documentId, document);

        if (activeDocumentId == null) {
            activeDocumentId = documentId;
        }
    }

    // DOCUMENT ACCESS

    /**
     * Returns all open documents in their opening order.
     *
     * The returned list cannot be modified.
     */
    public List<MazeDocument> getOpenDocuments() {
        return List.copyOf(documents.values());
    }

    /**
     * Finds an open document by its identity.
     */
    public Optional<MazeDocument> findDocument(UUID documentId) {
        if (documentId == null) {
            return Optional.empty();
        }

        return Optional.ofNullable(documents.get(documentId));
    }

    /**
     * Returns the currently active document.
     *
     * Returns null when no document is open.
     */
    public MazeDocument getActiveDocument() {
        if (activeDocumentId == null) {
            return null;
        }

        return documents.get(activeDocumentId);
    }

    /**
     * Returns the identity of the active document, if one exists.
     */
    public Optional<UUID> getActiveDocumentId() {
        return Optional.ofNullable(activeDocumentId);
    }

    public int getOpenDocumentCount() {
        return documents.size();
    }

    // DOCUMENT ACTIVATION

    /**
     * Activates an already-open document.
     *
     * @return true if the document exists and was activated.
     */
    public boolean activateDocument(UUID documentId) {
        if (documentId == null || !documents.containsKey(documentId)) {
            return false;
        }

        activeDocumentId = documentId;
        return true;
    }

    // DOCUMENT CLOSURE

    /**
     * Closes an open document.
     *
     * When the active document is closed, the first remaining
     * document in opening order becomes active.
     *
     * @return true if the document was found and closed.
     */
    public boolean closeDocument(UUID documentId) {
        if (documentId == null || documents.remove(documentId) == null) {
            return false;
        }

        if (documentId.equals(activeDocumentId)) {
            activeDocumentId = documents.isEmpty()
                    ? null
                    : new ArrayList<>(documents.keySet()).get(0);
        }

        return true;
    }
}