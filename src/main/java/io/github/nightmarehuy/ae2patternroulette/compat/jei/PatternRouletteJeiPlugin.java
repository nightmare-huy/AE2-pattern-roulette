package io.github.nightmarehuy.ae2patternroulette.compat.jei;

import io.github.nightmarehuy.ae2patternroulette.AE2PatternRoulette;
import io.github.nightmarehuy.ae2patternroulette.ModItems;
import io.github.nightmarehuy.ae2patternroulette.PatternPackItem;
import io.github.nightmarehuy.ae2patternroulette.PatternPackType;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.minecraft.world.item.Item;

/**
 * Optional (soft) JEI integration.
 *
 * <p>This class is intentionally kept completely disconnected from the main
 * mod class: nothing in {@code AE2PatternRoulette} references it, and it is
 * only ever loaded by JEI itself (via the {@link JeiPlugin} annotation) when
 * JEI is actually installed. Without JEI the game simply never loads this
 * class, so there is no hard dependency on JEI at runtime - the mod runs
 * fine in packs that use EMI/REI or no item-list mod at all. (Tooltips on the
 * pack items themselves already describe the packs everywhere, JEI or not.)
 */
@JeiPlugin
public class PatternRouletteJeiPlugin implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(AE2PatternRoulette.MOD_ID, "jei_plugin");
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        addInfo(registration, ModItems.FURNACE_PATTERN_PACK, PatternPackType.FURNACE);
        addInfo(registration, ModItems.MOLECULAR_PATTERN_PACK, PatternPackType.MOLECULAR);
        addInfo(registration, ModItems.INSCRIBER_PATTERN_PACK, PatternPackType.INSCRIBER);
        addInfo(registration, ModItems.CRUSHER_PATTERN_PACK, PatternPackType.CRUSHER);
        addInfo(registration, ModItems.UNIVERSAL_PATTERN_PACK, PatternPackType.UNIVERSAL);
    }

    private void addInfo(
            IRecipeRegistration registration,
            DeferredHolder<Item, PatternPackItem> packItem,
            PatternPackType packType) {
        ItemStack stack = packItem.get().getDefaultInstance();
        registration.addItemStackInfo(
                stack,
                Component.translatable("tooltip." + AE2PatternRoulette.MOD_ID + ".drop_count"),
                Component.translatable(packType.getTooltipKey()));
    }
}
