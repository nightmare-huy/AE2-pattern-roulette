package io.github.nightmarehuy.ae2patternroulette;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(BuiltInRegistries.CREATIVE_MODE_TAB, AE2PatternRoulette.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> AE2_PATTERN_ROULETTE_TAB =
            CREATIVE_MODE_TABS.register(
                    "ae2_pattern_roulette",
                    () -> CreativeModeTab.builder()
                            .title(Component.translatable("itemGroup." + AE2PatternRoulette.MOD_ID))
                            .icon(() -> ModItems.UNIVERSAL_PATTERN_PACK.get().getDefaultInstance())
                            .displayItems(
                                    (parameters, output) -> {
                                        output.accept(ModItems.FURNACE_PATTERN_PACK.get());
                                        output.accept(ModItems.MOLECULAR_PATTERN_PACK.get());
                                        output.accept(ModItems.INSCRIBER_PATTERN_PACK.get());
                                        output.accept(ModItems.CRUSHER_PATTERN_PACK.get());
                                        output.accept(ModItems.UNIVERSAL_PATTERN_PACK.get());
                                    })
                            .build());

    private ModCreativeTabs() {
    }
}
