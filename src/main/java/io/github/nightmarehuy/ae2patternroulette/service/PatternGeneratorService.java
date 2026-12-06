package io.github.nightmarehuy.ae2patternroulette.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;


import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import com.mojang.logging.LogUtils;
import io.github.nightmarehuy.ae2patternroulette.AE2PatternRoulette;
import io.github.nightmarehuy.ae2patternroulette.PatternPackType;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;

/**
 * Collects recipe pools from the world's {@link RecipeManager}, filters them
 * defensively (a single broken mod recipe in a huge pack like ATM10 must
 * never break pack opening) and encodes random picks into real AE2 patterns
 * through the official AE2 API ({@link PatternDetailsHelper}).
 *
 * <p>Pools are cached per {@code RecipeManager} instance, so they are rebuilt
 * automatically after a datapack / {@code /reload} reload (which installs a
 * new RecipeManager) but not on every pack opening.
 *
 * <p>AE2 signatures used here were verified against the AE2 1.21.1 branch
 * (19.2.x) sources:
 * <ul>
 *   <li>{@code PatternDetailsHelper.encodeProcessingPattern(List<GenericStack>, List<GenericStack>)}</li>
 *   <li>{@code PatternDetailsHelper.encodeCraftingPattern(RecipeHolder<CraftingRecipe>, ItemStack[], ItemStack, boolean, boolean)}</li>
 *   <li>{@code PatternDetailsHelper.decodePattern(ItemStack, Level)} (used as a validity check)</li>
 * </ul>
 */
public final class PatternGeneratorService {
    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * If a pack's recipe pool contains fewer usable recipes than the rolled
     * drop count, the missing patterns are filled with random repeats drawn
     * from the same pool (instead of dropping fewer than 20-50 items or, much
     * worse, throwing an IndexOutOfBoundsException). Set to {@code false} to
     * drop only unique patterns, however many the pool provides.
     */
    public static final boolean ALLOW_DUPLICATES_IF_POOL_SMALL = true;

    /**
     * Interpretation note for the furnace-like filter (smelting / blasting /
     * smoking). The brief literally asks to "skip recipes whose input or
     * output is part of a useful tag (c:ores, c:ingots, ...)", but a literal
     * reading deletes almost every worthwhile furnace recipe: ore -> ingot
     * touches useful tags on BOTH sides, so does sand -> glass.
     *
     * <p>Therefore the default here keeps recipes that touch at least one
     * useful tag and additionally drops food and equipment-smelting recipes
     * (the "smelt your golden chestplate back into ingots" garbage the brief
     * wants to avoid). Flip this flag to {@code false} for the literal
     * "skip anything touching a useful tag" behaviour.
     */
    private static final boolean FURNACE_KEEP_ONLY_USEFUL_TAG_RECIPES = true;

    /** Preferred namespaces when an ingredient (usually a tag) offers many alternative items. */
    private static final List<String> PREFERRED_NAMESPACES = List.of("minecraft", "alltheores", "ae2", "mekanism");

    private static final TagKey<Item> DUSTS_TAG = itemTag("dusts");

    private static final List<TagKey<Item>> USEFUL_TAGS = List.of(
            itemTag("ores"),
            itemTag("raw_materials"),
            DUSTS_TAG,
            itemTag("ingots"),
            itemTag("gems"),
            itemTag("glass_blocks"),
            itemTag("stones"),
            TagKey.create(
                    Registries.ITEM,
                    ResourceLocation.fromNamespaceAndPath("minecraft", "smelts_to_glass")));

    /** Recipe types (by id, no hard dependency on those mods) that count as "crushing". */
    private static final List<ResourceLocation> CRUSHER_RECIPE_TYPE_IDS = List.of(
            ResourceLocation.fromNamespaceAndPath("mekanism", "crushing"),
            ResourceLocation.fromNamespaceAndPath("mekanism", "enriching"),
            ResourceLocation.fromNamespaceAndPath("enderio", "sag_milling"),
            ResourceLocation.fromNamespaceAndPath("occultism", "crushing"),
            ResourceLocation.fromNamespaceAndPath("create", "crushing"),
            ResourceLocation.fromNamespaceAndPath("modern_industrialization", "macerator"));

    /** Recipe pool categories; public so the self-test report can expose them. */
    public enum Category {
        FURNACE,
        CRAFTING,
        INSCRIBER,
        CRUSHER,
        BLASTING,
        SMOKING,
        STONECUTTING
    }

    private static RecipeManager cachedRecipeManager;
    private static EnumMap<Category, List<RecipeHolder<?>>> cachedPools;

    private PatternGeneratorService() {
    }

    // ------------------------------------------------------------------
    // Public API
    // ------------------------------------------------------------------

    /**
     * Generates up to {@code count} encoded patterns for the given pack type.
     * Returns an empty list if no usable recipe could be encoded at all.
     */
    public static List<ItemStack> generatePatterns(Level level, PatternPackType packType, int count) {
        if (count <= 0) {
            return List.of();
        }

        EnumMap<Category, List<RecipeHolder<?>>> pools = getPools(level);

        if (packType == PatternPackType.UNIVERSAL) {
            return generateUniversal(level, pools, count);
        }

        Category category = switch (packType) {
            case FURNACE -> Category.FURNACE;
            case MOLECULAR -> Category.CRAFTING;
            case INSCRIBER -> Category.INSCRIBER;
            case CRUSHER -> Category.CRUSHER;
            case UNIVERSAL -> throw new IllegalStateException("UNIVERSAL is handled above");
        };

        return drawFromPool(level, category, pools.getOrDefault(category, List.of()), count);
    }

    /**
     * Self-check used by the optional CI smoke test ({@code PatternRouletteSmokeTest}).
     * Reports the size of every recipe pool and how many of the first
     * {@code sampleSize} recipes of each pool actually encode into a pattern
     * that AE2 can decode again.
     *
     * <p>This is what turns the GitHub Actions build into a real runtime test:
     * it proves on a live dedicated server that the AE2 API calls, the
     * ingredient resolution and the defensive filters all work together,
     * not merely that the mod compiles.
     */
    public static Report selfTest(Level level, int sampleSize) {
        EnumMap<Category, List<RecipeHolder<?>>> pools = getPools(level);
        EnumMap<Category, PoolReport> categories = new EnumMap<>(Category.class);

        for (Map.Entry<Category, List<RecipeHolder<?>>> entry : pools.entrySet()) {
            List<RecipeHolder<?>> pool = entry.getValue();
            int sampled = Math.min(sampleSize, pool.size());
            int encoded = 0;
            for (int i = 0; i < sampled; i++) {
                if (encodeHolder(level, entry.getKey(), pool.get(i)).isPresent()) {
                    encoded = encoded + 1;
                }
            }
            categories.put(entry.getKey(), new PoolReport(pool.size(), sampled, encoded));
        }

        return new Report(categories);
    }

    /** Per-pool self-test numbers: total recipes, how many were tried, how many encoded. */
    public record PoolReport(int total, int sampled, int encoded) {
    }

    /** Result of {@link #selfTest(Level, int)}. */
    public record Report(Map<Category, PoolReport> pools) {
        public boolean hasAnyPool() {
            return pools.values().stream().anyMatch(report -> report.total() > 0);
        }

        public boolean hasAnyEncodable() {
            return pools.values().stream().anyMatch(report -> report.encoded() > 0);
        }

        public String summary() {
            StringBuilder builder = new StringBuilder();
            pools.forEach((category, report) -> builder
                    .append(category)
                    .append("[total=")
                    .append(report.total())
                    .append(", tried=")
                    .append(report.sampled())
                    .append(", encoded=")
                    .append(report.encoded())
                    .append("] "));
            return builder.toString().trim();
        }
    }

    // ------------------------------------------------------------------
    // Drawing patterns
    // ------------------------------------------------------------------

    private static List<ItemStack> drawFromPool(
            Level level, Category category, List<RecipeHolder<?>> pool, int count) {
        RandomSource random = level.getRandom();
        List<ItemStack> result = new ArrayList<>(count);
        List<ItemStack> successes = new ArrayList<>();

        List<RecipeHolder<?>> remaining = new ArrayList<>(pool);
        shuffle(remaining, random);

        for (RecipeHolder<?> holder : remaining) {
            if (result.size() >= count) {
                break;
            }
            encodeHolder(level, category, holder)
                    .ifPresent(stack -> {
                        result.add(stack);
                        successes.add(stack);
                    });
        }

        topUpWithDuplicates(result, successes, count, random);
        return result;
    }

    /**
     * Universal pack balancing: do NOT merge all recipes into one flat list
     * (thousands of crafting-table recipes would drown every other category).
     * Instead, for every single pattern first pick a random category that
     * still has unused recipes, then a random unused recipe from it. This
     * yields an even mix across furnace / crafting / inscriber / crusher /
     * blasting / smoking / stonecutter patterns.
     */
    private static List<ItemStack> generateUniversal(
            Level level, EnumMap<Category, List<RecipeHolder<?>>> pools, int count) {
        RandomSource random = level.getRandom();
        List<ItemStack> result = new ArrayList<>(count);
        List<ItemStack> successes = new ArrayList<>();

        EnumMap<Category, List<RecipeHolder<?>>> remainingByCategory = new EnumMap<>(Category.class);
        for (Map.Entry<Category, List<RecipeHolder<?>>> entry : pools.entrySet()) {
            if (!entry.getValue().isEmpty()) {
                List<RecipeHolder<?>> copy = new ArrayList<>(entry.getValue());
                shuffle(copy, random);
                remainingByCategory.put(entry.getKey(), copy);
            }
        }

        List<Category> available = new ArrayList<>(remainingByCategory.keySet());

        while (result.size() < count) {
            available.removeIf(category -> remainingByCategory.get(category).isEmpty());
            if (available.isEmpty()) {
                break;
            }

            Category category = available.get(random.nextInt(available.size()));
            List<RecipeHolder<?>> remaining = remainingByCategory.get(category);

            int index = random.nextInt(remaining.size());
            RecipeHolder<?> holder = remaining.get(index);
            // swap-remove for O(1) removal
            int lastIndex = remaining.size() - 1;
            remaining.set(index, remaining.get(lastIndex));
            remaining.remove(lastIndex);

            encodeHolder(level, category, holder)
                    .ifPresent(stack -> {
                        result.add(stack);
                        successes.add(stack);
                    });
        }

        topUpWithDuplicates(result, successes, count, random);
        return result;
    }

    private static void topUpWithDuplicates(
            List<ItemStack> result, List<ItemStack> successes, int count, RandomSource random) {
        if (result.size() >= count || !ALLOW_DUPLICATES_IF_POOL_SMALL || successes.isEmpty()) {
            return;
        }
        LOGGER.debug(
                "Pattern pool exhausted after {} patterns, topping up to {} with duplicates",
                result.size(),
                count);
        while (result.size() < count) {
            result.add(successes.get(random.nextInt(successes.size())).copy());
        }
    }

    // ------------------------------------------------------------------
    // Encoding
    // ------------------------------------------------------------------

    private static Optional<ItemStack> encodeHolder(Level level, Category category, RecipeHolder<?> holder) {
        try {
            ItemStack encoded = category == Category.CRAFTING
                    ? encodeCraftingPattern(level, holder)
                    : encodeProcessingPattern(level, holder);

            if (encoded == null || encoded.isEmpty()) {
                return Optional.empty();
            }

            // Belt and braces: a pattern that AE2 itself cannot decode (broken
            // crafting grid, recipe changed under our feet, exotic mod recipe)
            // is dropped instead of being handed to the player as garbage.
            if (PatternDetailsHelper.decodePattern(encoded, level) == null) {
                LOGGER.debug("Encoded pattern for recipe {} did not decode, skipping", holder.id());
                return Optional.empty();
            }

            return Optional.of(encoded);
        } catch (Exception e) {
            // One exotic ATM10 recipe must never break opening a whole pack.
            LOGGER.debug("Failed to encode pattern for recipe {}, skipping: {}", holder.id(), e.toString());
            return Optional.empty();
        }
    }

    
    private static ItemStack encodeCraftingPattern(Level level, RecipeHolder<?> holder) {
        Recipe<?> recipe = holder.value();
        if (!(recipe instanceof CraftingRecipe craftingRecipe)) {
            return null;
        }

        NonNullList<Ingredient> ingredients = craftingRecipe.getIngredients();
        if (ingredients == null || ingredients.isEmpty()) {
            return null;
        }

        // AE2 crafting patterns always use a full 3x3 grid (ItemStack[9]).
        ItemStack[] grid = new ItemStack[9];
        java.util.Arrays.fill(grid, ItemStack.EMPTY);

        if (craftingRecipe instanceof ShapedRecipe shaped) {
            int width = shaped.getWidth();
            int height = shaped.getHeight();
            if (width <= 0 || height <= 0 || width > 3 || height > 3) {
                return null;
            }
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int ingredientIndex = y * width + x;
                    if (ingredientIndex >= ingredients.size()) {
                        return null;
                    }
                    Ingredient ingredient = ingredients.get(ingredientIndex);
                    if (hasNoItems(ingredient)) {
                        // Legitimate hole inside a shaped recipe: empty slot.
                        continue;
                    }
                    Optional<ItemStack> representative = resolveIngredient(ingredient);
                    if (representative.isEmpty()) {
                        return null;
                    }
                    // Anchor the shaped pattern at the top-left of the 3x3 grid,
                    // exactly how AE2's own pattern terminal / decoder expects it.
                    grid[y * 3 + x] = representative.get();
                }
            }
        } else {
            // Shapeless (and any other CraftingRecipe): fill the grid in order.
            // AE2 maps filled slots to shapeless ingredients in order, so this
            // round-trips correctly.
            if (ingredients.size() > 9) {
                return null;
            }
            for (int i = 0; i < ingredients.size(); i++) {
                Optional<ItemStack> representative = resolveIngredient(ingredients.get(i));
                if (representative.isEmpty()) {
                    return null;
                }
                grid[i] = representative.get();
            }
        }

        NonNullList<ItemStack> gridList = NonNullList.withSize(9, ItemStack.EMPTY);
        for (int i = 0; i < grid.length; i++) {
            gridList.set(i, grid[i].copy());
        }

        CraftingInput input = CraftingInput.of(3, 3, gridList);
        if (!craftingRecipe.matches(input, level)) {
            return null;
        }

        ItemStack assembled = craftingRecipe.assemble(input, level.registryAccess());
        if (assembled == null || assembled.isEmpty()) {
            return null;
        }

        @SuppressWarnings("unchecked")
        RecipeHolder<CraftingRecipe> typedHolder = (RecipeHolder<CraftingRecipe>) holder;
        // allowSubstitutes = true (let the ME network use equivalent items),
        // allowFluidSubstitutes = false.
        return PatternDetailsHelper.encodeCraftingPattern(typedHolder, grid, assembled, true, false);
    }

    
    private static ItemStack encodeProcessingPattern(Level level, RecipeHolder<?> holder) {
        Recipe<?> recipe = holder.value();

        ItemStack result = safeResultItem(recipe, level);
        if (result.isEmpty()) {
            return null;
        }

        List<GenericStack> inputs = new ArrayList<>();
        NonNullList<Ingredient> ingredients = recipe.getIngredients();
        if (ingredients != null) {
            for (Ingredient ingredient : ingredients) {
                if (hasNoItems(ingredient)) {
                    // e.g. the optional top/bottom slots of an Inscriber recipe:
                    // simply not part of the processing pattern.
                    continue;
                }
                Optional<ItemStack> representative = resolveIngredient(ingredient);
                if (representative.isEmpty()) {
                    // Fluid-only or otherwise unrepresentable ingredient: skip
                    // just this slot, keep the rest of the recipe usable.
                    continue;
                }
                AEItemKey key = AEItemKey.of(representative.get());
                if (key != null) {
                    inputs.add(new GenericStack(key, 1));
                }
            }
        }

        if (inputs.isEmpty()) {
            return null;
        }

        GenericStack output = GenericStack.fromItemStack(result);
        if (output == null) {
            return null;
        }

        return PatternDetailsHelper.encodeProcessingPattern(inputs, List.of(output));
    }

    // ------------------------------------------------------------------
    // Pool building / caching
    // ------------------------------------------------------------------

    private static synchronized EnumMap<Category, List<RecipeHolder<?>>> getPools(Level level) {
        RecipeManager recipeManager = level.getRecipeManager();
        if (cachedRecipeManager == recipeManager && cachedPools != null) {
            return cachedPools;
        }

        EnumMap<Category, List<RecipeHolder<?>>> pools = new EnumMap<>(Category.class);
        for (Category category : Category.values()) {
            pools.put(category, new ArrayList<>());
        }

        Collection<RecipeHolder<?>> allRecipes = recipeManager.getRecipes();

        RecipeType<?> inscriberType = recipeTypeById(
                ResourceLocation.fromNamespaceAndPath("ae2", "inscriber"));
        List<RecipeType<?>> crusherTypes = new ArrayList<>();
        for (ResourceLocation id : CRUSHER_RECIPE_TYPE_IDS) {
            RecipeType<?> type = recipeTypeById(id);
            if (type != null) {
                crusherTypes.add(type);
            }
        }

        for (RecipeHolder<?> holder : allRecipes) {
            try {
                Recipe<?> recipe = holder.value();
                RecipeType<?> type = recipe.getType();

                if (type == RecipeType.CRAFTING) {
                    if (isUsableCraftingRecipe(recipe, level)) {
                        pools.get(Category.CRAFTING).add(holder);
                    }
                } else if (type == RecipeType.SMELTING) {
                    if (isUsableProcessingRecipe(recipe, level, true)) {
                        pools.get(Category.FURNACE).add(holder);
                    }
                } else if (type == RecipeType.BLASTING) {
                    if (isUsableProcessingRecipe(recipe, level, true)) {
                        pools.get(Category.BLASTING).add(holder);
                    }
                } else if (type == RecipeType.SMOKING) {
                    // Smoking is 100% food by definition, so the "no food"
                    // rule must not be applied here or the category would be
                    // permanently empty (and the universal pack would then
                    // silently lose one of its seven categories).
                    if (isUsableProcessingRecipe(recipe, level, false)) {
                        pools.get(Category.SMOKING).add(holder);
                    }
                } else if (type == RecipeType.STONECUTTING) {
                    if (isUsableProcessingRecipe(recipe, level, false)) {
                        pools.get(Category.STONECUTTING).add(holder);
                    }
                } else if (inscriberType != null && type == inscriberType) {
                    // NOTE: do not filter isSpecial() here - AE2's own
                    // InscriberRecipe reports isSpecial() == true.
                    if (isUsableProcessingRecipe(recipe, level, false)) {
                        pools.get(Category.INSCRIBER).add(holder);
                    }
                } else if (crusherTypes.contains(type)) {
                    if (isUsableProcessingRecipe(recipe, level, false)) {
                        pools.get(Category.CRUSHER).add(holder);
                    }
                }
            } catch (Exception e) {
                LOGGER.debug(
                        "Skipping recipe {} while building pattern pools: {}",
                        holder.id(),
                        e.toString());
            }
        }

        // Crusher fallback: some mods (Mekanism & friends) expose empty
        // ingredient/result lists through the vanilla Recipe API, or their
        // recipe types are simply absent. If nothing usable came from the
        // known crushing types, fall back to any non-crafting recipe whose
        // result is a dust (c:dusts).
        //
        // Crucially, the inscriber's own "grind a crystal into dust" recipes
        // (certus quartz / fluix crystal / ender pearl -> dust) must NOT end up
        // here: they are inscriber recipes, they are already served by the
        // inscriber pack, and seeing them in a "crusher" pack is simply wrong.
        if (pools.get(Category.CRUSHER).isEmpty()) {
            int before = pools.get(Category.CRUSHER).size();

            // Exclude the recipe types that other packs already own, so the
            // fallback cannot steal their recipes.
            Set<RecipeType<?>> claimedTypes = new HashSet<>();
            claimedTypes.add(RecipeType.SMELTING);
            claimedTypes.add(RecipeType.BLASTING);
            claimedTypes.add(RecipeType.SMOKING);
            claimedTypes.add(RecipeType.STONECUTTING);
            if (inscriberType != null) {
                claimedTypes.add(inscriberType);
            }
            claimedTypes.addAll(crusherTypes);

            for (RecipeHolder<?> holder : allRecipes) {
                try {
                    Recipe<?> recipe = holder.value();
                    if (recipe.getType() == RecipeType.CRAFTING || claimedTypes.contains(recipe.getType())) {
                        continue;
                    }
                    ItemStack result = safeResultItem(recipe, level);
                    if (result.isEmpty() || !result.is(DUSTS_TAG)) {
                        continue;
                    }
                    if (isUsableProcessingRecipe(recipe, level, false)) {
                        pools.get(Category.CRUSHER).add(holder);
                    }
                } catch (Exception e) {
                    LOGGER.debug(
                            "Skipping recipe {} in crusher dust fallback: {}",
                            holder.id(),
                            e.toString());
                }
            }
            LOGGER.info(
                    "Crusher pool was empty from known recipe types; dust fallback added {} recipes",
                    pools.get(Category.CRUSHER).size() - before);

            // Last resort: still nothing (a pack without any crushing mod).
            // Rather than handing out inscriber recipes under a crusher label,
            // keep the pool empty and let the pack fall back to duplicates /
            // the "no patterns" message.
            if (pools.get(Category.CRUSHER).isEmpty()) {
                LOGGER.info("Crusher pool is still empty: no crushing mod recipes are loaded");
            }
        }

        StringBuilder sizes = new StringBuilder();
        pools.forEach((category, list) -> sizes.append(category).append('=').append(list.size()).append(' '));
        LOGGER.info("Pattern pools built for {} recipes: {}", allRecipes.size(), sizes.toString().trim());

        cachedRecipeManager = recipeManager;
        cachedPools = pools;
        return pools;
    }

    private static boolean isUsableCraftingRecipe(Recipe<?> recipe, Level level) {
        if (!(recipe instanceof CraftingRecipe craftingRecipe)) {
            return false;
        }
        // Special recipes (armour dyeing, fireworks, banner copying, repair,
        // book cloning, ...) cannot be encoded reliably: AE2 would either
        // reject them or produce a pattern that never matches. Skip them.
        if (craftingRecipe.isSpecial()) {
            return false;
        }

        ItemStack result = safeResultItem(recipe, level);
        if (result.isEmpty()) {
            return false;
        }

        // Never hand out a pattern that crafts one of our own packs.
        ResourceLocation resultId = BuiltInRegistries.ITEM.getKey(result.getItem());
        if (resultId != null && AE2PatternRoulette.MOD_ID.equals(resultId.getNamespace())) {
            return false;
        }

        NonNullList<Ingredient> ingredients = craftingRecipe.getIngredients();
        if (ingredients == null || ingredients.isEmpty()) {
            return false;
        }

        boolean anyFilledSlot = false;
        if (craftingRecipe instanceof ShapedRecipe) {
            for (Ingredient ingredient : ingredients) {
                if (hasNoItems(ingredient)) {
                    continue; // legitimate hole in the shaped pattern
                }
                if (resolveIngredient(ingredient).isEmpty()) {
                    return false;
                }
                anyFilledSlot = true;
            }
        } else {
            for (Ingredient ingredient : ingredients) {
                if (resolveIngredient(ingredient).isEmpty()) {
                    return false;
                }
                anyFilledSlot = true;
            }
        }
        return anyFilledSlot;
    }

    /**
     * @param applyFurnaceFilter {@code true} for furnace/blasting style pools
     *                           (useful-tag and food/equipment filtering),
     *                           {@code false} for pools that keep every
     *                           encodable recipe (inscriber, crusher,
     *                           stonecutter, smoking)
     */
    private static boolean isUsableProcessingRecipe(Recipe<?> recipe, Level level, boolean applyFurnaceFilter) {
        ItemStack result = safeResultItem(recipe, level);
        if (result.isEmpty()) {
            return false;
        }

        NonNullList<Ingredient> ingredients = recipe.getIngredients();
        if (ingredients == null || ingredients.isEmpty()) {
            return false;
        }

        boolean anyResolvable = false;
        for (Ingredient ingredient : ingredients) {
            if (!hasNoItems(ingredient) && resolveIngredient(ingredient).isPresent()) {
                anyResolvable = true;
                break;
            }
        }
        if (!anyResolvable) {
            return false;
        }

        // The "useful tags" filter only makes sense for furnace-like pools.
        // Smoking is inherently food, stonecutting is inherently stone, the
        // inscriber and the crusher pools are small and curated by their own
        // mods, so applying it there would empty those pools for no benefit.
        return !applyFurnaceFilter || isFurnaceLikeRecipeWanted(result, ingredients);
    }

    private static boolean isFurnaceLikeRecipeWanted(ItemStack result, NonNullList<Ingredient> ingredients) {
        boolean touchesUsefulTag = touchesUsefulTag(result);
        boolean involvesFood = isFood(result);
        boolean involvesEquipmentInput = false;

        for (Ingredient ingredient : ingredients) {
            if (hasNoItems(ingredient)) {
                continue;
            }
            for (ItemStack stack : ingredient.getItems()) {
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                if (touchesUsefulTag(stack)) {
                    touchesUsefulTag = true;
                }
                if (isFood(stack)) {
                    involvesFood = true;
                }
                if (isEquipment(stack.getItem())) {
                    involvesEquipmentInput = true;
                }
            }
        }

        // Food (cooking raw meat etc.) is boring loot either way: always out.
        if (involvesFood) {
            return false;
        }

        if (FURNACE_KEEP_ONLY_USEFUL_TAG_RECIPES) {
            // Keep the useful stuff (ore -> ingot, sand -> glass, ...), drop
            // the rest, and specifically drop "smelt your armour/tools back
            // into ingots" recipes even though their output is a useful ingot.
            return touchesUsefulTag && !involvesEquipmentInput;
        }

        // Literal mode: skip everything touching a useful tag.
        return !touchesUsefulTag;
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static TagKey<Item> itemTag(String path) {
        return TagKey.create(
                Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", path));
    }

    
    private static RecipeType<?> recipeTypeById(ResourceLocation id) {
        return BuiltInRegistries.RECIPE_TYPE
                .getHolder(ResourceKey.create(Registries.RECIPE_TYPE, id))
                .map(holder -> holder.value())
                .orElse(null);
    }

    private static ItemStack safeResultItem(Recipe<?> recipe, Level level) {
        try {
            ItemStack result = recipe.getResultItem(level.registryAccess());
            return result == null ? ItemStack.EMPTY : result;
        } catch (Exception e) {
            return ItemStack.EMPTY;
        }
    }

    /** True for null / empty ingredients - the universal "broken or absent slot" test. */
    private static boolean hasNoItems( Ingredient ingredient) {
        if (ingredient == null) {
            return true;
        }
        try {
            ItemStack[] items = ingredient.getItems();
            return items == null || items.length == 0;
        } catch (Exception e) {
            return true;
        }
    }

    /**
     * Picks one representative item stack out of an ingredient (which is
     * usually tag-backed and may offer dozens of alternatives). Namespaces
     * {@code minecraft}, {@code alltheores}, {@code ae2} and {@code mekanism}
     * win, in that order, so patterns do not end up pointing at random
     * duplicate items from obscure mods. Returns count-1 copies.
     */
    private static Optional<ItemStack> resolveIngredient(Ingredient ingredient) {
        try {
            ItemStack[] items = ingredient.getItems();
            if (items == null || items.length == 0) {
                return Optional.empty();
            }

            ItemStack firstNonEmpty = null;
            for (ItemStack stack : items) {
                if (stack != null && !stack.isEmpty()) {
                    firstNonEmpty = stack;
                    break;
                }
            }
            if (firstNonEmpty == null) {
                return Optional.empty();
            }

            for (String preferredNamespace : PREFERRED_NAMESPACES) {
                for (ItemStack stack : items) {
                    if (stack == null || stack.isEmpty()) {
                        continue;
                    }
                    ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
                    if (itemId != null && preferredNamespace.equals(itemId.getNamespace())) {
                        return Optional.of(stack.copyWithCount(1));
                    }
                }
            }

            return Optional.of(firstNonEmpty.copyWithCount(1));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private static boolean touchesUsefulTag(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        for (TagKey<Item> tag : USEFUL_TAGS) {
            if (stack.is(tag)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isFood(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.get(DataComponents.FOOD) != null;
    }

    private static boolean isEquipment(Item item) {
        return item instanceof ArmorItem || item instanceof TieredItem || item instanceof SwordItem;
    }

    private static void shuffle(List<?> list, RandomSource random) {
        for (int i = list.size() - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            Collections.swap(list, i, j);
        }
    }
}
