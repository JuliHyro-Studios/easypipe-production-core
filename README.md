# EasyPipe Production Core

**Author:** Julihyro Studios  
**Mod ID:** `easypipeproductcore`  
**Package:** `org.julihyrostudio.easypipe.production`  
**Target:** Minecraft `1.21.1` · NeoForge `21.1.268` · Java `21`

Streamline your item logistics with Copper, Iron, Gold, and Diamond pipes plus directional Storage Buses. Auto-connect to containers, toggle Export, Import, and Disabled modes right on each face, balance items evenly across multiple destinations, and keep items safely moving even when chests fill up.

## Module Architecture

- `easypipeproductcore-api/` — Pure Java external API (`maven-publish`) for addon mods (`ItemContainerPort`, `ContainerPortAdapter`, `PipeAttributes`, `PortAttributes`, `DistributionPolicy`, `EasyPipeApi`).
- `shared-platform/` — Pure Java core engine (zero `net.minecraft.*`, zero loader APIs): `PipeNetwork`, `PipeNetworkManager`, `DistributionPlanner`, `EvenSplitPolicy`, `PipeHitboxResolver` (sub-hitbox ray-AABB), `ContainerPortResolver`, `TransitBundle`, and `ChunkTicketPort`.
- `minecraft-shared/1.21.1/` — Vanilla Minecraft `1.21.1` adapter compiled with NeoForm only (zero modloader APIs): `Mc1211Converters`, `VanillaContainerAdapter`, `VanillaChunkTicketAdapter`, `Mc1211WorldPort`, and `Mc1211ShapeHelper`.
- `neoforge-platform/` — NeoForge `1.21.1` loader module (`ModDevGradle`): blocks, items, `PipeBlockEntity`, `CustomPacketPayload` sync, client renderer, recipes, textures, and multipart blockstates.

## Build & Test (Linux Mint)

Ensure JDK 21 is installed and on `PATH` (or `JAVA_HOME`).

```bash
chmod +x ./gradlew
./gradlew :easypipeproductcore-api:publishToMavenLocal
./gradlew :shared-platform:test
./gradlew :neoforge-platform:build
```

The built NeoForge mod JAR is output to `neoforge-platform/build/libs/`.

## External API Dependency

Other mods can depend on the published API library without touching internal classes:

```groovy
repositories {
    mavenLocal()
}

dependencies {
    compileOnly "org.julihyrostudio.easypipe.production:easypipeproductcore-api:0.1.0"
}
```
