# Keyboard Shortcuts

MazinStuff supports the following application-wide shortcuts. The Control
modifier is used literally on all platforms, matching the shortcuts below.

| Shortcut | Action | Availability |
|---|---|---|
| `Ctrl + N` | New Maze | Always |
| `Ctrl + O` | Open Maze | Always |
| `Ctrl + S` | Save | An active document with a generated maze |
| `Ctrl + Shift + S` | Save As | An active document with a generated maze |
| `Ctrl + W` | Close Current Tab | An active document |
| `Ctrl + Tab` | Next Document | At least two tabs in the active workspace pane |
| `Ctrl + Shift + Tab` | Previous Document | At least two tabs in the active workspace pane |
| `Ctrl + Page Down` | Next Document (alternative) | At least two tabs in the active workspace pane |
| `Ctrl + Page Up` | Previous Document (alternative) | At least two tabs in the active workspace pane |
| `Ctrl + Plus` | Zoom In | An active document with a generated maze |
| `Ctrl + Minus` | Zoom Out | An active document with a generated maze |
| `Ctrl + 0` | Reset Zoom and Pan | An active document with a generated maze |
| `F11` | Toggle Fullscreen | Always |

The plus and minus shortcuts are resolved by the active keyboard layout, so
MazinStuff does not assume that those symbols are located on the same physical
keys on every keyboard. `Ctrl + 0` also supports the numeric-keypad zero key.

Document navigation is scoped to the currently focused workspace pane. It wraps
from the last tab to the first tab and vice versa. A shortcut that is unavailable
in the current application state is consumed but does not execute an operation.