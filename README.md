<p align="center">
  <img src="MazinLogo.jpg" alt="MazinStuff Logo" width="600">
</p>

<h3 align="center">A Customizable Maze Generator, Solver & Explorer</h3>

<p align="center">
  Generate, visualize, solve and explore mazes with different geometries, algorithms and visual styles.
</p>

# Overview

**A customizable JavaFX desktop application for generating, solving and exploring mazes.**

MazinStuff supports multiple maze geometries, procedural generation algorithms, pathfinding, interactive gameplay and visual customization. Its redesigned desktop interface adds a multi-document workspace with tabs, split views and dockable tool panels.

[Repository](https://github.com/GreyTimes/MazinStuff) ·
[Releases](https://github.com/GreyTimes/MazinStuff/releases) ·
[Issues](https://github.com/GreyTimes/MazinStuff/issues)

## Features

### Maze generation

Choose between four maze topologies:

- **Rectangular** — traditional grid-based mazes.
- **Circular** — ring-based mazes arranged around a center.
- **Hexagonal** — mazes built from six-sided cells.
- **Triangular** — mazes built from triangular cells.

Five generation algorithms are available:

- Recursive Backtracker (DFS)
- Randomized Prim's
- Randomized Kruskal's
- Aldous-Broder
- Wilson's

Generation settings include dimensions, animation speed, complexity, entrance/exit configuration and a reproducible seed.

### Solving and gameplay

Three pathfinding algorithms are provided:

- Breadth-First Search (BFS)
- Depth-First Search (DFS)
- Dijkstra's Algorithm

Additional capabilities include:

- Visual solution-path rendering.
- Playable mazes with keyboard movement.
- Fog of War and adjustable visibility radius.
- Player progress and maze statistics.
- Custom entrance and exit selection.

### Multi-document workspace

The redesigned interface supports working with several mazes in one application window.

- Open multiple maze documents in separate tabs.
- Switch between documents without losing their individual settings.
- Keep generation, solver, solution and player state associated with the relevant document.
- Close documents individually with unsaved-change confirmation.
- Open an already-open `.maze` file without creating a duplicate document.

### Split workspace

Display two maze documents simultaneously.

- Split the workspace to the right or down.
- Use independent tabs in each pane.
- Move a document between panes.
- Resize the split divider.
- Close a pane while preserving its documents.

### Dockable panels

The workspace includes dockable tool and statistics panels.

- Dock panels to the left, right, top or bottom.
- Float panels in independent windows.
- Collapse and expand panels.
- Move panels using the docking interface.
- Restore the default dock layout.

### Appearance customization

Customize the application's appearance and the maze rendering independently.

- Light and Dark application appearance.
- Maze theme presets and custom colors.
- Wall thickness and corner styles.
- Solid, dashed and dotted wall rendering.
- Customization of the maze background, walls, player, solution and openings.

Application theme preferences are saved automatically.

**Workspace layout limitation:** dock positions, floating-panel arrangements and document split layouts are currently session settings. They are not restored automatically after restarting the application.

### Maze files and tools

- Save and load `.maze` files.
- Export maze images as PNG and JPG.
- Reproduce mazes using generation seeds.
- Copy and share maze configurations.
- Access the Daily Maze Challenge.
- Inspect maze statistics.
- Compare generation and solving performance using the benchmarking tools.

---

## Application interface

The redesigned interface is organized into five main areas:

| Area | Purpose |
|---|---|
| Menu bar | File management, editing, view controls, maze operations, tools and workspace commands. |
| Main toolbar | Frequently used document, generation and zoom commands. |
| Tool sidebar | Generation, editing, solving, gameplay, appearance and tool controls. |
| Central workspace | Document tabs, maze canvases and optional split panes. |
| Status bar | Application and workspace status. |

The sidebar is organized into the following sections:

- **Maze Generation** — algorithm, speed, complexity, seed and generation.
- **Maze Editor** — topology, dimensions and entrance/exit settings.
- **Solver** — solver selection and solution visibility.
- **Play Mode** — player controls and Fog of War.
- **Appearance** — theme and customization controls.
- **Tools** — file operations, export, benchmarking, Daily Challenge and share codes.

Statistics are available through a separate dockable panel.

See the [User Guide](docs/USER_GUIDE.md) for detailed instructions.

## Screenshots

Screenshots of the redesigned interface should be captured from the current application build and committed under `docs/screenshots/`.

The screenshot capture checklist is documented in [docs/SCREENSHOTS.md](docs/SCREENSHOTS.md).

Only screenshots of the actual application should be used. The previous interface and illustrative mockups should not be presented as the redesigned workspace.

---

## Getting started

### Windows installer

For end users, use the Windows installer attached to a published GitHub release:

1. Open [MazinStuff Releases](https://github.com/GreyTimes/MazinStuff/releases).
2. Select the release you intend to install.
3. Download its Windows installer, if one is attached.
4. Run the downloaded installer and follow its instructions.
5. Launch MazinStuff from the installed application shortcut.

Installer filenames and availability depend on the published release. Check its release notes and attached assets rather than relying on an old installer filename.

A self-contained Windows distribution is intended to provide its own Java runtime. A separate JDK is required when running the application from source.

**Important:** use a release that explicitly includes the redesigned workspace. An older installer may not contain the multi-document interface.

### Requirements for development

- JDK 25.
- Git.
- Internet access for the initial Gradle dependency download.
- The Gradle Wrapper included in the repository.

No separate Gradle installation is required.

### Clone the repository

```bash
git clone https://github.com/GreyTimes/MazinStuff.git
cd MazinStuff
```

### Run the application

**Windows PowerShell:**

```powershell
.\gradlew.bat run
```

**Linux / macOS:**

```bash
./gradlew run
```

### Run the tests

**Windows PowerShell:**

```powershell
.\gradlew.bat clean test
```

**Linux / macOS:**

```bash
./gradlew clean test
```

### Build the project

**Windows PowerShell:**

```powershell
.\gradlew.bat build
```

**Linux / macOS:**

```bash
./gradlew build
```

The Gradle Wrapper downloads and uses the Gradle version configured by the project.

### Windows installer development

End-user installation and developer builds are separate processes.

The official Windows installer should be distributed through GitHub Releases. Before generating a new installer locally, verify the current `build.gradle`, `packaging/` configuration and Windows packaging prerequisites. Older installer instructions targeting Java 21 should not be reused without checking them against the current Java 25 build.

---

## Technology stack

| Technology | Purpose |
|---|---|
| Java 25 | Application logic and maze algorithms. |
| JavaFX | Desktop interface and rendering. |
| Gradle Wrapper | Build automation and dependency management. |
| Gson | Maze file serialization. |
| Java Preferences API | Persistent application appearance preferences. |
| jpackage | Standalone application packaging where configured. |

## Project structure

```text
MazinStuff/
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   └── com/greytimes/mazinstuff/
│   │   │       ├── app/
│   │   │       ├── controller/
│   │   │       ├── document/
│   │   │       ├── gameplay/
│   │   │       ├── generator/
│   │   │       ├── model/
│   │   │       ├── solver/
│   │   │       ├── view/
│   │   │       └── workspace/
│   │   └── resources/
│   └── test/
├── docs/
│   ├── USER_GUIDE.md
│   ├── SCREENSHOTS.md
│   └── screenshots/
├── packaging/
├── gradle/
├── build.gradle
├── settings.gradle
├── gradlew
└── gradlew.bat
```

The project separates maze generation, solving, gameplay, document state, workspace management and JavaFX presentation.

## Releases

Published versions and their installation files are available from:

[GitHub Releases](https://github.com/GreyTimes/MazinStuff/releases)

Release numbers and release notes should be updated when a new version is actually published. The redesigned workspace should not be assigned an unreleased version number in this README.

## Contributing

Contributions, bug reports and feature suggestions are welcome.

1. Check the existing [issue tracker](https://github.com/GreyTimes/MazinStuff/issues).
2. Create a feature branch for your changes.
3. Follow the existing project structure and coding conventions.
4. Run the automated tests before submitting a pull request.
5. Describe the changes and relevant testing in the pull request.

## License

MazinStuff is distributed under the MIT License.

See [`LICENCE`](LICENCE) for the full license text.

---

<p align="center">
  Made with Java and JavaFX by <a href="https://github.com/GreyTimes">GreyTimes</a>.
</p>
