
# MazinStuff Documentation Screenshots

This document defines the screenshots required for the redesigned MazinStuff README and User Guide.

Screenshots must be captured from the actual application running from the current workspace implementation.

Do not use mockups, generated UI images, or screenshots of the previous interface.

## Screenshot directory

Save the final images in:

```text
docs/screenshots/
```

Use PNG format and descriptive filenames.

## Required screenshots

### 1. Main application workspace

**Filename:** `01-main-workspace.png`

Capture the complete application window with:

- Menu bar visible.
- Main toolbar visible.
- Tool sidebar expanded.
- A generated maze visible in the central workspace.
- Status bar visible.

This is the primary README screenshot.

### 2. Multi-document workspace

**Filename:** `02-multiple-documents.png`

Capture:

- At least two open maze documents.
- Their document tabs visible.
- One active document selected.
- Different maze settings or geometries where practical.

The image should communicate that several documents belong to one application window.

### 3. Split workspace

**Filename:** `03-split-workspace.png`

Capture:

- Two visible workspace panes.
- One document selected in each pane.
- The split divider visible.
- Different generated mazes in the two panes.

A second image may be taken for the vertical arrangement if it adds useful information.

### 4. Dockable workspace panels

**Filename:** `04-dockable-workspace.png`

Capture the Workspace menu or a representative docked/floating panel arrangement.

Show at least one of the following:

- Dock To options.
- A panel docked on the right or bottom.
- A floating Statistics or Tools panel.

The capture should demonstrate the actual docking feature.

### 5. Maze generation and solver controls

**Filename:** `05-generation-and-solving.png`

Capture the expanded sidebar with:

- Maze Generation.
- Maze Editor.
- Solver.

Show a generated maze and a visible solution path if practical.

### 6. Appearance customization

**Filename:** `06-appearance-customization.png`

Capture the actual theme customizer with a selected maze appearance.

Do not show settings that are not available in the current build.

## Optional screenshots

These images are useful if the relevant interface is stable:

- `07-playable-mode.png` — player movement and Fog of War.
- `08-statistics.png` — the Statistics panel with a generated maze.
- `09-floating-panel.png` — a detached panel window.

## Capture guidelines

- Capture the real application window, not the entire desktop.
- Use a resolution of at least 1280 × 720.
- Keep the same scaling and window size across screenshots.
- Use a generated maze rather than an empty workspace.
- Avoid open dialogs unless the dialog itself is what the screenshot demonstrates.
- Do not include personal file paths, usernames or unrelated desktop notifications.
- Use the same application appearance mode across the main screenshots where practical.
- Keep the images readable when displayed in the GitHub README.

## README embedding

After the images have been captured and committed, embed the main application image in the root README:

```markdown
![MazinStuff application workspace](docs/screenshots/01-main-workspace.png)
```

Additional screenshots can be embedded in the User Guide near the feature they explain.

Do not add Markdown image references until the corresponding files exist in the repository.
