package org.julihyrostudio.easypipe.production.shared.network;

import org.julihyrostudio.easypipe.production.api.channel.ChannelCardData;
import org.julihyrostudio.easypipe.production.api.filter.FilterCardData;
import org.julihyrostudio.easypipe.production.api.math.PipePos;
import org.julihyrostudio.easypipe.production.api.preview.DeadlockIssue;
import org.julihyrostudio.easypipe.production.api.preview.NetworkPreviewData.NodePreview;
import org.julihyrostudio.easypipe.production.shared.channel.ChannelLinkResolver;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java v0.6 diagnostics analyzer extending the existing Diagnostics Tab & NetworkLogManager
 * with Channel Bus, Mbps link bottleneck, Filter Card, Redstone Hold, and Weakest-Link checks.
 */
public final class NetworkDiagnosticsV6 {
    private NetworkDiagnosticsV6() {
    }

    public static List<DeadlockIssue> analyzeChannels(List<ChannelLinkResolver.BusEndpoint> endpoints) {
        List<DeadlockIssue> issues = new ArrayList<>();
        if (endpoints == null || endpoints.isEmpty()) {
            return issues;
        }

        Map<String, List<ChannelLinkResolver.BusEndpoint>> byColor = new HashMap<>();
        for (ChannelLinkResolver.BusEndpoint ep : endpoints) {
            // Check capacity limit per bus tier
            if (ep.channels().size() > ep.spec().maxChannels()) {
                issues.add(new DeadlockIssue(
                        "CHANNEL_CAPACITY_FULL",
                        DeadlockIssue.Severity.WARNING,
                        String.format(Locale.ROOT, "Channel Bus (%d,%d,%d) exceeds limit %d/%d",
                                ep.pos().x(), ep.pos().y(), ep.pos().z(), ep.channels().size(), ep.spec().maxChannels()),
                        List.of(ep.pos()),
                        List.of(),
                        List.of()
                ));
            }
            for (ChannelCardData card : ep.channels()) {
                byColor.computeIfAbsent(card.colorId(), k -> new ArrayList<>()).add(ep);
            }
        }

        for (Map.Entry<String, List<ChannelLinkResolver.BusEndpoint>> e : byColor.entrySet()) {
            String colorId = e.getKey();
            List<ChannelLinkResolver.BusEndpoint> group = e.getValue();
            if (group.size() < 2) {
                ChannelLinkResolver.BusEndpoint only = group.get(0);
                issues.add(new DeadlockIssue(
                        "CHANNEL_UNLINKED",
                        DeadlockIssue.Severity.WARNING,
                        String.format(Locale.ROOT, "Channel '%s' at (%d,%d,%d) has no linked peer",
                                colorId, only.pos().x(), only.pos().y(), only.pos().z()),
                        List.of(only.pos()),
                        List.of(),
                        List.of()
                ));
                continue;
            }

            // Check pairwise Mbps link bottleneck
            for (int i = 0; i < group.size(); i++) {
                for (int j = i + 1; j < group.size(); j++) {
                    ChannelLinkResolver.LinkMetrics m = ChannelLinkResolver.computeLinkMetrics(group.get(i), group.get(j));
                    if (m.linkBottlenecked()) {
                        issues.add(new DeadlockIssue(
                                "CHANNEL_LINK_BOTTLENECK",
                                DeadlockIssue.Severity.WARNING,
                                String.format(Locale.ROOT, "Channel '%s' capped at %d Mbps by slower end (%d,%d,%d)",
                                        colorId, m.effectiveMbps(),
                                        m.bottleneckPos().x(), m.bottleneckPos().y(), m.bottleneckPos().z()),
                                List.of(group.get(i).pos(), group.get(j).pos()),
                                List.of(),
                                List.of()
                        ));
                    }
                }
            }
        }

        return issues;
    }

    public static List<DeadlockIssue> analyzeFilterAndRedstone(
            PipePos busPos,
            FilterCardData filter,
            boolean redstoneActive
    ) {
        List<DeadlockIssue> issues = new ArrayList<>();
        if (filter != null && filter.isEmptyWhitelist()) {
            issues.add(new DeadlockIssue(
                    "FILTER_EMPTY_WHITELIST",
                    DeadlockIssue.Severity.WARNING,
                    String.format(Locale.ROOT, "Bus (%d,%d,%d) has empty WHITELIST filter '%s' (blocks all items)",
                            busPos.x(), busPos.y(), busPos.z(), filter.name()),
                    List.of(busPos),
                    List.of(),
                    List.of()
            ));
        }
        if (!redstoneActive) {
            issues.add(new DeadlockIssue(
                    "REDSTONE_HOLD",
                    DeadlockIssue.Severity.INFO,
                    String.format(Locale.ROOT, "Bus (%d,%d,%d) paused by Redstone condition",
                            busPos.x(), busPos.y(), busPos.z()),
                    List.of(busPos),
                    List.of(),
                    List.of()
            ));
        }
        return issues;
    }

    public static List<DeadlockIssue> analyzeWeakestLink(List<NodePreview> nodes) {
        List<DeadlockIssue> issues = new ArrayList<>();
        if (nodes == null || nodes.size() < 2) {
            return issues;
        }
        int minTier = Integer.MAX_VALUE, maxTier = Integer.MIN_VALUE;
        int minLevel = Integer.MAX_VALUE, maxLevel = Integer.MIN_VALUE;
        double minSpeed = Double.POSITIVE_INFINITY;
        PipePos weakest = nodes.get(0).pos();

        for (NodePreview n : nodes) {
            minTier = Math.min(minTier, n.tier());
            maxTier = Math.max(maxTier, n.tier());
            minLevel = Math.min(minLevel, n.pipeLevel());
            maxLevel = Math.max(maxLevel, n.pipeLevel());
            if (n.speed() < minSpeed) {
                minSpeed = n.speed();
                weakest = n.pos();
            }
        }

        ChannelLinkResolver.WeakestLinkReport report = ChannelLinkResolver.evaluateWeakestLink(
                minTier, maxTier, minLevel, maxLevel, minSpeed, weakest
        );
        if (report.hasMismatch()) {
            issues.add(new DeadlockIssue(
                    "TIER_MISMATCH_PENALTY",
                    DeadlockIssue.Severity.WARNING,
                    String.format(Locale.ROOT, "Weakest link (%d,%d,%d) drags network down to %.2f b/t (Tier %d-%d, Lv.%d-%d)",
                            weakest.x(), weakest.y(), weakest.z(), minSpeed, minTier, maxTier, minLevel, maxLevel),
                    List.of(weakest),
                    List.of(),
                    List.of()
            ));
        }
        return issues;
    }
}
