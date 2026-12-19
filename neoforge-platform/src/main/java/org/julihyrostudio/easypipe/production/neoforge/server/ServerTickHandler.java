package org.julihyrostudio.easypipe.production.neoforge.server;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.julihyrostudio.easypipe.production.mc1211.Mc1211WorldPort;
import org.julihyrostudio.easypipe.production.neoforge.EasyPipeNeoForge;
import org.julihyrostudio.easypipe.production.neoforge.network.ModNetwork;

public final class ServerTickHandler {
    private ServerTickHandler() {
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        for (ServerLevel level : server.getAllLevels()) {
            String worldKey = level.dimension().location().toString();
            Mc1211WorldPort worldPort = new Mc1211WorldPort(level);
            EasyPipeNeoForge.NETWORK_MANAGER.tickWorld(
                    worldKey,
                    worldPort,
                    syncEvent -> ModNetwork.broadcast(level, syncEvent)
            );
        }
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            String worldKey = level.dimension().location().toString();
            EasyPipeNeoForge.NETWORK_MANAGER.clearWorld(worldKey, new Mc1211WorldPort(level));
        }
    }
}
