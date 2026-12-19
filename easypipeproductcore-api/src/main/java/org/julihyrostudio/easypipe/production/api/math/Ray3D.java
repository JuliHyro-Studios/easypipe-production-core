package org.julihyrostudio.easypipe.production.api.math;

public record Ray3D(
        double originX,
        double originY,
        double originZ,
        double dirX,
        double dirY,
        double dirZ,
        double maxDistance
) {
    public static Ray3D fromSegment(
            double startX, double startY, double startZ,
            double endX, double endY, double endZ
    ) {
        double dx = endX - startX;
        double dy = endY - startY;
        double dz = endZ - startZ;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-12) {
            return new Ray3D(startX, startY, startZ, 0.0, 0.0, 0.0, 0.0);
        }
        return new Ray3D(startX, startY, startZ, dx / len, dy / len, dz / len, len);
    }
}
