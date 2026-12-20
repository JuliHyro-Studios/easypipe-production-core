# Architecture Overview

EasyPipe Production is split into **4 Gradle modules** with strict dependency boundaries:

| Module | Dependencies | Responsibility |
| :--- | :--- | :--- |
| `easypipeproductcore-api` | Pure Java 21 only (no MC, no loader) | Public API contracts (`EasyPipeApi`, ports, policies, preview data) |
| `shared-platform` | `easypipeproductcore-api` (pure Java 21) | Core network simulation, BFS routing, deadlock detector, diagnostics, ring-buffer logs |
| `minecraft-shared/1.21.1` | `shared-platform` + MC 1.21.1 (no loader) | Converters, cached VoxelShapes, `Mc1211WorldPort`, `VanillaContainerAdapter` |
| `neoforge-platform` | `minecraft-shared/1.21.1` + NeoForge `21.1.268` | Blocks, BlockEntities, Data Components, networking, 3D GUI & client hooks |

## Entry points for addon mods

All core registration goes through `org.julihyrostudio.easypipe.production.api.EasyPipeApi`:

- `EasyPipeApi.registerContainerAdapter(ContainerPortAdapter)`
- `EasyPipeApi.registerDistributionPolicy(DistributionPolicy)`
- `EasyPipeApi.registerPreviewProvider(NetworkPreviewProvider)`

On the client side (NeoForge), external mods can also reuse the 3D preview screen via:

- `org.julihyrostudio.easypipe.production.neoforge.client.EasyPipeClientPreviewApi`

## Building locally

```bash
# Build pure-Java API and shared core jars
./gradlew :easypipeproductcore-api:jar :shared-platform:jar

# Launch the Minecraft 1.21.1 NeoForge dev client
./gradlew :neoforge-platform:runClient
```

## Public API rule

If you only need to register a `ContainerPortAdapter`, `DistributionPolicy`, or `NetworkPreviewProvider` without touching loader APIs, depend solely on **`easypipeproductcore-api`**.
