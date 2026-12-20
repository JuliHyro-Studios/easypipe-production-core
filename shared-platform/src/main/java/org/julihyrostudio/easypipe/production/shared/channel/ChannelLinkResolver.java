package org.julihyrostudio.easypipe.production.shared.channel;

import org.julihyrostudio.easypipe.production.api.channel.ChannelBusSpec;
import org.julihyrostudio.easypipe.production.api.channel.ChannelCardData;
import org.julihyrostudio.easypipe.production.api.math.PipePos;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure-Java networking math for two-ended Channel Buses:
 *  - Items matching a linked Channel Card route to matching target Channel Bus(es).
 *  - Unmatched items pass straight through the OUTPUT end (no stalling).
 *  - Effective link speed (Mbps) and bandwidth are capped by the slower end.
 *  - Mismatched tiers/levels pull the whole route down to the weakest link.
 */
public final class ChannelLinkResolver {
    private ChannelLinkResolver() {
    }

    public record BusEndpoint(
            PipePos pos,
            ChannelBusSpec spec,
            int busLevel,
            List<ChannelCardData> channels
    ) {
        public BusEndpoint {
            channels = channels == null ? List.of() : List.copyOf(channels);
        }

        public int totalMbps() {
            int bonus = (Math.max(1, busLevel) - 1) * (spec.linkMbps() / 4);
            return spec.linkMbps() + bonus;
        }
    }

    public record LinkMetrics(
            int effectiveMbps,
            double effectiveBandwidthBpt,
            boolean linkBottlenecked,
            PipePos bottleneckPos
    ) {
    }

    public record WeakestLinkReport(
            boolean hasMismatch,
            double effectiveSpeedBpt,
            PipePos weakestPos,
            int minTier,
            int maxTier,
            int minLevel,
            int maxLevel
    ) {
    }

    public static LinkMetrics computeLinkMetrics(BusEndpoint source, BusEndpoint target) {
        int srcMbps = source.totalMbps();
        int dstMbps = target.totalMbps();
        int effectiveMbps = Math.min(srcMbps, dstMbps);
        double effectiveBw = Math.min(source.spec().bandwidthBpt(), target.spec().bandwidthBpt());
        boolean bottlenecked = srcMbps != dstMbps && Math.abs(srcMbps - dstMbps) >= 150;
        PipePos slower = srcMbps <= dstMbps ? source.pos() : target.pos();
        return new LinkMetrics(effectiveMbps, effectiveBw, bottlenecked, slower);
    }

    /**
     * Resolves matching target Channel Bus endpoints for an item arriving at a Source Channel Bus.
     * Returning an empty list signals pass-through straight out the OUTPUT end.
     */
    public static List<BusEndpoint> resolveTargets(
            BusEndpoint source,
            String itemId,
            List<BusEndpoint> candidates
    ) {
        List<String> matchedColors = new ArrayList<>();
        for (ChannelCardData card : source.channels()) {
            if (card.matches(itemId)) {
                matchedColors.add(card.colorId());
            }
        }
        if (matchedColors.isEmpty()) {
            return List.of(); // Pass straight through OUTPUT
        }

        List<BusEndpoint> targets = new ArrayList<>();
        for (BusEndpoint candidate : candidates) {
            if (candidate.pos().equals(source.pos())) {
                continue;
            }
            for (ChannelCardData cCard : candidate.channels()) {
                if (matchedColors.contains(cCard.colorId())) {
                    targets.add(candidate);
                    break;
                }
            }
        }
        return targets;
    }

    /**
     * Computes weakest-link drag across pipe tiers/levels: a lazy Copper Lv.1 node
     * pulls a Diamond Lv.5 network's effective throughput down to the weakest segment.
     */
    public static WeakestLinkReport evaluateWeakestLink(
            int minTier,
            int maxTier,
            int minLevel,
            int maxLevel,
            double minSpeedBpt,
            PipePos weakestPos
    ) {
        boolean tierGap = maxTier > minTier;
        boolean levelGap = maxLevel > minLevel;
        return new WeakestLinkReport(
                tierGap || levelGap,
                minSpeedBpt,
                weakestPos,
                minTier,
                maxTier,
                minLevel,
                maxLevel
        );
    }
}
