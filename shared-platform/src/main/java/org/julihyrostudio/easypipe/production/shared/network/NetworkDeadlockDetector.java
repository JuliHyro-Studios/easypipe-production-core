package org.julihyrostudio.easypipe.production.shared.network;

import org.julihyrostudio.easypipe.production.api.math.PipeDir;
import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.model.FaceState;
import org.julihyrostudio.easypipe.production.api.preview.DeadlockIssue;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.BusPreview;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.ContainerPart;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.ContainerPreview;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.NodePreview;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

/**
 * Pure-Java pipeline deadlock and bottleneck analyzer.
 * Runs only on demand when a Preview/Diagnostics snapshot is requested (zero TPS overhead).
 */
public final class NetworkDeadlockDetector {
    private NetworkDeadlockDetector() {
    }

    public static List<DeadlockIssue> analyze(
            List<NodePreview> nodes,
            List<ContainerPreview> containers,
            int activeBundles,
            boolean backpressured
    ) {
        List<DeadlockIssue> issues = new ArrayList<>();
        if (nodes == null || nodes.isEmpty()) {
            return issues;
        }

        Map<PipePos, NodePreview> nodeMap = new HashMap<>(nodes.size());
        for (NodePreview n : nodes) {
            nodeMap.put(n.pos(), n);
        }

        Map<PipePos, String> posToStructure = new HashMap<>();
        if (containers != null) {
            for (ContainerPreview c : containers) {
                for (ContainerPart part : c.parts()) {
                    posToStructure.put(part.pos(), c.structureId());
                }
            }
        }

        List<PipePos> exportNodes = new ArrayList<>();
        List<PipePos> importNodes = new ArrayList<>();
        Map<String, List<PipePos>> structureExports = new HashMap<>();
        Map<String, List<PipePos>> structureImports = new HashMap<>();
        double totalExportRate = 0.0;
        double minSpeed = Double.POSITIVE_INFINITY;
        PipePos slowestNode = null;
        int exportCount = 0;

        for (NodePreview n : nodes) {
            if (n.speed() < minSpeed) {
                minSpeed = n.speed();
                slowestNode = n.pos();
            }

            boolean hasExport = false;
            boolean hasImport = false;
            List<PipeDir> nodeExportDirs = new ArrayList<>();
            List<PipeDir> nodeImportDirs = new ArrayList<>();

            for (PipeDir d : PipeDir.values()) {
                BusPreview b = n.faces().get(d);
                if (b == null) {
                    continue;
                }
                if (b.state() == FaceState.EXPORT) {
                    hasExport = true;
                    exportCount++;
                    nodeExportDirs.add(d);
                    totalExportRate += n.speed();
                    String sid = posToStructure.getOrDefault(n.pos().offset(d), "pos:" + n.pos().offset(d));
                    structureExports.computeIfAbsent(sid, k -> new ArrayList<>()).add(n.pos());
                } else if (b.state() == FaceState.IMPORT) {
                    hasImport = true;
                    nodeImportDirs.add(d);
                    String sid = posToStructure.getOrDefault(n.pos().offset(d), "pos:" + n.pos().offset(d));
                    structureImports.computeIfAbsent(sid, k -> new ArrayList<>()).add(n.pos());
                }
            }

            if (hasExport) {
                exportNodes.add(n.pos());
            }
            if (hasImport) {
                importNodes.add(n.pos());
            }

            // 1. Self-loop on the same pipe node (both EXPORT & IMPORT active)
            if (hasExport && hasImport) {
                List<PipeDir> dirs = new ArrayList<>(nodeExportDirs);
                dirs.addAll(nodeImportDirs);
                issues.add(new DeadlockIssue(
                        "SELF_LOOP",
                        DeadlockIssue.Severity.DEADLOCK,
                        String.format(Locale.ROOT, "Pipe (%d,%d,%d) has both EXPORT and IMPORT active",
                                n.pos().x(), n.pos().y(), n.pos().z()),
                        List.of(n.pos()),
                        dirs,
                        List.of()
                ));
            }
        }

        // 2. Shared container / multiblock circular loop (EXPORT and IMPORT on same structure)
        for (Map.Entry<String, List<PipePos>> e : structureExports.entrySet()) {
            List<PipePos> imps = structureImports.get(e.getKey());
            if (imps != null && !imps.isEmpty()) {
                Set<PipePos> affected = new LinkedHashSet<>(e.getValue());
                affected.addAll(imps);
                issues.add(new DeadlockIssue(
                        "CIRCULAR_LOOP",
                        DeadlockIssue.Severity.DEADLOCK,
                        "Container/multiblock loop detected (" + e.getKey() + "): EXPORT feeds back into IMPORT",
                        new ArrayList<>(affected),
                        List.of(),
                        List.of()
                ));
            }
        }

        // 3. Backpressure deadlock
        if (backpressured) {
            List<PipePos> affected = exportNodes.isEmpty() ? List.of(nodes.get(0).pos()) : exportNodes;
            issues.add(new DeadlockIssue(
                    "FULL_SINK_BACKPRESSURE",
                    DeadlockIssue.Severity.DEADLOCK,
                    String.format(Locale.ROOT, "Backpressure stall: %d active bundle(s) cannot enter any destination", activeBundles),
                    affected,
                    List.of(),
                    List.of()
            ));
        }

        // 4. Orphan export (no active IMPORT sink anywhere in network)
        if (!exportNodes.isEmpty() && importNodes.isEmpty()) {
            issues.add(new DeadlockIssue(
                    "ORPHAN_EXPORT",
                    DeadlockIssue.Severity.WARNING,
                    exportCount + " EXPORT bus(es) active with zero IMPORT destinations",
                    exportNodes,
                    List.of(),
                    List.of()
            ));
        }

        // 5. Broken path (disconnected graph inside snapshot)
        if (!exportNodes.isEmpty() && !importNodes.isEmpty()) {
            Set<PipePos> reachable = bfsReachable(exportNodes, nodeMap);
            boolean anySinkReached = false;
            for (PipePos imp : importNodes) {
                if (reachable.contains(imp)) {
                    anySinkReached = true;
                    break;
                }
            }
            if (!anySinkReached) {
                Set<PipePos> affected = new LinkedHashSet<>(exportNodes);
                affected.addAll(importNodes);
                issues.add(new DeadlockIssue(
                        "BROKEN_PATH",
                        DeadlockIssue.Severity.WARNING,
                        "No continuous pipe route connects active EXPORT buses to IMPORT buses",
                        new ArrayList<>(affected),
                        List.of(),
                        List.of()
                ));
            }
        }

        // 6. Throughput bottleneck
        if (exportCount >= 2 && nodes.size() >= 2 && slowestNode != null && minSpeed <= 0.12 && totalExportRate > minSpeed * 2.0) {
            issues.add(new DeadlockIssue(
                    "BOTTLENECK",
                    DeadlockIssue.Severity.WARNING,
                    String.format(Locale.ROOT, "Slow segment at (%d,%d,%d) (%.2f b/t) bottlenecks %d EXPORT buses",
                            slowestNode.x(), slowestNode.y(), slowestNode.z(), minSpeed, exportCount),
                    List.of(slowestNode),
                    List.of(),
                    List.of()
            ));
        }

        return issues;
    }

    private static Set<PipePos> bfsReachable(List<PipePos> starts, Map<PipePos, NodePreview> nodeMap) {
        Set<PipePos> visited = new HashSet<>();
        Queue<PipePos> queue = new ArrayDeque<>();
        for (PipePos s : starts) {
            if (visited.add(s)) {
                queue.add(s);
            }
        }
        while (!queue.isEmpty()) {
            PipePos cur = queue.poll();
            for (PipeDir d : PipeDir.values()) {
                PipePos next = cur.offset(d);
                if (nodeMap.containsKey(next) && visited.add(next)) {
                    queue.add(next);
                }
            }
        }
        return visited;
    }
}
