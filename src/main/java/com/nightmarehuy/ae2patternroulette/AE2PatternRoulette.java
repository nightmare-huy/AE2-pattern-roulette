package com.nightmarehuy.ae2patternroulette;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(AE2PatternRoulette.MODID)
public final class AE2PatternRoulette {
    public static final String MODID = "ae2patternroulette";
    public static final Logger LOGGER = LogUtils.getLogger();

    public AE2PatternRoulette(IEventBus modEventBus) {
        ModItems.register(modEventBus);
        ModCreativeTabs.register(modEventBus);
        LOGGER.info("AE2: Pattern Roulette loaded");
    }
}
