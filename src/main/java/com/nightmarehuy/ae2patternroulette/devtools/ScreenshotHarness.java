package com.nightmarehuy.ae2patternroulette.devtools;

import com.nightmarehuy.ae2patternroulette.AE2PatternRoulette;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.InteractionHand;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Client side (CI only): joins the dedicated server, holds the pack, right-clicks it, opens the inventory and
 * saves real in-game screenshots to run/screenshots. Then closes the game.
 */
@EventBusSubscriber(modid = AE2PatternRoulette.MODID, value = Dist.CLIENT)
public final class ScreenshotHarness {
    private static int ticks;
    private static int step;
    private static int waitTicks;
    private static boolean connectRequested;

    private ScreenshotHarness() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!DevFlags.AUTOSHOT) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            waitTicks++;
            if (!connectRequested && waitTicks > 80) {
                connectRequested = true;
                AE2PatternRoulette.LOGGER.info("AUTOSHOT: connecting to localhost:25565");
                ServerAddress address = ServerAddress.parseString("localhost:25565");
                ServerData data = new ServerData("AE2PR autoshot", "localhost:25565", ServerData.Type.OTHER);
                ConnectScreen.startConnecting(new TitleScreen(), mc, address, data, false, null);
            } else if (waitTicks % 100 == 0) {
                AE2PatternRoulette.LOGGER.info("AUTOSHOT: waiting for world, tick {}", waitTicks);
            }
            return;
        }
        ticks++;
        if (ticks % 100 == 0) {
            AE2PatternRoulette.LOGGER.info("AUTOSHOT: step {} tick {}", step, ticks);
        }
        switch (step) {
            case 0 -> { // wait for the world and inventory sync, then show the held pack
                if (ticks < 100) return;
                player.getInventory().selected = 0;
                player.setXRot(20f);
                grab(mc, "01-holding-universal-pack.png");
                next();
            }
            case 1 -> { // right-click: consume the pack, server drops 20-50 patterns
                if (ticks < 20) return;
                mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
                AE2PatternRoulette.LOGGER.info("AUTOSHOT: used pack");
                next();
            }
            case 2 -> { // let the drops arrive, then open the inventory to see the patterns
                if (ticks < 60) return;
                mc.setScreen(new InventoryScreen(player));
                next();
            }
            case 3 -> {
                if (ticks < 40) return;
                grab(mc, "02-inventory-with-patterns.png");
                mc.setScreen(null);
                AE2PatternRoulette.LOGGER.info("AUTOSHOT: done, closing client");
                next();
                mc.stop();
            }
            default -> { }
        }
    }

    private static void next() {
        step++;
        ticks = 0;
    }

    private static void grab(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), message -> {
            AE2PatternRoulette.LOGGER.info("AUTOSHOT: {}", message.getString());
        });
    }
}
