package org.julihyrostudio.easypipe.production.api.port;

public interface ChunkTicketPort {
    void acquire(int chunkX, int chunkZ);

    void release(int chunkX, int chunkZ);
}
