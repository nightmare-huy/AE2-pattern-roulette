package com.nightmarehuy.ae2patternroulette;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, AE2PatternRoulette.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + AE2PatternRoulette.MODID))
                    .icon(() -> ModItems.UNIVERSAL_PATTERN_PACK.get().getDefaultInstance())
                    .withTabsBefore(CreativeModeTabs.INGREDIENTS)
                    .displayItems((params, output) -> {
                        output.accept(ModItems.FURNACE_PATTERN_PACK.get());
                        output.accept(ModItems.MOLECULAR_PATTERN_PACK.get());
                        output.accept(ModItems.INSCRIBER_PATTERN_PACK.get());
                        output.accept(ModItems.CRUSHER_PATTERN_PACK.get());
                        output.accept(ModItems.UNIVERSAL_PATTERN_PACK.get());
                    })
                    .build());

    private ModCreativeTabs() {}

    public static void register(IEventBus modEventBus) {
        TABS.register(modEventBus);
    }
}
