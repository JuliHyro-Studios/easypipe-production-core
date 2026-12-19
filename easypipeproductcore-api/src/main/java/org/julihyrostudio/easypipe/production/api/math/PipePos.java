package org.julihyrostudio.easypipe.production.api.math;

public record PipePos(int x, int y, int z) {
    public PipePos offset(PipeDir dir) {
        return new PipePos(x + dir.dx(), y + dir.dy(), z + dir.dz());
    }

    public PipePos offset(PipeDir dir, int distance) {
        return new PipePos(x + dir.dx() * distance, y + dir.dy() * distance, z + dir.dz() * distance);
    }

    public int chunkX() {
        return x >> 4;
    }

    public int chunkZ() {
        return z >> 4;
    }

    public long chunkKey() {
        return (((long) chunkX()) << 32) ^ (chunkZ() & 0xffffffffL);
    }

    public static PipePos ofChunk(int chunkX, int chunkZ) {
        return new PipePos(chunkX << 4, 0, chunkZ << 4);
    }
}
