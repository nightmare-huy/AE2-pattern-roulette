package io.github.nightmarehuy.ae2patternroulette.debug;

import java.util.List;

import appeng.api.crafting.PatternDetailsHelper;
import com.mojang.logging.LogUtils;
import io.github.nightmarehuy.ae2patternroulette.AE2PatternRoulette;
import io.github.nightmarehuy.ae2patternroulette.PatternPackType;
import io.github.nightmarehuy.ae2patternroulette.service.PatternGeneratorService;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.Logger;

/**
 * Optional in-game self-test, executed once when a dedicated server finishes
 * starting.
 *
 * <p>Its whole purpose is to make the GitHub Actions build a <em>runtime</em>
 * test instead of a pure compile check: the CI job launches a real NeoForge
 * dedicated server with AE2 installed and this self-test verifies that the
 * recipe pools of a real, fully loaded modpack are actually usable and that
 * every pack type can encode patterns that AE2 can decode again.
 *
 * <p>It is deliberately free of any fake player or world manipulation, so it
 * cannot corrupt a world: it only reads the recipe manager and encodes
 * patterns into item stacks in memory.
 *
 * <p>Guards, in order:
 * <ol>
 *   <li>Disabled by default: only runs with {@code -Dae2patternroulette.selfTest=true}.</li>
 *   <li>Only runs on a dedicated server (never in a single-player world).</li>
 *   <li>Requires AE2 to be present.</li>
 *   <li>A failing assertion throws on the server thread, which fails the
 *       server startup and therefore the Gradle/CI job.</li>
 * </ol>
 */
@EventBusSubscriber(modid = AE2PatternRoulette.MOD_ID)
public final class PatternRouletteSelfTest {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** System property that enables the self-test. */
    public static final String ENABLE_PROPERTY = "ae2patternroulette.selfTest";

    private static final int SAMPLES_PER_POOL = 120;

    private PatternRouletteSelfTest() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!Boolean.getBoolean(ENABLE_PROPERTY)) {
            return;
        }

        MinecraftServer server = event.getServer();
        try {
            if (!server.isDedicatedServer()) {
                LOGGER.info("[SelfTest] Skipping: not a dedicated server");
                return;
            }
            if (!isAe2Loaded()) {
                LOGGER.warn("[SelfTest] Skipping: AE2 is not loaded");
                return;
            }

            LOGGER.info("[SelfTest] === AE2 Pattern Roulette self-test starting ===");
            run(server);
            LOGGER.info("[SelfTest] === AE2 Pattern Roulette self-test PASSED ===");
            LOGGER.info("[SelfTest] stopping the server");
            server.halt(false);
        } catch (Throwable t) {
            LOGGER.error("[SelfTest] === AE2 Pattern Roulette self-test FAILED ===", t);
            // A non-zero exit code makes ./gradlew runServer fail the CI job.
            Runtime.getRuntime().halt(2);
        }
    }

    private static void run(MinecraftServer server) {
        Level level = server.overworld();
        check(level != null, "overworld level is missing");

        // --- 1. Recipe pools -------------------------------------------------
        PatternGeneratorService.Report report = PatternGeneratorService.selfTest(level, SAMPLES_PER_POOL);
        LOGGER.info("[SelfTest] recipe pools: {}", report.summary());

        check(report.hasAnyPool(), "every recipe pool is empty - recipe lookup is broken");
        check(report.hasAnyEncodable(), "no recipe could be encoded into an AE2 pattern");

        PatternGeneratorService.PoolReport crafting =
                report.pools().get(PatternGeneratorService.Category.CRAFTING);
        check(crafting != null && crafting.total() > 0, "crafting pool is empty");
        check(crafting.encoded() > 0, "no crafting pattern could be encoded");

        PatternGeneratorService.PoolReport furnace =
                report.pools().get(PatternGeneratorService.Category.FURNACE);
        check(furnace != null && furnace.total() > 0, "furnace pool is empty after filtering");
        check(furnace.encoded() > 0, "no furnace processing pattern could be encoded");

        PatternGeneratorService.PoolReport inscriber =
                report.pools().get(PatternGeneratorService.Category.INSCRIBER);
        check(inscriber != null && inscriber.total() > 0, "inscriber pool is empty - ae2:inscriber type not found");
        check(inscriber.encoded() > 0, "no inscriber processing pattern could be encoded");

        // The crusher pool depends on which optional mods are installed, so it is
        // only required to be encodable when it is not empty.
        PatternGeneratorService.PoolReport crusher =
                report.pools().get(PatternGeneratorService.Category.CRUSHER);
        if (crusher != null && crusher.total() > 0) {
            check(crusher.encoded() > 0, "crusher pool is non-empty but nothing could be encoded");
        }

        // --- 2. Every pack type produces 20-50 decodable patterns -----------
        for (PatternPackType type : PatternPackType.values()) {
            List<ItemStack> generated = PatternGeneratorService.generatePatterns(level, type, 20);

            check(!generated.isEmpty(), "pack " + type + " produced no patterns at all");
            check(
                    generated.size() >= 20 && generated.size() <= 50,
                    "pack " + type + " produced " + generated.size() + " patterns, expected 20..50");

            int decodable = 0;
            for (ItemStack stack : generated) {
                if (PatternDetailsHelper.decodePattern(stack, level) != null) {
                    decodable = decodable + 1;
                }
            }
            check(
                    decodable == generated.size(),
                    "pack " + type + " produced " + (generated.size() - decodable)
                            + " patterns that AE2 cannot decode");
            LOGGER.info("[SelfTest] {} ok: {} patterns, all decodable", type, generated.size());
        }

        // --- 3. Randomness ----------------------------------------------------
        verifyRandomness(level);
    }

    private static void verifyRandomness(Level level) {
        // Two independent draws must not be identical, otherwise the shuffle or
        // the category balancing is not actually random.
        List<ItemStack> first = PatternGeneratorService.generatePatterns(level, PatternPackType.UNIVERSAL, 30);
        List<ItemStack> second = PatternGeneratorService.generatePatterns(level, PatternPackType.UNIVERSAL, 30);
        check(first.size() == 30 && second.size() == 30, "universal pack did not produce 30 patterns");

        boolean differs = false;
        for (int i = 0; i < first.size(); i++) {
            if (!ItemStack.isSameItem(first.get(i), second.get(i))) {
                differs = true;
                break;
            }
        }
        check(differs, "two universal pack openings produced identical results - randomness is broken");
        LOGGER.info("[SelfTest] randomness ok");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static boolean isAe2Loaded() {
        ResourceLocation blank = ResourceLocation.fromNamespaceAndPath("ae2", "blank_pattern");
        return BuiltInRegistries.ITEM.containsKey(blank);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("[SelfTest] " + message);
        }
        LOGGER.info("[SelfTest] ok: {}", message);
    }
}
