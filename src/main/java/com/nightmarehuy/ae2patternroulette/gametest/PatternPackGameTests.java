package com.nightmarehuy.ae2patternroulette.gametest;

import java.util.List;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import appeng.api.crafting.PatternDetailsHelper;

import com.nightmarehuy.ae2patternroulette.AE2PatternRoulette;
import com.nightmarehuy.ae2patternroulette.PatternGeneratorService;
import com.nightmarehuy.ae2patternroulette.PatternPackType;

/**
 * Runs inside a real dedicated server with AE2 and the real recipe set (see the {@code gameTestServer} run and the
 * CI workflow). Checks drop counts and that every drop is a valid, decodable AE2 pattern.
 */
@GameTestHolder(AE2PatternRoulette.MODID)
@PrefixGameTestTemplate(false)
public final class PatternPackGameTests {
    // Structure template name is resolved inside the @GameTestHolder namespace.
    private static final String TEMPLATE = "empty";

    private PatternPackGameTests() {}

    @GameTest(template = TEMPLATE)
    public static void furnacePackDropsValidPatterns(GameTestHelper helper) {
        checkPack(helper, PatternPackType.FURNACE, true);
    }

    @GameTest(template = TEMPLATE)
    public static void molecularPackDropsValidPatterns(GameTestHelper helper) {
        checkPack(helper, PatternPackType.MOLECULAR, true);
    }

    @GameTest(template = TEMPLATE)
    public static void inscriberPackDropsValidPatterns(GameTestHelper helper) {
        // Small pool in vanilla AE2 -> exercises ALLOW_DUPLICATES_IF_POOL_SMALL.
        checkPack(helper, PatternPackType.INSCRIBER, true);
    }

    @GameTest(template = TEMPLATE)
    public static void crusherPackDropsOrIsEmptyWithoutMods(GameTestHelper helper) {
        // Mekanism/EnderIO/etc. are absent in the test run: the pool may be empty, which must not crash.
        checkPack(helper, PatternPackType.CRUSHER, false);
    }

    @GameTest(template = TEMPLATE)
    public static void universalPackDropsValidPatterns(GameTestHelper helper) {
        checkPack(helper, PatternPackType.UNIVERSAL, true);
    }

    private static void checkPack(GameTestHelper helper, PatternPackType type, boolean requireNonEmpty) {
        ServerLevel level = helper.getLevel();
        List<ItemStack> patterns = PatternGeneratorService.generate(level, type);
        AE2PatternRoulette.LOGGER.info("GAMETEST_RESULT pack={} dropped={}", type, patterns.size());

        if (requireNonEmpty) {
            helper.assertTrue(!patterns.isEmpty(), "Pack " + type + " produced no patterns");
        }
        if (!patterns.isEmpty()) {
            helper.assertTrue(patterns.size() >= PatternPackType.MIN_PATTERNS
                    && patterns.size() <= PatternPackType.MAX_PATTERNS,
                    "Pack " + type + " dropped " + patterns.size() + " patterns, expected 20..50");
        }
        for (ItemStack pattern : patterns) {
            helper.assertTrue(PatternDetailsHelper.isEncodedPattern(pattern),
                    "Pack " + type + " dropped a non-pattern item: " + pattern);
            helper.assertTrue(PatternDetailsHelper.decodePattern(pattern, level) != null,
                    "Pack " + type + " dropped an undecodable pattern: " + pattern);
        }
        helper.succeed();
    }
}
