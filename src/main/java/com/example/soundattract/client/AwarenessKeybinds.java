package com.example.soundattract.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;

public final class AwarenessKeybinds {
    public static final KeyMapping TOGGLE_HUD = new KeyMapping(
            "key.soundattract.toggle_awareness_hud",
            InputConstants.UNKNOWN.getValue(),
            "key.categories.soundattract");

    private AwarenessKeybinds() {
    }

    public static void register() {
        KeyBindingHelper.registerKeyBinding(TOGGLE_HUD);
    }
}