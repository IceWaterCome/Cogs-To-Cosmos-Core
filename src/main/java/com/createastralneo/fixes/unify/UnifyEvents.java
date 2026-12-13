package com.createastralneo.fixes.unify;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Runtime conversion of replaced items that still show up (old chests, machines, other mods' code). */
public final class UnifyEvents {
    private static final int INVENTORY_INTERVAL_TICKS = 40;

    private UnifyEvents() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(UnifyEvents::onEntityJoin);
        bus.addListener(UnifyEvents::onPlayerTick);
    }

    private static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ItemEntity entity)) return;
        if (!UnifyConfig.get().convertDrops) return;
        ItemStack stack = entity.getItem();
        ItemStack converted = Unification.convert(stack);
        if (converted != stack) entity.setItem(converted);
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % INVENTORY_INTERVAL_TICKS != 0 || !UnifyConfig.get().convertInventories) return;
        Inventory inventory = player.getInventory();
        boolean changed = false;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            ItemStack converted = Unification.convert(stack);
            if (converted != stack) {
                inventory.setItem(slot, converted);
                changed = true;
            }
        }
        if (changed) player.containerMenu.broadcastChanges();
    }
}
