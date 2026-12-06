package com.nightmarehuy.ae2patternroulette.devtools;

import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Dev-only (CI screenshot job): shows the encoded patterns in a grid and draws the item tooltip of one of them.
 * The AE2 pattern tooltip shows its inputs/outputs while Shift is held.
 */
public final class PatternPreviewScreen extends Screen {
    private static final int COLUMNS = 9;
    private static final int CELL = 20;
    private static final int LEFT = 20;
    private static final int TOP = 40;

    private final List<ItemStack> patterns;
    private int hovered = -1;

    public PatternPreviewScreen(List<ItemStack> patterns) {
        super(Component.literal("AE2PR patterns"));
        this.patterns = patterns;
    }

    public void setHovered(int index) {
        this.hovered = index;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0xE0101018);
        graphics.drawString(this.font, "Patterns dropped: " + patterns.size(), LEFT, 20, 0xFFFFFF, false);

        for (int i = 0; i < patterns.size(); i++) {
            int x = LEFT + (i % COLUMNS) * CELL;
            int y = TOP + (i / COLUMNS) * CELL;
            graphics.renderItem(patterns.get(i), x + 2, y + 2);
        }

        if (hovered >= 0 && hovered < patterns.size()) {
            int x = LEFT + (hovered % COLUMNS) * CELL + 8;
            int y = TOP + (hovered / COLUMNS) * CELL + 8;
            graphics.renderTooltip(this.font, patterns.get(hovered), x, y);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
