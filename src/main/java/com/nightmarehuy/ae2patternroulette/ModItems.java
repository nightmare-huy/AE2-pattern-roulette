package com.nightmarehuy.ae2patternroulette;

import net.minecraft.world.item.Item;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(AE2PatternRoulette.MODID);

    public static final DeferredItem<Item> FURNACE_PATTERN_PACK = register(PatternPackType.FURNACE);
    public static final DeferredItem<Item> MOLECULAR_PATTERN_PACK = register(PatternPackType.MOLECULAR);
    public static final DeferredItem<Item> INSCRIBER_PATTERN_PACK = register(PatternPackType.INSCRIBER);
    public static final DeferredItem<Item> CRUSHER_PATTERN_PACK = register(PatternPackType.CRUSHER);
    public static final DeferredItem<Item> UNIVERSAL_PATTERN_PACK = register(PatternPackType.UNIVERSAL);

    private ModItems() {}

    private static DeferredItem<Item> register(PatternPackType type) {
        return ITEMS.registerItem(type.getItemId(), props -> new PatternPackItem(type, props));
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}
