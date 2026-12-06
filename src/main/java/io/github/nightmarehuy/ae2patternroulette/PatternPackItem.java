package io.github.nightmarehuy.ae2patternroulette;

import java.util.List;

import io.github.nightmarehuy.ae2patternroulette.service.PatternGeneratorService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.TooltipContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A single-use "loot box" item. Right-clicking consumes one pack and, on the
 * server side only, instantly spawns 20-50 encoded AE2 patterns next to the
 * player - no GUI, no animation, no delay.
 */
public class PatternPackItem extends Item {
    private final PatternPackType packType;

    public PatternPackItem(Item.Properties properties, PatternPackType packType) {
        super(properties);
        this.packType = packType;
    }

    public PatternPackType getPackType() {
        return packType;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (!level.isClientSide) {
            List<ItemStack> drops = rollDrops(level, packType);

            if (drops.isEmpty()) {
                // Nothing encodable was found (e.g. a nearly empty modpack):
                // tell the player and do NOT consume the pack.
                player.displayClientMessage(
                        Component.translatable("message." + AE2PatternRoulette.MOD_ID + ".no_patterns"), true);
            } else {
                stack.shrink(1);
                spawnDrops(level, player, drops);
            }
        }

        // InteractionResultHolder.consume (NOT sidedSuccess/success) on purpose:
        // this suppresses the hand-swing animation, so opening a pack is
        // completely instant from the player's point of view.
        return InteractionResultHolder.consume(stack);
    }

    /**
     * Rolls the pack contents: 20-50 freshly encoded patterns for this pack
     * type. Kept as a static, player-independent method so the CI self-test
     * can exercise the exact same code path as a real right-click.
     */
    public static List<ItemStack> rollDrops(Level level, PatternPackType packType) {
        int dropCount = Mth.nextInt(level.getRandom(), 20, 50);
        return PatternGeneratorService.generatePatterns(level, packType, dropCount);
    }

    /**
     * Spawns the rolled patterns right at the player with (practically) zero
     * velocity and a tiny random offset so the items do not all occupy the
     * exact same spot. The vanilla pickup delay prevents an instant vacuum
     * into the inventory, which looks like a small shower of patterns.
     */
    public static void spawnDrops(Level level, Player player, List<ItemStack> drops) {
        for (ItemStack drop : drops) {
            double offsetX = (level.getRandom().nextDouble() - 0.5D) * 0.6D;
            double offsetZ = (level.getRandom().nextDouble() - 0.5D) * 0.6D;
            ItemEntity entity = new ItemEntity(
                    level,
                    player.getX() + offsetX,
                    player.getY() + 1.0D,
                    player.getZ() + offsetZ,
                    drop.copy());
            entity.setDeltaMovement(Vec3.ZERO);
            entity.setPickUpDelay(10);
            level.addFreshEntity(entity);
        }
    }

    @Override
    public void appendHoverText(
            ItemStack stack, TooltipContext context, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
        tooltipComponents.add(Component.translatable(
                        "tooltip." + AE2PatternRoulette.MOD_ID + ".use_hint")
                .withStyle(ChatFormatting.GOLD));
        tooltipComponents.add(Component.translatable(
                        "tooltip." + AE2PatternRoulette.MOD_ID + ".drop_count")
                .withStyle(ChatFormatting.GRAY));
        tooltipComponents.add(
                Component.translatable(packType.getTooltipKey()).withStyle(ChatFormatting.DARK_GRAY));
    }
}
