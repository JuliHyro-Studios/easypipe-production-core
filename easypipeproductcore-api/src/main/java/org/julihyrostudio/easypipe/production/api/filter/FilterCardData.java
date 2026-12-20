package org.julihyrostudio.easypipe.production.api.filter;

import java.util.List;
import java.util.Set;

/**
 * Portable Filter Card data configured on-hand from an Empty Filter and stored via MC Data Components.
 */
public record FilterCardData(
        String name,
        FilterMode mode,
        boolean matchTags,
        List<String> itemIds
) {
    public FilterCardData {
        name = (name == null || name.isBlank()) ? "Unnamed Filter" : name.trim();
        mode = mode == null ? FilterMode.WHITELIST : mode;
        itemIds = itemIds == null ? List.of() : List.copyOf(itemIds);
    }

    public boolean isEmptyWhitelist() {
        return mode == FilterMode.WHITELIST && itemIds.isEmpty();
    }

    public boolean matches(String itemId, Set<String> tags) {
        if (itemId == null || itemId.isEmpty()) {
            return false;
        }
        boolean listed = itemIds.contains(itemId);
        if (!listed && matchTags && tags != null) {
            for (String entry : itemIds) {
                if (entry.startsWith("#") && tags.contains(entry.substring(1))) {
                    listed = true;
                    break;
                }
            }
        }
        return mode == FilterMode.WHITELIST ? listed : !listed;
    }
}
