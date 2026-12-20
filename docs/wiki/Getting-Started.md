# Getting Started

EasyPipe keeps wiring simple: **pipes move items**, and **Storage Buses attach to containers**. Placing a bare pipe next to a chest does not create a bus automatically.

## Moving items from Chest A to Chest B

1. **Place a Storage Bus on Chest A** by clicking the chest face where you want items pulled out. Its slim plate hugs that chest face (`FACING`). By default, a new Storage Bus starts in `EXPORT` mode (pulls items out of the chest into the network).
2. **Place a Storage Bus on Chest B** the same way.
3. **Switch Chest B's Storage Bus to `IMPORT`**: with an empty hand and no Filter Card installed, press `Shift + Right-Click` on it until it reads `IMPORT`.
4. **Connect them**: run Copper, Iron, Gold, or Diamond pipes between the two Storage Buses — or place the two Storage Buses directly next to each other.

## How Storage Bus connections work

A Storage Bus is a **pass-through pipe node**:

- The plate face touching the chest (`FACING`) is reserved for that container. Pipes and other Storage Buses **cannot** connect to that face.
- The other 5 faces (back, left, right, top, bottom) automatically grow connecting arms when a pipe or another Storage Bus is placed beside them.
- Items can travel straight through a Storage Bus to reach the next pipe or Storage Bus down the line, so you can chain multiple chests cleanly.

## Quick controls

| Action | Keys |
| :--- | :--- |
| Plug or swap a `Filter Card` into a Storage Bus | `Right-Click` (holding `Filter Card`) |
| Upgrade a pipe or Storage Bus (`Lv.1..5`) | `Right-Click` (holding `Storage Bus Upgrade`) |
| Eject installed `Filter Card` (or cycle `EXPORT` / `IMPORT` / `DISABLED`) | `Shift + Right-Click` (empty hand on Storage Bus) |
| Cycle Redstone mode (`ALWAYS` / `HIGH` / `LOW` / `PULSE`) | `Right-Click` (empty hand on Storage Bus) |
| Inspect a pipe or Storage Bus | `Ctrl + Right-Click` |
| Open 3D Network Control Center | `Shift + Ctrl + Right-Click` |

All keybinds can be changed in Minecraft's normal **Controls** menu.
