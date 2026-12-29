package com.example.soundattract.platform.client.event;

import com.example.soundattract.platform.eventbus.api.Event;
import java.util.Map;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/** About how entities are drawn. */
public class EntityRenderersEvent {
    /** The renderers were made and can get more layers. */
    public static class AddLayers extends Event {
        private final Map<EntityType<?>, EntityRenderer<?>> renderers;
        private final Map<PlayerSkin.Model, EntityRenderer<? extends Player>> skins;

        public AddLayers(Map<EntityType<?>, EntityRenderer<?>> renderers, Map<PlayerSkin.Model, EntityRenderer<? extends Player>> skins) {
            this.renderers = renderers;
            this.skins = skins;
        }

        public java.util.Set<PlayerSkin.Model> getSkins() {
            return skins.keySet();
        }

        public EntityRenderer<?> getRenderer(EntityType<?> type) {
            return renderers.get(type);
        }

        /** The player renderer for "default" or "slim" skins, or null. */
        @Nullable
        public PlayerRenderer getSkin(PlayerSkin.Model model) {
            return skins.get(model) instanceof PlayerRenderer renderer ? renderer : null;
        }
    }
}
