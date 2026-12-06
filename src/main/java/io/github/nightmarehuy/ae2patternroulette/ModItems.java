package io.github.nightmarehuy.ae2patternroulette;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(BuiltInRegistries.ITEM, AE2PatternRoulette.MOD_ID);

    public static final DeferredHolder<Item, PatternPackItem> FURNACE_PATTERN_PACK = ITEMS.register(
            "furnace_pattern_pack",
            () -> new PatternPackItem(new Item.Properties(), PatternPackType.FURNACE));

    public static final DeferredHolder<Item, PatternPackItem> MOLECULAR_PATTERN_PACK = ITEMS.register(
            "molecular_pattern_pack",
            () -> new PatternPackItem(new Item.Properties(), PatternPackType.MOLECULAR));

    public static final DeferredHolder<Item, PatternPackItem> INSCRIBER_PATTERN_PACK = ITEMS.register(
            "inscriber_pattern_pack",
            () -> new PatternPackItem(new Item.Properties(), PatternPackType.INSCRIBER));

    public static final DeferredHolder<Item, PatternPackItem> CRUSHER_PATTERN_PACK = ITEMS.register(
            "crusher_pattern_pack",
            () -> new PatternPackItem(new Item.Properties(), PatternPackType.CRUSHER));

    public static final DeferredHolder<Item, PatternPackItem> UNIVERSAL_PATTERN_PACK = ITEMS.register(
            "universal_pattern_pack",
            () -> new PatternPackItem(new Item.Properties(), PatternPackType.UNIVERSAL));

    private ModItems() {
    }
}
