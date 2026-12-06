package com.nightmarehuy.ae2patternroulette;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Single-use lootbox. Right-click: consumes one pack and instantly spawns 20-50 encoded patterns next to the player.
 * No GUI, no animation, no delay: the hand swing is suppressed by returning {@code consume}.
 */
public class PatternPackItem extends Item {
    private final PatternPackType packType;

    public PatternPackItem(PatternPackType packType, Properties properties) {
        super(properties.stacksTo(64));
        this.packType = packType;
    }

    public PatternPackType getPackType() {
        return packType;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.consume(stack);
        }

        stack.shrink(1);

        List<ItemStack> patterns = PatternGeneratorService.generate(serverLevel, packType);
        Vec3 dropPos = new Vec3(player.getX(), player.getY() + 0.1, player.getZ());
        for (ItemStack pattern : patterns) {
            ItemEntity entity = new ItemEntity(serverLevel, dropPos.x, dropPos.y, dropPos.z, pattern);
            entity.setDeltaMovement(Vec3.ZERO);
            entity.setPickUpDelay(0);
            serverLevel.addFreshEntity(entity);
        }

        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip,
            TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip." + AE2PatternRoulette.MODID + ".drop",
                PatternPackType.MIN_PATTERNS, PatternPackType.MAX_PATTERNS).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip." + AE2PatternRoulette.MODID + ".type." + packType.getTypeKey())
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip." + AE2PatternRoulette.MODID + ".rightclick")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
