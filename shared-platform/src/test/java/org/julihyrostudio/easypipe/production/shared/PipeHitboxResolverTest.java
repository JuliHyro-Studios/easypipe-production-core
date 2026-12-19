package org.julihyrostudio.easypipe.production.shared;

import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.Ray3D;
import org.julihyrostudio.easypipe.production.api.model.FaceState;
import org.julihyrostudio.easypipe.production.shared.hitbox.PipeHitboxResolver;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PipeHitboxResolverTest {
    @Test
    void hitsExactStorageBusPlateWhenMultipleArmsCluster() {
        Map<PipeDir, FaceState> faces = new EnumMap<>(PipeDir.class);
        faces.put(PipeDir.NORTH, FaceState.EXPORT);
        faces.put(PipeDir.EAST, FaceState.IMPORT);
        faces.put(PipeDir.UP, FaceState.PIPE);

        // Aim directly at NORTH plate center (0.5, 0.5, 0.05) from outside north
        Ray3D ray = Ray3D.fromSegment(0.5, 0.5, -0.5, 0.5, 0.5, 0.5);
        PipeHitboxResolver.HitResult hit = PipeHitboxResolver.raycast(ray, faces);

        assertNotNull(hit);
        assertEquals(PipeDir.NORTH, hit.face());
    }

    @Test
    void hitsEastArmInsteadOfCoreWhenAimingAtEastSide() {
        Map<PipeDir, FaceState> faces = new EnumMap<>(PipeDir.class);
        faces.put(PipeDir.EAST, FaceState.IMPORT);
        faces.put(PipeDir.NORTH, FaceState.PIPE);

        Ray3D ray = Ray3D.fromSegment(0.85, 0.5, -0.5, 0.85, 0.5, 0.5);
        PipeHitboxResolver.HitResult hit = PipeHitboxResolver.raycast(ray, faces);

        assertNotNull(hit);
        assertEquals(PipeDir.EAST, hit.face());
    }
}
