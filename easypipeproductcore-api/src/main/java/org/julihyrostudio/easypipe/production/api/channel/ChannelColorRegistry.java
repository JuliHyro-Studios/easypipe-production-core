package org.julihyrostudio.easypipe.production.api.channel;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Extensible registry of Channel Colors. Ships with 15 built-in colors;
 * external mods can register additional custom colors cleanly.
 */
public final class ChannelColorRegistry {
    private static final Map<String, ChannelColor> COLORS = Collections.synchronizedMap(new LinkedHashMap<>());

    static {
        registerBuiltIns();
    }

    private ChannelColorRegistry() {
    }

    private static void registerBuiltIns() {
        List<ChannelColor> defaults = List.of(
                new ChannelColor("red", "Red", 0xFFEF4444),
                new ChannelColor("orange", "Orange", 0xFFF97316),
                new ChannelColor("amber", "Amber", 0xFFF59E0B),
                new ChannelColor("yellow", "Yellow", 0xFFEAB308),
                new ChannelColor("lime", "Lime", 0xFF84CC16),
                new ChannelColor("green", "Green", 0xFF22C55E),
                new ChannelColor("emerald", "Emerald", 0xFF10B981),
                new ChannelColor("cyan", "Cyan", 0xFF06B6D4),
                new ChannelColor("sky", "Sky", 0xFF38BDF8),
                new ChannelColor("blue", "Blue", 0xFF3B82F6),
                new ChannelColor("indigo", "Indigo", 0xFF6366F1),
                new ChannelColor("purple", "Purple", 0xFFA855F7),
                new ChannelColor("magenta", "Magenta", 0xFFD946EF),
                new ChannelColor("pink", "Pink", 0xFFEC4899),
                new ChannelColor("white", "White", 0xFFF8FAFC)
        );
        for (ChannelColor c : defaults) {
            COLORS.put(c.id(), c);
        }
    }

    public static void register(ChannelColor color) {
        Objects.requireNonNull(color, "color");
        COLORS.put(color.id(), color);
    }

    public static Optional<ChannelColor> find(String id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(COLORS.get(id));
    }

    public static Collection<ChannelColor> all() {
        synchronized (COLORS) {
            return List.copyOf(COLORS.values());
        }
    }

    public static void resetToDefaultsForTest() {
        synchronized (COLORS) {
            COLORS.clear();
            registerBuiltIns();
        }
    }
}
