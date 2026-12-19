package org.julihyrostudio.easypipe.production.mc1211;

import net.minecraft.server.level.ServerLevel;
import org.julihyrostudio.easypipe.production.api.port.ChunkTicketPort;

public final class VanillaChunkTicketAdapter implements ChunkTicketPort {
    private final ServerLevel serverLevel;

    public VanillaChunkTicketAdapter(ServerLevel serverLevel) {
        this.serverLevel = serverLevel;
    }

    @Override
    public void acquire(int chunkX, int chunkZ) {
        serverLevel.setChunkForced(chunkX, chunkZ, true);
    }

    @Override
    public void release(int chunkX, int chunkZ) {
        serverLevel.setChunkForced(chunkX, chunkZ, false);
    }
}
