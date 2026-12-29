package com.example.soundattract.platform.event.entity.player;

import com.example.soundattract.platform.eventbus.api.CancelableEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** A player uses an item, on either side. */
public class PlayerInteractEvent extends CancelableEvent {
    private final Player player;
    private final ItemStack stack;

    protected PlayerInteractEvent(Player player, ItemStack stack) {
        this.player = player;
        this.stack = stack;
    }

    public Player getEntity() {
        return player;
    }

    public ItemStack getItemStack() {
        return stack;
    }

    public static class RightClickItem extends PlayerInteractEvent {
        public RightClickItem(Player player, ItemStack stack) {
            super(player, stack);
        }
    }

    public static class EntityInteract extends PlayerInteractEvent {
        private final Entity target;

        public EntityInteract(Player player, ItemStack stack, Entity target) {
            super(player, stack);
            this.target = target;
        }

        public Entity getTarget() {
            return target;
        }
    }
}
