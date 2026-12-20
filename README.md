 <div align="center">

# EasyPipe Production

![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1-62B47A?style=for-the-badge&logo=minecraft&logoColor=white)
![NeoForge](https://img.shields.io/badge/NeoForge-21.1.268-F07B3F?style=for-the-badge&logo=anvil&logoColor=white)
![Java](https://img.shields.io/badge/Java-21-E76F00?style=for-the-badge&logo=openjdk&logoColor=white)
![License](https://img.shields.io/badge/License-Apache_2.0-4C8BF5?style=for-the-badge&logo=apache&logoColor=white)

**Classic item pipes outside, proper network tools inside.**

A modern-style Minecraft mod that retains a classic appearance while introducing powerful item transportation and network management systems.

Built for **Minecraft 1.21.1 (NeoForge)** by **Julihyro Studios**.

</div>

---

## What It Does

- **Four Pipe Tiers:** Copper, Iron, Gold, and Diamond. Each tier offers faster transportation, larger item bundles, and up to five upgrade levels.
- **Standalone Storage Bus:** Place it directly onto a chest or container. It remains a slim plate and automatically extends arms on adjacent sides (except the attached face) when connected to pipes or other Storage Buses. Items pass straight through, allowing buses to be chained without additional pipe loops.
- **Portable Filter Cards:** Configure whitelist or blacklist filters, optional tag matching, and custom names directly from an Empty Filter in your hand. Insert the finished Filter Card into a Storage Bus, replace it, or retrieve it into your inventory. Filters scan every inventory slot, ensuring that junk in slot 0 does not block valid items behind it.
- **Independent Redstone Control:** Each Storage Bus has its own Redstone mode (`ALWAYS`, `HIGH`, `LOW`, or `PULSE`), without interfering with surrounding pipes.
- **Smart Routing & Deadlock Protection:** Items are distributed across valid destinations. Networks pause when destinations become full and freeze when a deadlock is detected, such as an infinite loop or a network with nowhere to send items. Once the issue is resolved, the network automatically resumes.
- **Full Refunds:** Breaking a pipe or Storage Bus drops all installed upgrades and Filter Cards.

## Screenshots
## Product Showcase

<div align="center">

### Network Control Center

**Visualize, inspect, and control your entire item transportation network.**

<a href="https://raw.githubusercontent.com/JuliHyro-Studios/easypipe-production-core/main/docs/images/previewui.png">
  <img src="https://raw.githubusercontent.com/JuliHyro-Studios/easypipe-production-core/main/docs/images/previewui.png" width="100%" alt="EasyPipe Network Control Center">
</a>

*An interactive 3D interface for network visualization, configuration, and diagnostics.*

</div>

---

### Network in Action

<div align="center">

<a href="https://raw.githubusercontent.com/JuliHyro-Studios/easypipe-production-core/main/docs/images/exampleflow.png">
  <img src="https://raw.githubusercontent.com/JuliHyro-Studios/easypipe-production-core/main/docs/images/exampleflow.png" width="100%" alt="EasyPipe Example Pipe Network">
</a>

*An example of interconnected pipes, Storage Buses, and automated item transportation.*

</div>

---

<div align="center">

**One network. Complete visibility. Precise control.**

</div>

## Pipe Tiers

| Tier | Speed | Bundle Size | Port Interval | Batch | Max Level |
| :--- | :---: | :---: | :---: | :---: | :---: |
| Copper | `0.10` b/t | 4 | `20` ticks | 4 | Lv. 5 |
| Iron | `0.20` b/t | 16 | `14` ticks | 16 | Lv. 5 |
| Gold | `0.40` b/t | 32 | `8` ticks | 32 | Lv. 5 |
| Diamond | `0.80` b/t | 64 | `4` ticks | 64 | Lv. 5 |

## 3D Network Control Center

Press `Shift + Ctrl + Right-Click` on any pipe to open a live, three-tab interface for its network.

### Preview

- Rotate the 3D network view by dragging.
- Zoom in and out using the scroll wheel.
- Visualize pipes, Storage Buses (including their connected arms), Double Chests, and moving item bundles.
- Hover over blocks to view quick statistics.

### Configuration

- Select any pipe or Storage Bus.
- Switch between `EXPORT`, `IMPORT`, and `DISABLED` modes.
- Adjust block priority.
- Insert or eject Filter Cards.
- Cycle through Redstone modes.
- Apply or retrieve upgrades directly from your inventory.

### Diagnostics

- Detect network loops.
- Identify full-destination backpressure.
- Find orphaned exports.
- Detect empty whitelist filters.
- Identify mismatched pipe tiers.
- Click an issue to highlight the affected block in red on the 3D preview.
- View the per-network event log alongside diagnostic results.

## Controls

| Action | Keybind |
| :--- | :--- |
| Insert or swap a `Filter Card` into a Storage Bus | `Right-Click` (holding a Filter Card) |
| Upgrade a pipe or Storage Bus (`Lv. 1–5`) | `Right-Click` (holding a Storage Bus Upgrade) |
| Eject an installed `Filter Card` or cycle `EXPORT` / `IMPORT` / `DISABLED` | `Shift + Right-Click` (empty hand on Storage Bus) |
| Cycle Redstone mode (`ALWAYS` / `HIGH` / `LOW` / `PULSE`) | `Right-Click` (empty hand on Storage Bus) |
| Inspect a pipe or Storage Bus | `Ctrl + Right-Click` |
| Open the 3D Network Control Center | `Shift + Ctrl + Right-Click` |

*All keybinds can be customized through Minecraft's standard Controls menu.*

## Building & Addon API

The project separates its public API (`easypipeproductcore-api`) and shared core logic (`shared-platform`) from Minecraft and NeoForge-specific implementations.

This architecture allows addon mods to integrate custom functionality, including:

- Custom container adapters.
- Custom item distribution policies.
- 3D network preview extensions and hooks.

### Build the API and Shared Core

```bash
./gradlew :easypipeproductcore-api:jar :shared-platform:jar
```

### Launch the Minecraft 1.21.1 NeoForge Development Client

```bash
./gradlew :neoforge-platform:runClient
```

## License

This project is licensed under the [Apache License 2.0](LICENSE).

---

<div align="center">

**Made with care by Julihyro Studios.**

</div>