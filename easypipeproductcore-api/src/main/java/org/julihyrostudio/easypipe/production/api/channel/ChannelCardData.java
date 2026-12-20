package org.julihyrostudio.easypipe.production.api.channel;

import java.util.List;

/**
 * Portable Channel Card data configured from an Empty Channel Card (color, name, routed items, level).
 * Two-step link: click Source Channel Bus -> click Target Channel Bus.
 */
public record ChannelCardData(
        String colorId,
        String name,
        List<String> itemIds,
        int level
) {
    public static final int MAX_LEVEL = 5;

    public ChannelCardData {
        colorId = (colorId == null || colorId.isBlank()) ? "red" : colorId;
        name = (name == null || name.isBlank()) ? colorId : name.trim();
        itemIds = itemIds == null ? List.of() : List.copyOf(itemIds);
        level = Math.max(1, Math.min(MAX_LEVEL, level));
    }

    public boolean matches(String itemId) {
        return itemId != null && itemIds.contains(itemId);
    }

    public boolean canUpgrade() {
        return level < MAX_LEVEL;
    }

    public ChannelCardData upgraded(int delta) {
        int next = Math.min(MAX_LEVEL, level + Math.max(1, delta));
        return new ChannelCardData(colorId, name, itemIds, next);
    }

    public int linkMbpsBonus() {
        return (level - 1) * 50;
    }
}
