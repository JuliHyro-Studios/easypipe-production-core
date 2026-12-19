package org.julihyrostudio.easypipe.production.shared.network;

import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.model.PipeItemStack;

import java.util.List;
import java.util.UUID;

public final class TransitBundle {
    private final UUID id;
    private PipeItemStack stack;
    private List<PipePos> route;
    private int segmentIndex;
    private double segmentProgress;
    private PipePos sourcePos;
    private PipeDir sourceDir;
    private PipePos targetPos;
    private PipeDir targetDir;
    private boolean returning;
    private boolean circulating;
    private long lastLaunchTick;

    public TransitBundle(
            UUID id,
            PipeItemStack stack,
            List<PipePos> route,
            PipePos sourcePos,
            PipeDir sourceDir,
            PipePos targetPos,
            PipeDir targetDir,
            long launchTick
    ) {
        this.id = id;
        this.stack = stack;
        this.route = List.copyOf(route);
        this.segmentIndex = 0;
        this.segmentProgress = 0.0;
        this.sourcePos = sourcePos;
        this.sourceDir = sourceDir;
        this.targetPos = targetPos;
        this.targetDir = targetDir;
        this.returning = false;
        this.circulating = false;
        this.lastLaunchTick = launchTick;
    }

    public UUID id() {
        return id;
    }

    public PipeItemStack stack() {
        return stack;
    }

    public void setStack(PipeItemStack stack) {
        this.stack = stack;
    }

    public List<PipePos> route() {
        return route;
    }

    public int segmentIndex() {
        return segmentIndex;
    }

    public double segmentProgress() {
        return segmentProgress;
    }

    public void advance(double deltaProgress) {
        this.segmentProgress += deltaProgress;
        while (this.segmentProgress >= 1.0 && !isAtEnd()) {
            this.segmentProgress -= 1.0;
            this.segmentIndex++;
        }
        if (isAtEnd()) {
            this.segmentProgress = 1.0;
        }
    }

    public boolean isAtEnd() {
        return route.isEmpty() || segmentIndex >= route.size() - 1;
    }

    public PipePos currentPipePos() {
        if (route.isEmpty()) {
            return sourcePos;
        }
        int clamped = Math.min(Math.max(0, segmentIndex), route.size() - 1);
        return route.get(clamped);
    }

    public PipePos nextPipePos() {
        if (route.isEmpty()) {
            return sourcePos;
        }
        int next = Math.min(segmentIndex + 1, route.size() - 1);
        return route.get(next);
    }

    public PipePos sourcePos() {
        return sourcePos;
    }

    public PipeDir sourceDir() {
        return sourceDir;
    }

    public PipePos targetPos() {
        return targetPos;
    }

    public PipeDir targetDir() {
        return targetDir;
    }

    public boolean isReturning() {
        return returning;
    }

    public boolean isCirculating() {
        return circulating;
    }

    public long lastLaunchTick() {
        return lastLaunchTick;
    }

    public void rerouteTo(List<PipePos> newRoute, PipePos newTargetPos, PipeDir newTargetDir, long tick) {
        this.route = List.copyOf(newRoute);
        this.segmentIndex = 0;
        this.segmentProgress = 0.0;
        this.targetPos = newTargetPos;
        this.targetDir = newTargetDir;
        this.returning = false;
        this.circulating = false;
        this.lastLaunchTick = tick;
    }

    public void reverseRoute(boolean circulatingMode, long tick) {
        List<PipePos> reversed = new java.util.ArrayList<>(route);
        java.util.Collections.reverse(reversed);
        this.route = List.copyOf(reversed);
        this.segmentIndex = 0;
        this.segmentProgress = 0.0;
        this.returning = true;
        this.circulating = circulatingMode;
        this.lastLaunchTick = tick;
    }
}
