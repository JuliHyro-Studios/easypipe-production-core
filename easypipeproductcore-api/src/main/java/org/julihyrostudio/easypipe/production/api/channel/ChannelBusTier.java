package org.julihyrostudio.easypipe.production.api.channel;

/**
 * Built-in 4-tier Channel Bus specifications (Copper, Iron, Gold, Diamond).
 * Higher tiers display more colored squares around the bus frame and deliver faster Mbps link speed.
 */
public enum ChannelBusTier implements ChannelBusSpec {
    COPPER("copper_channel_bus", 4, 0.15, 16, 100),
    IRON("iron_channel_bus", 8, 0.30, 10, 250),
    GOLD("gold_channel_bus", 12, 0.50, 6, 500),
    DIAMOND("diamond_channel_bus", 15, 1.00, 2, 1000);

    private final String id;
    private final int maxChannels;
    private final double bandwidthBpt;
    private final int switchTicks;
    private final int linkMbps;

    ChannelBusTier(String id, int maxChannels, double bandwidthBpt, int switchTicks, int linkMbps) {
        this.id = id;
        this.maxChannels = maxChannels;
        this.bandwidthBpt = bandwidthBpt;
        this.switchTicks = switchTicks;
        this.linkMbps = linkMbps;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public int maxChannels() {
        return maxChannels;
    }

    @Override
    public double bandwidthBpt() {
        return bandwidthBpt;
    }

    @Override
    public int switchTicks() {
        return switchTicks;
    }

    @Override
    public int linkMbps() {
        return linkMbps;
    }

    /**
     * Effective Mbps scales with bus upgrade level (Lv.1..5).
     */
    public int effectiveMbps(int busLevel) {
        int clamped = Math.max(1, Math.min(5, busLevel));
        return linkMbps + (clamped - 1) * (linkMbps / 4);
    }
}
