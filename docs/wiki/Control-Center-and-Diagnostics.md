# Control Center & Diagnostics

Press `Shift + Ctrl + Right-Click` on a pipe to open the **3-Tab 3D Network Control Center**. Everything renders procedurally without external GUI textures.

## Preview tab

- Drag to orbit and scroll to zoom a live 3D view of every pipe, Storage Bus (showing its real `FACING` plate and connected arms), connected **Double Chest**, and item bundle moving through the line.
- Hover over any block in the viewport for quick stats (tier, level, speed, bundle size, coordinates).
- Problem blocks flagged by Diagnostics are outlined in red.

## Configuration tab

- Select any pipe or Storage Bus from the left list.
- For **Storage Buses**, you can switch between `EXPORT`, `IMPORT`, and `DISABLED`, adjust **Priority** (`P-` / `P+`), plug or eject a `Filter Card`, and cycle **Redstone Mode**.
- For both pipes and Storage Buses, view installed upgrade slots, click a slot to pull 1 upgrade back, or use `+1`, `MAX`, and `TAKE ALL`. Clicking upgrades or Filter Cards directly in the bottom inventory grid applies them on the server immediately.

## Diagnostics tab

Automatically scans the network for:

- `SELF_LOOP`, `CIRCULAR_LOOP`, `FULL_SINK_BACKPRESSURE`, `ORPHAN_EXPORT`, `BROKEN_PATH`, `BOTTLENECK`
- **Weakest-link tier/level mismatches** when faster and slower pipes share the same line
- **Empty whitelist filters** and **redstone-held** Storage Buses

Click an issue to jump straight to that block highlighted in red on the 3D view. Each network also keeps a rolling 128-entry event log (with filter buttons and `Clear`).

## Automatic Deadlock Protection (`SHUTDOWN`)

When a critical `DEADLOCK` is detected, EasyPipe automatically freezes that network (`SHUTDOWN (FROZEN)`) — pausing buses and holding items safely in place instead of dropping or looping them forever.

Any topology or config edit you make afterward (placing/breaking a pipe or Storage Bus, switching modes, changing Redstone mode, or plugging/ejecting a Filter Card) automatically unfreezes the network so your fix takes effect right away.
