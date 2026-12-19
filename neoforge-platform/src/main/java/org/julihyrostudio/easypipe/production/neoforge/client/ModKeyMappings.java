package org.julihyrostudio.easypipe.production.neoforge.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.julihyrostudio.easypipe.production.api.ModInfo;
import org.lwjgl.glfw.GLFW;

public final class ModKeyMappings {
    public static final String CATEGORY = "key.categories." + ModInfo.MOD_ID;

    public static final KeyMapping INSPECT = new KeyMapping(
            "key." + ModInfo.MOD_ID + ".inspect",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_CONTROL,
            CATEGORY
    );

    public static final KeyMapping INSPECT_NETWORK = new KeyMapping(
            "key." + ModInfo.MOD_ID + ".inspect_network",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_SHIFT,
            CATEGORY
    );

    public static final KeyMapping TOGGLE_BUS = new KeyMapping(
            "key." + ModInfo.MOD_ID + ".toggle_bus",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_SHIFT,
            CATEGORY
    );

    private ModKeyMappings() {
    }

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(INSPECT);
        event.register(INSPECT_NETWORK);
        event.register(TOGGLE_BUS);
    }
}
