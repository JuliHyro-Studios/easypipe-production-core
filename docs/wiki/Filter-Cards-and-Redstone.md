# Filter Cards & Redstone

Filtering and redstone rules live directly on each **Storage Bus**, so they never interfere with nearby pipes.

## Creating a Filter Card

1. Hold an **`Empty Filter`** and use it to open the handheld filter configuration screen.
2. Give the filter a custom name, pick **`WHITELIST`** or **`BLACKLIST`**, optionally enable **Tag Matching** (`#tag` entries), and add the item IDs you want to match.
3. Confirm to turn the `Empty Filter` into a portable **`Filter Card`** backed by Minecraft 1.21.1 Data Components (no legacy NBT).

You can edit an existing `Filter Card` later by opening it in your hand again.

## Installing, swapping, and ejecting

- **Plug in / swap**: Hold a configured `Filter Card` and `Right-Click` any Storage Bus. If another card is already installed, the old card pops right back into your inventory.
- **Eject**: With an empty hand, `Shift + Right-Click` the Storage Bus.
- **From the 3D GUI**: Open the **Configuration** tab, select the Storage Bus, and click `SET FILTER`, `EJECT`, or click any `Filter Card` highlighted in green inside your inventory panel.

### Multi-slot scanning

When a Storage Bus exports from a chest, EasyPipe scans **every accessible slot** in the chest until it finds an item that matches the active filter (using `extractMatching`). Junk sitting in slot 0 will not stall filtered items sitting in later slots.

## Redstone Modes

`Right-Click` a Storage Bus with an empty hand (or press `RS MODE` inside the Control Center) to cycle through:

| Mode | Behavior |
| :--- | :--- |
| `ALWAYS` | Always active (default). |
| `HIGH` | Runs only while receiving a redstone signal. |
| `LOW` | Runs only while NOT receiving a redstone signal. |
| `PULSE` | Fires on a rising redstone edge. |
