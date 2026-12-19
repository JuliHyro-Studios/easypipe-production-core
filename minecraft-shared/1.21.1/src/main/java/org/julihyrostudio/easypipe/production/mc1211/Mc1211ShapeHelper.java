package org.julihyrostudio.easypipe.production.mc1211;

import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.julihyrostudio.easypipe.production.api.math.Box3D;
import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.model.FaceState;
import org.julihyrostudio.easypipe.production.shared.hitbox.PipeHitboxResolver;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class Mc1211ShapeHelper {
    private static final PipeDir[] DIRS = PipeDir.values();
    private static final VoxelShape CORE_SHAPE = toVoxelShape(PipeHitboxResolver.CORE_BOX);
    private static final VoxelShape[] ARM_SHAPES = new VoxelShape[DIRS.length];
    private static final VoxelShape[] BUS_SHAPES = new VoxelShape[DIRS.length];

    // Cache by 12-bit shape key (2 bits per direction: 0=NONE, 1=PIPE, 2=BUS)
    // Max 3^6 = 729 unique shapes across ALL pipe blocks instead of 62,500 rebuilds!
    private static final Map<Integer, VoxelShape> SHAPE_CACHE = new ConcurrentHashMap<>(1024);

    static {
        for (int i = 0; i < DIRS.length; i++) {
            PipeDir dir = DIRS[i];
            VoxelShape arm = toVoxelShape(PipeHitboxResolver.armBox(dir));
            VoxelShape plate = toVoxelShape(PipeHitboxResolver.plateBox(dir));
            ARM_SHAPES[i] = arm;
            BUS_SHAPES[i] = Shapes.joinUnoptimized(arm, plate, BooleanOp.OR).optimize();
        }
    }

    private Mc1211ShapeHelper() {
    }

    public static VoxelShape toVoxelShape(Box3D box) {
        return Shapes.box(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
    }

    public static VoxelShape buildPipeShape(Map<PipeDir, FaceState> faces) {
        int key = 0;
        for (int i = 0; i < DIRS.length; i++) {
            FaceState state = faces.getOrDefault(DIRS[i], FaceState.NONE);
            int code = 0;
            if (state == FaceState.PIPE) {
                code = 1;
            } else if (state.isContainerBus()) {
                code = 2;
            }
            key |= (code << (i * 2));
        }
        return SHAPE_CACHE.computeIfAbsent(key, Mc1211ShapeHelper::createShapeForKey);
    }

    private static VoxelShape createShapeForKey(int key) {
        VoxelShape shape = CORE_SHAPE;
        for (int i = 0; i < DIRS.length; i++) {
            int code = (key >> (i * 2)) & 0b11;
            if (code == 1) {
                shape = Shapes.joinUnoptimized(shape, ARM_SHAPES[i], BooleanOp.OR);
            } else if (code == 2) {
                shape = Shapes.joinUnoptimized(shape, BUS_SHAPES[i], BooleanOp.OR);
            }
        }
        return shape.optimize();
    }
}
