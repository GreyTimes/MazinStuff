
# MazinStuff User Guide

This guide explains how to use the redesigned MazinStuff desktop interface.

## Contents

1. [Application layout](#1-application-layout)
2. [Creating and generating a maze](#2-creating-and-generating-a-maze)
3. [Solving a maze](#3-solving-a-maze)
4. [Playable mode and Fog of War](#4-playable-mode-and-fog-of-war)
5. [Saving, opening and exporting](#5-saving-opening-and-exporting)
6. [Working with multiple documents](#6-working-with-multiple-documents)
7. [Split workspace](#7-split-workspace)
8. [Dockable panels](#8-dockable-panels)
9. [Appearance and themes](#9-appearance-and-themes)
10. [Statistics and tools](#10-statistics-and-tools)
11. [Keyboard shortcuts](#11-keyboard-shortcuts)
12. [Menu reference](#12-menu-reference)
13. [Workspace preferences and limitations](#13-workspace-preferences-and-limitations)

---

## 1. Application layout

MazinStuff uses a multi-document desktop workspace.

The main window contains:

| Area | Description |
|---|---|
| Menu bar | Access to document operations, maze configuration, view settings, tools and workspace management. |
| Main toolbar | Shortcuts for common document, generation and zoom operations. |
| Tool sidebar | Controls organized into expandable sections. |
| Central workspace | Open maze documents and their canvases. |
| Status bar | Displays general application and workspace status. |

### Tool sidebar

The sidebar contains six main sections.

**Maze Generation**

Configure the generation algorithm, animation speed, complexity and seed. Use Generate to create the maze.

**Maze Editor**

Select the maze topology, configure entrance and exit behavior, and change dimensions.

**Solver**

Choose a pathfinding algorithm and display or hide its solution.

**Play Mode**

Enable player movement and configure Fog of War.

**Appearance**

Switch between application appearance modes and open the maze theme customizer.

**Tools**

Access saving, loading, image export, benchmarking, the Daily Challenge and share-code operations.

The sidebar can be hidden or shown through the View menu. Its dockable panel can also be moved or floated.

### Main toolbar

The main toolbar provides access to frequently used commands:

- New Maze
- Open
- Save and Save As
- Generate
- Pause, Resume and Stop
- Show or Hide Solution
- Play Mode
- Zoom In, Zoom Out and Fit

Some commands are disabled when they are not applicable to the active document.

---

## 2. Creating and generating a maze

1. Select **Maze Editor** in the sidebar.
2. Choose a topology:
   - Rectangular
   - Circular
   - Hexagonal
   - Triangular
3. Configure the maze dimensions.
4. Choose the entrance and exit configuration.
5. Open **Maze Generation**.
6. Select a generation algorithm.
7. Configure the generation speed and complexity.
8. Enter a seed or use Randomize Seed.
9. Press **Generate**.

### Generation algorithms

| Algorithm | General behavior |
|---|---|
| Recursive Backtracker (DFS) | Produces long, winding passages. |
| Randomized Prim's | Produces branched maze structures. |
| Randomized Kruskal's | Uses randomized edge selection to construct a maze. |
| Aldous-Broder | Uses random walks to generate a spanning tree. |
| Wilson's | Uses loop-erased random walks to generate a spanning tree. |

Generation can be paused, resumed or stopped using the toolbar or the Generate menu.

### Reproducing a maze

A generation seed makes it possible to reproduce a maze configuration.

To reproduce a maze:

1. Copy or enter the original seed.
2. Restore the same topology and generation settings.
3. Use the same generation algorithm.
4. Generate the maze again.

The share-code feature provides another way to share maze configurations.

---

## 3. Solving a maze

Open the **Solver** section in the sidebar.

Available algorithms:

- **Breadth-First Search (BFS)** — explores the maze by distance from the starting point and finds a path with the fewest cell transitions in an unweighted maze.
- **Depth-First Search (DFS)** — explores possible routes using depth-first traversal.
- **Dijkstra's Algorithm** — calculates a minimum-cost route using weighted distances.

Choose the desired solver, then use the solution control to calculate or display the path.

The calculated solution is visualized on the maze canvas.

Changing the selected solver affects the active document.

---

## 4. Playable mode and Fog of War

Open the **Play Mode** section.

Enable Playable Mode to navigate the generated maze.

### Player controls

For keyboard movement, use:

| Key | Movement |
|---|---|
| W | Up |
| A | Left |
| S | Down |
| D | Right |

For geometric mazes, you can also click an available highlighted neighboring cell.

Movement is restricted to valid open passages.

### Fog of War

Fog of War hides unexplored areas of the maze.

1. Enable Fog of War.
2. Adjust the visibility radius.
3. Move through the maze to discover additional cells.

The player and discovery state belong to the relevant maze document.

---

## 5. Saving, opening and exporting

### Saving a maze

Use **File > Save** or the Save toolbar command.

For an unsaved document, use **File > Save As** to choose its filename and location.

MazinStuff uses the `.maze` file format for saving maze documents.

### Opening a maze

Use **File > Open** or the Open toolbar command.

Select a `.maze` file.

The application opens the maze as a document. When the same file is already open, the existing document is selected instead of creating another copy.

### Exporting an image

Use the export controls in the Tools section to export the maze as an image.

Supported image formats include:

- PNG
- JPG

Image export is separate from saving the editable `.maze` document.

### Unsaved changes

When closing a modified document, the application asks what to do with its changes.

| Choice | Result |
|---|---|
| Save | Save the document before closing it. |
| Discard | Close without saving its latest changes. |
| Cancel | Keep the document open. |

Closing one document does not automatically save every other open document.

---

## 6. Working with multiple documents

Each open maze is represented by its own document tab.

### Creating documents

Use **File > New Maze** or the New Maze toolbar command.

A new document receives its own tab.

### Switching documents

Select a document tab to make that document active.

The application restores the selected document's settings and state, including its maze configuration and relevant gameplay and generation state.

### Opening an existing file

Opening a file that is already open selects its existing document.

It does not create a duplicate tab for the same file.

### Closing documents

Use the tab's close control or **Ctrl+W**.

Modified documents display a Save / Discard / Cancel confirmation before closing.

Closing a document also releases its document-specific generation and gameplay resources.

---

## 7. Split workspace

The split workspace allows two documents to be displayed simultaneously.

The workspace toolbar provides these commands:

| Command | Description |
|---|---|
| Split Right | Creates a left/right arrangement. |
| Split Down | Creates a top/bottom arrangement. |
| Move to Other Pane | Moves the active document to the other pane. |
| Close Active Pane | Closes the active pane while preserving its documents. |

### Creating a split

1. Open at least two documents.
2. Select **Split Right** or **Split Down**.
3. Select a document tab in each pane.
4. Drag the divider to adjust the available space.

Both panes have their own document tabs and maze canvas.

### Moving a document

1. Select the document you want to move.
2. Focus the pane containing that document.
3. Use **Move to Other Pane**.

The document is moved rather than closed and reopened.

Its document state is preserved.

### Closing a pane

Use **Close Active Pane**.

Documents belonging to that pane are preserved in the remaining workspace pane. Closing a pane is not the same operation as closing its documents.

---

## 8. Dockable panels

MazinStuff provides dockable panels around the central maze workspace.

The default panels include:

- MazinStuff Tools
- Statistics

### Moving panels

Open the **Workspace** menu.

Each registered panel provides a **Dock To** submenu with these locations:

- Dock Left
- Dock Right
- Dock Top
- Dock Bottom

Panels can also be moved using the docking interface.

### Floating panels

Select **Float Panel** to place a panel in a separate window.

A floating panel can be moved and resized independently.

Closing its floating window reattaches it to its previous docking position.

### Collapsing panels

Select **Collapse / Expand** to change the panel's visibility without removing it from the workspace.

### Restoring the default layout

Open:

**Workspace > Restore Default Workspace**

This restores registered panels to their default positions, expands them and closes their floating windows.

It does not close maze documents.

---

## 9. Appearance and themes

Application appearance and maze rendering are separate settings.

### Application appearance

Use the theme toggle or the View controls to switch between Light and Dark appearance.

The application saves its appearance preference automatically.

### Maze appearance

Open **Appearance** in the sidebar and use the theme customizer.

Maze appearance controls include theme presets and custom colors for maze elements.

Depending on the selected options, you can customize:

- Background and floor.
- Walls.
- Player appearance.
- Solution highlight.
- Generation head.
- Entrance and exit.
- Wall thickness.
- Wall corner style.
- Solid, dashed and dotted wall styles.

Application appearance does not replace the selected maze rendering configuration.

---

## 10. Statistics and tools

### Statistics

The Statistics panel displays maze information such as:

- Total cell count.
- Dead-end count.
- Solution path length.

The displayed values depend on the generated maze and available solution.

### Benchmarking

Use **Tools > Benchmarking** to compare generation and solving performance.

### Daily Challenge

Use the Daily Challenge command to access the Maze of the Day.

### Share codes

Use Copy Share Code to copy a maze configuration for sharing or reproduction.

---

## 11. Keyboard shortcuts

The following shortcuts are registered by the application command manager.

| Action | Shortcut |
|---|---|
| New Maze | Ctrl+N |
| Open Maze | Ctrl+O |
| Save | Ctrl+S |
| Save As | Ctrl+Shift+S |
| Close Current Tab | Ctrl+W |
| Next Document | Ctrl+Tab |
| Previous Document | Ctrl+Shift+Tab |
| Next Document (alternative) | Ctrl+Page Down |
| Previous Document (alternative) | Ctrl+Page Up |
| Zoom In | Ctrl+Plus |
| Zoom Out | Ctrl+Minus |
| Reset Zoom | Ctrl+0 |
| Fullscreen | F11 |

### Keyboard layout notes

The plus key can be produced differently depending on the keyboard layout. The application includes physical-key aliases for common `Ctrl+Shift+=` and `Ctrl+Plus` combinations.

Zoom Out also supports the character-based `Ctrl+-` combination.

### Gameplay shortcuts

| Key | Action |
|---|---|
| W | Move up |
| A | Move left |
| S | Move down |
| D | Move right |

For geometric mazes, clicking an available highlighted neighboring cell is also supported.

---

## 12. Menu reference

The menu bar groups commands by application responsibility.

### File

Document creation, opening, recent files, saving, closing and application exit.

### Edit

Contains editing-related entries. Undo, Redo and Select All are currently disabled and should not be treated as available editing operations.

### View

Controls sidebar, toolbar and status-bar visibility, zoom and fullscreen.

### Maze

Provides topology selection, dimensions and entrance/exit settings.

Maze Properties is currently disabled.

### Generate

Select the generation algorithm and control generation, pause, resume and stop operations.

### Solve

Select a solver and show or hide the calculated solution.

### Play

Start or stop Playable Mode and reset the player.

### Tools

Provides theme customization, benchmarking, Daily Challenge and share-code operations.

### Window

Provides workspace visibility reset controls.

Some tab-navigation and split-view menu entries are disabled. Use the registered keyboard shortcuts and the workspace split toolbar instead.

### Help

Provides keyboard-shortcut information and application information.

The Documentation menu entry may remain disabled in the application interface; this Markdown guide is the current documentation reference.

### Workspace

Controls docking, floating, collapsing and restoring registered workspace panels.

---

## 13. Workspace preferences and limitations

Application appearance preferences are persisted automatically.

The current workspace implementation does not persist all workspace layout settings across application restarts.

In particular, the following are session settings:

- Document split orientation.
- Document pane arrangement.
- Document split divider position.
- Dock panel positions.
- Floating panel arrangement.
- Dock panel divider positions.

After restarting the application, the workspace starts with its default arrangement.

Use **Workspace > Restore Default Workspace** to restore dock panels during a session.

---

## Additional help

- [GitHub Repository](https://github.com/GreyTimes/MazinStuff)
- [GitHub Issues](https://github.com/GreyTimes/MazinStuff/issues)
- [GitHub Releases](https://github.com/GreyTimes/MazinStuff/releases)
