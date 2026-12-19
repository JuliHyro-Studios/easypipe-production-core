package org.julihyrostudio.easypipe.production.shared.hitbox;

import org.julihyrostudio.easypipe.production.api.math.Box3D;
import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.Ray3D;
import org.julihyrostudio.easypipe.production.api.model.FaceState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class PipeHitboxResolver {
    public static final Box3D CORE_BOX = new Box3D(5.0 / 16.0, 5.0 / 16.0, 5.0 / 16.0, 11.0 / 16.0, 11.0 / 16.0, 11.0 / 16.0);

    private static final double MIN = 5.0 / 16.0;
    private static final double MAX = 11.0 / 16.0;
    private static final double PLATE_MIN = 3.0 / 16.0;
    private static final double PLATE_MAX = 13.0 / 16.0;
    private static final double PLATE_THICK = 2.0 / 16.0;

    private PipeHitboxResolver() {
    }

    public record HitResult(PipeDir face, double distance) {
        public boolean isCore() {
            return face == null;
        }
    }

    public static Box3D armBox(PipeDir dir) {
        return switch (dir) {
            case DOWN -> new Box3D(MIN, 0.0, MIN, MAX, MIN, MAX);
            case UP -> new Box3D(MIN, MAX, MIN, MAX, 1.0, MAX);
            case NORTH -> new Box3D(MIN, MIN, 0.0, MAX, MAX, MIN);
            case SOUTH -> new Box3D(MIN, MIN, MAX, MAX, MAX, 1.0);
            case WEST -> new Box3D(0.0, MIN, MIN, MIN, MAX, MAX);
            case EAST -> new Box3D(MAX, MIN, MIN, 1.0, MAX, MAX);
        };
    }

    public static Box3D plateBox(PipeDir dir) {
        return switch (dir) {
            case DOWN -> new Box3D(PLATE_MIN, 0.0, PLATE_MIN, PLATE_MAX, PLATE_THICK, PLATE_MAX);
            case UP -> new Box3D(PLATE_MIN, 1.0 - PLATE_THICK, PLATE_MIN, PLATE_MAX, 1.0, PLATE_MAX);
            case NORTH -> new Box3D(PLATE_MIN, PLATE_MIN, 0.0, PLATE_MAX, PLATE_MAX, PLATE_THICK);
            case SOUTH -> new Box3D(PLATE_MIN, PLATE_MIN, 1.0 - PLATE_THICK, PLATE_MAX, PLATE_MAX, 1.0);
            case WEST -> new Box3D(0.0, PLATE_MIN, PLATE_MIN, PLATE_THICK, PLATE_MAX, PLATE_MAX);
            case EAST -> new Box3D(1.0 - PLATE_THICK, PLATE_MIN, PLATE_MIN, 1.0, PLATE_MAX, PLATE_MAX);
        };
    }

    public static List<Box3D> collectBoxes(Map<PipeDir, FaceState> faces) {
        List<Box3D> boxes = new ArrayList<>();
        boxes.add(CORE_BOX);
        for (PipeDir dir : PipeDir.values()) {
            FaceState state = faces.getOrDefault(dir, FaceState.NONE);
            if (state == FaceState.PIPE) {
                boxes.add(armBox(dir));
            } else if (state.isContainerBus()) {
                boxes.add(armBox(dir));
                boxes.add(plateBox(dir));
            }
        }
        return boxes;
    }

    public static HitResult raycast(Ray3D localRay, Map<PipeDir, FaceState> faces) {
        double bestDist = Double.POSITIVE_INFINITY;
        PipeDir bestFace = null;

        double coreT = CORE_BOX.intersectRay(localRay);
        if (coreT >= 0.0 && coreT < bestDist) {
            bestDist = coreT;
            bestFace = null;
        }

        for (PipeDir dir : PipeDir.values()) {
            FaceState state = faces.getOrDefault(dir, FaceState.NONE);
            if (state == FaceState.NONE) {
                continue;
            }
            double armT = armBox(dir).intersectRay(localRay);
            if (armT >= 0.0 && armT < bestDist) {
                bestDist = armT;
                bestFace = dir;
            }
            if (state.isContainerBus()) {
                double plateT = plateBox(dir).intersectRay(localRay);
                if (plateT >= 0.0 && plateT < bestDist) {
                    bestDist = plateT;
                    bestFace = dir;
                }
            }
        }

        if (bestDist == Double.POSITIVE_INFINITY) {
            return null;
        }
        return new HitResult(bestFace, bestDist);
    }
}
