package org.julihyrostudio.easypipe.production.api.math;

public record Box3D(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
    public boolean isValid() {
        return minX <= maxX && minY <= maxY && minZ <= maxZ;
    }

    public double intersectRay(Ray3D ray) {
        double tMin = 0.0;
        double tMax = ray.maxDistance();

        double[] orig = {ray.originX(), ray.originY(), ray.originZ()};
        double[] dir = {ray.dirX(), ray.dirY(), ray.dirZ()};
        double[] bMin = {minX, minY, minZ};
        double[] bMax = {maxX, maxY, maxZ};

        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(dir[axis]) < 1e-12) {
                if (orig[axis] < bMin[axis] || orig[axis] > bMax[axis]) {
                    return -1.0;
                }
            } else {
                double inv = 1.0 / dir[axis];
                double t1 = (bMin[axis] - orig[axis]) * inv;
                double t2 = (bMax[axis] - orig[axis]) * inv;
                if (t1 > t2) {
                    double tmp = t1;
                    t1 = t2;
                    t2 = tmp;
                }
                tMin = Math.max(tMin, t1);
                tMax = Math.min(tMax, t2);
                if (tMin > tMax) {
                    return -1.0;
                }
            }
        }
        return tMin;
    }
}
