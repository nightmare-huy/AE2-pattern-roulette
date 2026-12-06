package com.nightmarehuy.ae2patternroulette.devtools;

import java.util.ArrayList;
import java.util.List;

import com.nightmarehuy.ae2patternroulette.AE2PatternRoulette;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.GenericStack;
import net.minecraft.world.item.ItemStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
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
    private static List<ItemStack> patterns = new ArrayList<>();
    private static PatternPreviewScreen preview;

    private static List<ItemStack> collectPatterns(Minecraft mc, LocalPlayer player) {
        List<ItemStack> found = new ArrayList<>();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && PatternDetailsHelper.isEncodedPattern(stack)) {
                found.add(stack);
            }
        }
        return found;
    }

    private static String describe(Minecraft mc, ItemStack stack) {
        IPatternDetails details = PatternDetailsHelper.decodePattern(stack, mc.level);
        if (details == null) {
            return "undecodable " + stack.getHoverName().getString();
        }
        StringBuilder out = new StringBuilder();
        out.append("inputs=").append(details.getInputs().length).append(" outputs=");
        for (GenericStack output : details.getOutputs()) {
            out.append(output.what().getDisplayName().getString()).append(" x").append(output.amount()).append("; ");
        }
        return out.toString();
    }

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
            case 2 -> { // let the drops arrive, collect every encoded pattern from the inventory, log their contents
                if (ticks < 60) return;
                patterns = collectPatterns(mc, player);
                AE2PatternRoulette.LOGGER.info("AUTOSHOT: collected {} patterns", patterns.size());
                for (int i = 0; i < patterns.size(); i++) {
                    AE2PatternRoulette.LOGGER.info("AUTOSHOT: PATTERN {} {}", i, describe(mc, patterns.get(i)));
                }
                preview = new PatternPreviewScreen(patterns);
                mc.setScreen(preview);
                next();
            }
            case 3 -> { // overview grid without tooltip
                if (ticks < 20) return;
                preview.setHovered(-1);
                grab(mc, "03-pattern-grid.png");
                next();
            }
            case 4, 5, 6 -> { // tooltips with Shift held (CI holds Shift via xdotool)
                if (ticks < 20) return;
                int index = step - 4;
                preview.setHovered(index);
                grab(mc, "04-pattern-tooltip-" + (index + 1) + ".png");
                next();
            }
            case 7 -> {
                if (ticks < 5) return;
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
