package com.greytimes.mazinstuff.view.shell;

import javafx.event.EventHandler;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.input.KeyCharacterCombination;

import java.util.Locale;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Central registry for application-level commands and keyboard shortcuts.
 *
 * A command owns one operation and one enabled-state predicate. Toolbar
 * buttons, menu items and keyboard shortcuts delegate to that same command,
 * so the command implementation is not duplicated by individual views.
 *
 * The SHORTCUT_DOWN modifier maps to Ctrl on Windows/Linux and Command on
 * macOS. The documentation labels use Ctrl to match the application's
 * documented desktop shortcuts.
 */
public final class MazeApplicationCommandManager {

    public enum CommandId {
        NEW_MAZE,
        OPEN_MAZE,
        SAVE,
        SAVE_AS,
        CLOSE_CURRENT_TAB,
        NEXT_DOCUMENT,
        PREVIOUS_DOCUMENT,
        ZOOM_IN,
        ZOOM_OUT,
        RESET_ZOOM,
        FULLSCREEN,
        GENERATE,
        PAUSE_GENERATION,
        RESUME_GENERATION,
        STOP_GENERATION
    }

    /** One documented keyboard shortcut. */
    public record ShortcutDocumentation(
            CommandId commandId,
            String commandName,
            String shortcut
    ) { }

    private record Command(
            String name,
            Runnable action,
            BooleanSupplier enabled
    ) { }

    private record ShortcutBinding(
            CommandId commandId,
            KeyCombination combination,
            String displayText
    ) { }

    private final Map<CommandId, Command> commands =
            new EnumMap<>(CommandId.class);

    private final Map<KeyCombination, ShortcutBinding> shortcuts =
            new LinkedHashMap<>();

    private Scene installedScene;

    private final EventHandler<KeyEvent> keyEventHandler =
            this::handleKeyPressed;

    /**
     * Registers an application command.
     *
     * @param commandId stable identifier used by all command adapters
     * @param name readable command name
     * @param action operation to execute
     * @param enabled dynamic predicate indicating whether execution is valid
     */
    public void register(
            CommandId commandId,
            String name,
            Runnable action,
            BooleanSupplier enabled
    ) {
        Objects.requireNonNull(commandId, "Command ID cannot be null.");
        Objects.requireNonNull(name, "Command name cannot be null.");
        Objects.requireNonNull(action, "Command action cannot be null.");
        Objects.requireNonNull(enabled, "Command enabled predicate cannot be null.");

        if (name.isBlank()) {
            throw new IllegalArgumentException("Command name cannot be blank.");
        }

        Command previous = commands.putIfAbsent(
                commandId,
                new Command(name, action, enabled)
        );

        if (previous != null) {
            throw new IllegalArgumentException(
                    "Command is already registered: " + commandId
            );
        }
    }

    /**
     * Registers a command that is always enabled.
     */
    public void register(
            CommandId commandId,
            String name,
            Runnable action
    ) {
        register(commandId, name, action, () -> true);
    }

    /**
     * Connects a JavaFX button or toggle button to a registered command.
     * The control becomes a thin view adapter; it contains no operation logic.
     */
    public void bindButton(CommandId commandId, ButtonBase button) {
        Objects.requireNonNull(button, "Button cannot be null.");
        requireCommand(commandId);
        button.setOnAction(event -> execute(commandId));
    }

    /**
     * Connects a JavaFX menu item to a registered command.
     *
     * Menu items can also be created with {@link #createMenuItem(CommandId)}.
     */
    public void bindMenuItem(CommandId commandId, MenuItem menuItem) {
        Objects.requireNonNull(menuItem, "Menu item cannot be null.");
        requireCommand(commandId);

        // All menu actions delegate to the centralized command.
        menuItem.setOnAction(event -> execute(commandId));

        // Avoid duplicate execution through JavaFX menu accelerators.
        menuItem.setAccelerator(null);

        /*
         * Preserve existing disable bindings established by MazeFileMenuBuilder.
         * JavaFX does not allow setDisable() while disableProperty() is bound.
         */
        if (!menuItem.disableProperty().isBound()) {

            menuItem.setDisable(!isEnabled(commandId));

            menuItem.setOnMenuValidation(event -> {

                if (!menuItem.disableProperty().isBound()) {
                    menuItem.setDisable(!isEnabled(commandId));
                }
            });
        }
    }

    /**
     * Binds recognized menu items to their registered application commands.
     * Unknown actions, such as Open Recent, Close All and Exit, remain unchanged.
     */
    public void bindMenuBar(MenuBar menuBar) {
        Objects.requireNonNull(menuBar, "Menu bar cannot be null.");

        for (Menu menu : menuBar.getMenus()) {
            bindMenu(menu);
        }
    }

    private void bindMenu(Menu menu) {
        for (MenuItem item : menu.getItems()) {

            if (item instanceof Menu nestedMenu) {
                bindMenu(nestedMenu);
                continue;
            }

            CommandId commandId = commandIdForMenuText(item.getText());

            if (commandId != null && commands.containsKey(commandId)) {
                bindMenuItem(commandId, item);
            }
        }
    }

    private CommandId commandIdForMenuText(String text) {
        if (text == null) {
            return null;
        }

        String normalized = text
                .replace("&", "")
                .replace("_", "")
                .replace("…", "")
                .replace("...", "")
                .trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ");

        return switch (normalized) {
            case "new", "new maze", "new document" ->
                    CommandId.NEW_MAZE;

            case "open", "open file", "open maze",
                 "load", "load file", "load maze", "load labyrinth" ->
                    CommandId.OPEN_MAZE;

            case "save", "save maze", "save document", "save current document" ->
                    CommandId.SAVE;

            case "save as", "save maze as", "save current as",
                 "save document as", "save current document as" ->
                    CommandId.SAVE_AS;

            case "close", "close tab", "close document",
                 "close current tab", "close current document",
                 "close current maze", "close active tab", "close active document" ->
                    CommandId.CLOSE_CURRENT_TAB;

            case "next document", "next tab" ->
                    CommandId.NEXT_DOCUMENT;

            case "previous document", "previous tab" ->
                    CommandId.PREVIOUS_DOCUMENT;

            case "zoom in", "zoom in (+)" ->
                    CommandId.ZOOM_IN;

            case "zoom out", "zoom out (-)" ->
                    CommandId.ZOOM_OUT;

            case "fit", "fit to view", "fit to window",
                 "reset zoom", "reset zoom and pan" ->
                    CommandId.RESET_ZOOM;

            case "fullscreen", "full screen", "toggle fullscreen" ->
                    CommandId.FULLSCREEN;

            case "generate", "generate maze", "generate labyrinth" ->
                    CommandId.GENERATE;

            case "pause", "pause generation" ->
                    CommandId.PAUSE_GENERATION;

            case "resume", "resume generation" ->
                    CommandId.RESUME_GENERATION;

            case "stop", "stop generation" ->
                    CommandId.STOP_GENERATION;

            default -> null;
        };
    }

    /**
     * Creates a menu item wired to the registered command.
     *
     * Accelerators are intentionally handled by this manager's Scene filter
     * so a shortcut cannot fire twice through both an accelerator and a filter.
     */
    public MenuItem createMenuItem(CommandId commandId) {
        Command command = requireCommand(commandId);
        MenuItem menuItem = new MenuItem(command.name());
        bindMenuItem(commandId, menuItem);
        return menuItem;
    }

    /**
     * Executes the registered command when its enabled predicate permits it.
     *
     * @return true when the command was executed, false when it was disabled
     */
    public boolean execute(CommandId commandId) {
        Command command = requireCommand(commandId);
        if (!command.enabled().getAsBoolean()) {
            return false;
        }
        command.action().run();
        return true;
    }

    public boolean isEnabled(CommandId commandId) {
        return requireCommand(commandId).enabled().getAsBoolean();
    }

    public String getCommandName(CommandId commandId) {
        return requireCommand(commandId).name();
    }

    /**
     * Registers the initial shortcut set requested for the workspace redesign.
     * Additional physical-key aliases are included for plus/minus on common
     * keyboard layouts and numeric keypads.
     */
    public void registerDefaultShortcuts() {
        addShortcut(
                CommandId.NEW_MAZE,
                "Ctrl+N",
                new KeyCodeCombination(
                        KeyCode.N,
                        KeyCombination.CONTROL_DOWN
                )
        );
        addShortcut(
                CommandId.OPEN_MAZE,
                "Ctrl+O",
                new KeyCodeCombination(
                        KeyCode.O,
                        KeyCombination.CONTROL_DOWN
                )
        );
        addShortcut(
                CommandId.SAVE,
                "Ctrl+S",
                new KeyCodeCombination(
                        KeyCode.S,
                        KeyCombination.CONTROL_DOWN
                )
        );
        addShortcut(
                CommandId.SAVE_AS,
                "Ctrl+Shift+S",
                new KeyCodeCombination(
                        KeyCode.S,
                        KeyCombination.CONTROL_DOWN,
                        KeyCombination.SHIFT_DOWN
                )
        );
        addShortcut(
                CommandId.CLOSE_CURRENT_TAB,
                "Ctrl+W",
                new KeyCodeCombination(
                        KeyCode.W,
                        KeyCombination.CONTROL_DOWN
                )
        );

        addShortcut(
                CommandId.NEXT_DOCUMENT,
                "Ctrl+Tab",
                new KeyCodeCombination(
                        KeyCode.TAB,
                        KeyCombination.CONTROL_DOWN
                )
        );
        addShortcut(
                CommandId.PREVIOUS_DOCUMENT,
                "Ctrl+Shift+Tab",
                new KeyCodeCombination(
                        KeyCode.TAB,
                        KeyCombination.CONTROL_DOWN,
                        KeyCombination.SHIFT_DOWN
                )
        );

        // Preserve the alternate tab-navigation combinations supported before
        // central command registration.
        addShortcut(
                CommandId.NEXT_DOCUMENT,
                "Ctrl+PageDown",
                new KeyCodeCombination(
                        KeyCode.PAGE_DOWN,
                        KeyCombination.CONTROL_DOWN
                )
        );
        addShortcut(
                CommandId.PREVIOUS_DOCUMENT,
                "Ctrl+PageUp",
                new KeyCodeCombination(
                        KeyCode.PAGE_UP,
                        KeyCombination.CONTROL_DOWN
                )
        );

        addShortcut(
                CommandId.ZOOM_IN,
                "Ctrl+Plus",
                new KeyCodeCombination(
                        KeyCode.PLUS,
                        KeyCombination.CONTROL_DOWN
                )
        );
        addShortcut(
                CommandId.ZOOM_IN,
                "Ctrl+Plus (Shift+=)",
                new KeyCodeCombination(
                        KeyCode.EQUALS,
                        KeyCombination.CONTROL_DOWN,
                        KeyCombination.SHIFT_DOWN
                )
        );
        addShortcut(
                CommandId.ZOOM_IN,
                "Ctrl+Shift+Plus",
                new KeyCodeCombination(
                        KeyCode.PLUS,
                        KeyCombination.CONTROL_DOWN,
                        KeyCombination.SHIFT_DOWN
                )
        );
        // Character combinations are resolved against the active keyboard layout.
        // SHIFT_ANY is required because '+' is commonly produced using Shift+=.
        addShortcut(
                CommandId.ZOOM_IN,
                "Ctrl+Plus",
                new KeyCharacterCombination(
                        "+",
                        KeyCombination.CONTROL_DOWN,
                        KeyCombination.SHIFT_ANY
                )
        );

        addShortcut(
                CommandId.ZOOM_OUT,
                "Ctrl+Minus",
                new KeyCharacterCombination(
                        "-",
                        KeyCombination.CONTROL_DOWN,
                        KeyCombination.SHIFT_ANY
                )
        );
        addShortcut(
                CommandId.RESET_ZOOM,
                "Ctrl+0",
                new KeyCodeCombination(
                        KeyCode.DIGIT0,
                        KeyCombination.CONTROL_DOWN
                )
        );
        addShortcut(
                CommandId.RESET_ZOOM,
                "Ctrl+Numpad 0",
                new KeyCodeCombination(
                        KeyCode.NUMPAD0,
                        KeyCombination.CONTROL_DOWN
                )
        );
        addShortcut(
                CommandId.FULLSCREEN,
                "F11",
                new KeyCodeCombination(KeyCode.F11)
        );
    }

    /**
     * Installs one Scene-level key filter for all registered shortcuts.
     * Re-installing on another Scene detaches the previous filter first.
     */
    public void install(Scene scene) {
        Objects.requireNonNull(scene, "Scene cannot be null.");
        if (installedScene == scene) {
            return;
        }
        uninstall();
        installedScene = scene;
        installedScene.addEventFilter(
                KeyEvent.KEY_PRESSED,
                keyEventHandler
        );
    }

    /** Removes the keyboard filter from its current Scene. */
    public void uninstall() {
        if (installedScene != null) {
            installedScene.removeEventFilter(
                    KeyEvent.KEY_PRESSED,
                    keyEventHandler
            );
            installedScene = null;
        }
    }

    /**
     * Returns the documented shortcuts in registration order.
     */
    public List<ShortcutDocumentation> getShortcutDocumentation() {
        List<ShortcutDocumentation> result = new ArrayList<>();
        for (ShortcutBinding binding : shortcuts.values()) {
            Command command = requireCommand(binding.commandId());
            result.add(
                    new ShortcutDocumentation(
                            binding.commandId(),
                            command.name(),
                            binding.displayText()
                    )
            );
        }
        return List.copyOf(result);
    }

    /**
     * Registers another shortcut for an existing command.
     * Throws an exception if the key combination is already registered.
     */
    public void registerShortcut(
            CommandId commandId,
            String displayText,
            KeyCombination combination
    ) {
        addShortcut(commandId, displayText, combination);
    }

    private void addShortcut(
            CommandId commandId,
            String displayText,
            KeyCombination combination
    ) {
        requireCommand(commandId);
        Objects.requireNonNull(combination, "Key combination cannot be null.");

        ShortcutBinding binding = new ShortcutBinding(
                commandId,
                combination,
                Objects.requireNonNull(displayText, "Shortcut label cannot be null.")
        );

        ShortcutBinding previous = shortcuts.putIfAbsent(
                combination,
                binding
        );

        if (previous != null) {
            throw new IllegalArgumentException(
                    "Shortcut conflict: " + displayText
                            + " is already assigned to "
                            + previous.commandId()
            );
        }
    }

    private void handleKeyPressed(KeyEvent event) {
        for (ShortcutBinding binding : shortcuts.values()) {
            if (!binding.combination().match(event)) {
                continue;
            }

            // Consume matched shortcuts even when disabled. This prevents a
            // browser/OS default action from running when the app has no
            // eligible active document for the requested command.
            execute(binding.commandId());
            event.consume();
            return;
        }
    }

    private Command requireCommand(CommandId commandId) {
        Objects.requireNonNull(commandId, "Command ID cannot be null.");
        Command command = commands.get(commandId);
        if (command == null) {
            throw new IllegalStateException(
                    "Command has not been registered: " + commandId
            );
        }
        return command;
    }
}