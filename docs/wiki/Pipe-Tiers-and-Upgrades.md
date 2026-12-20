# Pipe Tiers & Upgrades

EasyPipe includes four classic pipe tiers. You can mix tiers in the same line, though slower segments can trigger a weakest-link warning in the [[Control Center & Diagnostics|Control-Center-and-Diagnostics]] screen.

## Base stats

| Tier | Speed | Bundle Size | Port Interval | Batch | Max Level |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Copper | `0.10` b/t | 4 | `20` ticks | 4 | Lv.5 |
| Iron | `0.20` b/t | 16 | `14` ticks | 16 | Lv.5 |
| Gold | `0.40` b/t | 32 | `8` ticks | 32 | Lv.5 |
| Diamond | `0.80` b/t | 64 | `4` ticks | 64 | Lv.5 |

- **Speed (`b/t`)**: how many blocks an item bundle travels per tick.
- **Bundle Size**: maximum items carried in a single in-transit bundle.
- **Port Interval**: ticks between export attempts.
- **Batch**: maximum items pulled per export attempt (also capped by the pipe's bundle size).

## Upgrading (`Lv.1` to `Lv.5`)

Hold a **Storage Bus Upgrade** and `Right-Click` a pipe or Storage Bus — or open the **Configuration** tab in the 3D Control Center and use the `+1`, `MAX`, and `TAKE ALL` buttons (or click upgrades straight in your inventory grid).

Upgrades are **always consumed from real inventory stacks**, including in Creative mode, so retrieving upgrades never duplicates items.

- Each pipe upgrade level adds `+0.10` b/t (capped at `2.0` b/t) and `+8` bundle capacity (capped at `64`).
- Breaking a pipe or Storage Bus drops **every** installed upgrade (plus any installed Filter Card and in-transit bundles).
