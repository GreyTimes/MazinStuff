package com.greytimes.mazinstuff.gameplay;

import com.greytimes.mazinstuff.model.grid.Cell;
import com.greytimes.mazinstuff.model.grid.MazeGrid;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Manages player position, step tracking, and fog-of-war discovery.
 *
 * Optimizations:
 * - Reuses an indexed BFS workspace for fog discovery.
 * - Uses primitive arrays instead of HashSet and CellNode allocations.
 * - Caches cell-to-index mappings for the current maze.
 * - Avoids rebuilding discovery structures on every player move.
 */
public class Player {
    private static final Logger LOGGER = Logger.getLogger(Player.class.getName());
    private Cell currentCell;
    private int steps;

    
    // REUSABLE FOG-OF-WAR WORKSPACE
    

    private MazeGrid discoveryGrid;
    private List<Cell> discoveryCells;
    private Map<Cell, Integer> discoveryIndexes;
    private Cell cachedFirstCell;
    private Cell cachedLastCell;
    private int[] discoveryVisitMarks;
    private int[] discoveryDistances;
    private int[] discoveryQueue;
    private int discoveryVisitToken;

    
    // CONSTRUCTOR
    

    public Player() {
        reset();
    }

    
    // RESET
    

    public void reset() {
        currentCell = null;
        steps = 0;
    }

    
    // GETTERS
    

    public Cell getCurrentCell() {
        return currentCell;
    }

    public int getSteps() {
        return steps;
    }

    
    // SPAWN
    

    public void spawn(MazeGrid grid) {
        if (grid == null) {
            LOGGER.warning("Attempted to spawn player on a null grid.");
            
            return;
        }
        
        try {
            Cell entrance = grid.getEntranceCell();
            if (entrance != null) {
                currentCell = entrance;
                steps = 0;

                return;
            }

            // Fallback when no entrance has been configured.

            List<Cell> allCells = grid.getAllCells();

            if (allCells != null && !allCells.isEmpty()) {
                currentCell = allCells.get(0);
                steps = 0;
            } else {
                LOGGER.warning("Grid contains no cells to spawn player.");
            }

        } catch (RuntimeException ex) {
            LOGGER.log(Level.SEVERE, "Error spawning player.", ex);
        }
    }
    
    // MOVEMENT
    
    public boolean moveToCell(Cell target) {
        if (target == null || currentCell == null) {
            return false;
        }

        try {
            if (currentCell.isPassageOpenTo(target)) {
                currentCell = target;
                steps++;

                return true;
            }

        } catch (RuntimeException ex) {
            LOGGER.log(Level.WARNING, "Error moving player to target cell.", ex);
        }

        return false;
    }
    
    // FOG OF WAR DISCOVERY
    
    public void updateDiscovery(MazeGrid grid, boolean fogActive, int radius) {
        // NO FOG OR NO CURRENT PLAYER POSITION

        if (grid == null) {
            return;
        }

        if (!fogActive || currentCell == null) {
            for (Cell cell : grid.getAllCells()) {
                if (cell != null) {
                    cell.discovered = true;
                }
            }

            return;
        }
        try {
            
            // PREPARE REUSABLE BFS WORKSPACE

            if (!ensureDiscoveryWorkspace(grid)) {
                return;
            }

            Integer startIndexObject = discoveryIndexes.get(currentCell);

            if (startIndexObject == null) {
                LOGGER.warning("Current player cell does not belong to the supplied maze grid.");
                currentCell.discovered = true;

                return;
            }

            int startIndex = startIndexObject;
            
            // START A NEW SEARCH GENERATION

            if (discoveryVisitToken == Integer.MAX_VALUE) {
                Arrays.fill(discoveryVisitMarks, 0);
                discoveryVisitToken = 1;
            } else {
                discoveryVisitToken++;
            }

            int token = discoveryVisitToken;
            int head = 0;
            int tail = 0;

            discoveryQueue[tail++] = startIndex;
            discoveryVisitMarks[startIndex] = token;
            discoveryDistances[startIndex] = 0;
            currentCell.discovered = true;
            
            // BREADTH-FIRST DISCOVERY

            while (head < tail) {
                int currentIndex = discoveryQueue[head++];
                Cell current = discoveryCells.get(currentIndex);
                int distance = discoveryDistances[currentIndex];

                if (distance >= radius) {
                    continue;
                }

                Map<Cell, Boolean> neighbors = current.getNeighbors();

                if (neighbors == null) {
                    continue;
                }

                for (Map.Entry<Cell, Boolean> edge : neighbors.entrySet()) {
                    // Only traverse open passages.

                    if (!Boolean.TRUE.equals(edge.getValue())) {
                        continue;
                    }

                    Cell neighbor = edge.getKey();

                    if (neighbor == null) {
                        continue;
                    }

                    Integer neighborIndexObject = discoveryIndexes.get(neighbor);

                    if (neighborIndexObject == null) {
                        continue;
                    }

                    int neighborIndex = neighborIndexObject;

                    // Ignore cells already visited during this BFS.

                    if (discoveryVisitMarks[neighborIndex] == token) {
                        continue;
                    }

                    discoveryVisitMarks[neighborIndex] = token;
                    discoveryDistances[neighborIndex] = distance + 1;
                    neighbor.discovered = true;
                    discoveryQueue[tail++] = neighborIndex;
                }
            }

        } catch (RuntimeException ex) {
            LOGGER.log(Level.SEVERE, "Error updating player fog discovery.", ex);
        }
    }
    
    // DISCOVERY WORKSPACE INITIALIZATION

    /**
     * Builds or reuses the cell-index mapping and primitive BFS arrays.
     * The workspace is reused while the same grid and its cell instances
     * remain unchanged.
     */
    private boolean ensureDiscoveryWorkspace(MazeGrid grid) {
        List<Cell> cells = grid.getAllCells();

        if (cells == null || cells.isEmpty()) {
            return false;
        }

        int cellCount = cells.size();
        Cell firstCell = cells.get(0);
        Cell lastCell = cells.get(cellCount - 1);

        boolean rebuild =
                discoveryGrid != grid
                        || discoveryIndexes == null
                        || discoveryVisitMarks == null
                        || discoveryVisitMarks.length != cellCount
                        || cachedFirstCell != firstCell
                        || cachedLastCell != lastCell;

        if (!rebuild) {
            return true;
        }

        // BUILD IDENTITY INDEX

        Map<Cell, Integer> indexes = new IdentityHashMap<>(cellCount);

        for (int i = 0; i < cellCount; i++) {
            Cell cell = cells.get(i);
            if (cell == null) {
                continue;
            }

            indexes.put(cell, i);
        }

        // ALLOCATE REUSABLE ARRAYS

        discoveryVisitMarks = new int[cellCount];
        discoveryDistances = new int[cellCount];
        discoveryQueue = new int[cellCount];

        // STORE CACHE

        discoveryGrid = grid;
        discoveryCells = cells;
        discoveryIndexes = indexes;
        cachedFirstCell = firstCell;
        cachedLastCell = lastCell;
        discoveryVisitToken = 0;

        return true;
    }
}