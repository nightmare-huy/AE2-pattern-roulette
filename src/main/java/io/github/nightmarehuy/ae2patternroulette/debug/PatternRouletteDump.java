package io.github.nightmarehuy.ae2patternroulette.debug;

import java.util.List;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.GenericStack;
import appeng.crafting.pattern.AECraftingPattern;
import io.github.nightmarehuy.ae2patternroulette.AE2PatternRoulette;
import io.github.nightmarehuy.ae2patternroulette.PatternPackType;
import io.github.nightmarehuy.ae2patternroulette.service.PatternGeneratorService;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Diagnostic dump of what a pattern pack actually contains.
 *
 * <p>Disabled unless {@code -Dae2PatternRoulette.dump=true} is set. It rolls one
 * pack of every type and prints, for each produced pattern, the exact inputs,
 * outputs and (for crafting patterns) the 3x3 grid that AE2 would see. This is
 * how the documentation screenshots are generated from real game data instead
 * of hand-written examples.
 */
@EventBusSubscriber(modid = AE2PatternRoulette.MOD_ID)
public final class PatternRouletteDump {
    private static final Logger LOGGER = LoggerFactory.getLogger("PatternRouletteDump");

    public static final String ENABLE_PROPERTY = "DumpPatterns";

    private PatternRouletteDump() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!Boolean.getBoolean(AE2PatternRoulette.MOD_ID + "." + ENABLE_PROPERTY)) {
            return;
        }

        Level level = event.getServer().overworld();
        try {
            for (PatternPackType type : PatternPackType.values()) {
                dump(level, type);
            }
            LOGGER.info("DUMP-END");
        } catch (Throwable t) {
            LOGGER.error("DUMP-FAILED", t);
        }
        event.getServer().halt(false);
    }

    private static void dump(Level level, PatternPackType type) {
        List<ItemStack> patterns = PatternGeneratorService.generatePatterns(level, type, 20);
        LOGGER.info("DUMP-BEGIN type={} count={}", type, patterns.size());

        for (int i = 0; i < patterns.size(); i++) {
            ItemStack stack = patterns.get(i);
            IPatternDetails details = PatternDetailsHelper.decodePattern(stack, level);
            if (details == null) {
                LOGGER.info("DUMP pattern={} index={} UNDECODABLE", type, i);
                continue;
            }

            String kind = details instanceof AECraftingPattern ? "crafting" : "processing";
            String itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .getKey(stack.getItem()).toString();

            StringBuilder inputs = new StringBuilder();
            for (IPatternDetails.IInput input : details.getInputs()) {
                GenericStack[] possible = input.getPossibleInputs();
                if (possible.length == 0) {
                    continue;
                }
                if (inputs.length() > 0) {
                    inputs.append(", ");
                }
                inputs.append(id(possible[0]))
                        .append('x')
                        .append(possible[0].amount())
                        .append('[')
                        .append(possible.length)
                        .append(']');
            }

            StringBuilder outputs = new StringBuilder();
            for (GenericStack output : details.getOutputs()) {
                if (outputs.length() > 0) {
                    outputs.append(", ");
                }
                outputs.append(id(output)).append('x').append(output.amount());
            }

            String grid = "";
            if (details instanceof AECraftingPattern crafting) {
                StringBuilder gridBuilder = new StringBuilder();
                for (IPatternDetails.IInput input : crafting.getInputs()) {
                    GenericStack[] possible = input.getPossibleInputs();
                    gridBuilder.append(possible.length == 0 ? "-" : shortId(possible[0]));
                    gridBuilder.append('|');
                }
                grid = gridBuilder.toString();
            }

            LOGGER.info(
                    "DUMP pattern={} index={} kind={} item={} inputs={} outputs={} grid={}",
                    type, i, kind, itemId, inputs, outputs, grid);
        }

        LOGGER.info("DUMP-END-TYPE type={}", type);
    }

    private static String id(GenericStack stack) {
        return stack.what() == null ? "null" : stack.what().getId().toString();
    }

    private static String shortId(GenericStack stack) {
        if (stack.what() == null) {
            return "null";
        }
        String id = stack.what().getId().toString();
        return id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
    }
}
