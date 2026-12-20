package org.julihyrostudio.easypipe.production.api.channel;

/**
 * Extensible contract for Channel Buses so external mods can define custom buses
 * with higher maxChannels (e.g. 32 or 64) and custom bandwidth / Mbps link speed.
 */
public interface ChannelBusSpec {
    String id();

    int maxChannels();

    double bandwidthBpt();

    int switchTicks();

    int linkMbps();
}
