package org.julihyrostudio.easypipe.production.api.channel;

/**
 * One color definition used by Channel Cards and rendered as colored squares on Channel Bus frames.
 */
public record ChannelColor(
        String id,
        String displayName,
        int argb
) {
    public ChannelColor {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("ChannelColor id must not be blank");
        }
        displayName = (displayName == null || displayName.isBlank()) ? id : displayName;
    }
}
