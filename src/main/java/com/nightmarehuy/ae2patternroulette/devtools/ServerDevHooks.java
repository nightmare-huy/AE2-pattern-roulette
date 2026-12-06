package com.nightmarehuy.ae2patternroulette.devtools;

import com.nightmarehuy.ae2patternroulette.AE2PatternRoulette;
import com.nightmarehuy.ae2patternroulette.ModItems;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Server side: when autoshot is enabled, hand the joining player a Universal Pattern Pack in the first hotbar slot. */
@EventBusSubscriber(modid = AE2PatternRoulette.MODID)
public final class ServerDevHooks {
    private ServerDevHooks() {}

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!DevFlags.AUTOSHOT) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            player.getInventory().setItem(0, new ItemStack(ModItems.UNIVERSAL_PATTERN_PACK.get()));
            AE2PatternRoulette.LOGGER.info("AUTOSHOT: gave Universal Pattern Pack to {}", player.getName().getString());
        }
    }
}
