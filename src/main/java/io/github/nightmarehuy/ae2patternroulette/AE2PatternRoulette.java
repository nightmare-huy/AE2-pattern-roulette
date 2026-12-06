package io.github.nightmarehuy.ae2patternroulette;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(AE2PatternRoulette.MOD_ID)
public class AE2PatternRoulette {
    public static final String MOD_ID = "ae2patternroulette";
    public static final Logger LOGGER = LogUtils.getLogger();

    public AE2PatternRoulette(IEventBus modEventBus) {
        ModItems.ITEMS.register(modEventBus);
        ModCreativeTabs.CREATIVE_MODE_TABS.register(modEventBus);

        LOGGER.info("AE2 Pattern Roulette loaded: {} pattern packs registered", PatternPackType.values().length);
    }
}
