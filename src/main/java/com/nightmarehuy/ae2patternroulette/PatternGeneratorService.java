package com.nightmarehuy.ae2patternroulette;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.recipes.handlers.InscriberRecipe;

/**
 * Builds random, unique AE2 encoded patterns for the pattern packs.
 * <p>
 * Pools are built lazily per {@link RecipeManager} instance (so they are rebuilt after {@code /reload}) and cached.
 * Encoding is done per draw inside a try/catch, so one broken modded recipe never breaks a whole pack.
 */
public final class PatternGeneratorService {
    private static final Logger LOG = LogUtils.getLogger();

    /**
     * If a pool has fewer unique recipes than the rolled amount N, fill the rest with random repeats of the pool's
     * already-drawn patterns. When {@code false}, the pack simply drops fewer than N patterns.
     */
    public static final boolean ALLOW_DUPLICATES_IF_POOL_SMALL = true;

    /** Skip edible smelting results (e.g. raw porkchop -> cooked porkchop). */
    private static final boolean SKIP_FOOD_IN_FURNACE = true;

    /** Furnace recipes are kept only if input or output belongs to one of these "useful" tags. */
    private static final List<String> FURNACE_USEFUL_TAGS = List.of(
            "c:ores", "c:raw_materials", "c:dusts", "c:ingots", "c:gems", "c:glass_blocks", "c:stones",
            "minecraft:smelts_to_glass");

    private static final List<String> CRUSHER_RECIPE_TYPES = List.of(
            "mekanism:crushing", "mekanism:enriching", "enderio:sag_milling", "occultism:crushing",
            "create:crushing", "modern_industrialization:macerator");

    private static final List<String> INSCRIBER_RECIPE_TYPES = List.of("ae2:inscriber");

    private static final String CRUSHER_FALLBACK_TAG = "c:dusts";

    /** Namespace priority when resolving an ingredient tag to one concrete item (lower = preferred). */
    private static final List<String> NAMESPACE_PRIORITY = List.of(
            "minecraft", "alltheores", "ae2", "mekanism");

    // Category names used in pack definitions.
    private static final String CAT_FURNACE = "furnace";
    private static final String CAT_MOLECULAR = "molecular";
    private static final String CAT_INSCRIBER = "inscriber";
    private static final String CAT_CRUSHER = "crusher";
    private static final String CAT_BLASTING = "blasting";
    private static final String CAT_SMOKING = "smoking";
    private static final String CAT_STONECUTTING = "stonecutting";

    private static final Map<PatternPackType, List<String>> PACK_CATEGORIES = new EnumMap<>(PatternPackType.class);

    static {
        PACK_CATEGORIES.put(PatternPackType.FURNACE, List.of(CAT_FURNACE));
        PACK_CATEGORIES.put(PatternPackType.MOLECULAR, List.of(CAT_MOLECULAR));
        PACK_CATEGORIES.put(PatternPackType.INSCRIBER, List.of(CAT_INSCRIBER));
        PACK_CATEGORIES.put(PatternPackType.CRUSHER, List.of(CAT_CRUSHER));
        // Universal: every category, mixed uniformly (category first, then recipe) to avoid CRAFTING flooding.
        PACK_CATEGORIES.put(PatternPackType.UNIVERSAL, List.of(
                CAT_FURNACE, CAT_MOLECULAR, CAT_INSCRIBER, CAT_CRUSHER,
                CAT_BLASTING, CAT_SMOKING, CAT_STONECUTTING));
    }

    /** A recipe that may become a pattern. {@code crafting} selects crafting vs processing pattern encoding. */
    private record Candidate(RecipeHolder<?> holder, boolean crafting) {}

    private static volatile CachedPools cache;

    private record CachedPools(RecipeManager recipeManager, Map<String, List<Candidate>> categories) {}

    private PatternGeneratorService() {}

    /**
     * Rolls N in [20, 50] and returns N encoded pattern stacks (each count 1). May return fewer than N only if
     * {@link #ALLOW_DUPLICATES_IF_POOL_SMALL} is {@code false} or if the pack's pool is completely empty.
     */
    public static List<ItemStack> generate(ServerLevel level, PatternPackType type) {
        RandomSource random = level.getRandom();
        int target = Mth.nextInt(random, PatternPackType.MIN_PATTERNS, PatternPackType.MAX_PATTERNS);
        HolderLookup.Provider registries = level.registryAccess();

        Map<String, List<Candidate>> categories = categories(level);

        // Working copies of every non-empty category pool; drawn without replacement.
        List<List<Candidate>> pools = new ArrayList<>();
        for (String category : PACK_CATEGORIES.get(type)) {
            List<Candidate> pool = categories.getOrDefault(category, List.of());
            if (!pool.isEmpty()) {
                pools.add(new ArrayList<>(pool));
            }
        }

        List<ItemStack> result = new ArrayList<>(target);
        while (result.size() < target && !pools.isEmpty()) {
            // Pick a non-empty category uniformly at random, then a random not-yet-used recipe from it.
            int poolIndex = pools.size() == 1 ? 0 : random.nextInt(pools.size());
            List<Candidate> pool = pools.get(poolIndex);
            Candidate candidate = takeRandom(pool, random);
            if (pool.isEmpty()) {
                pools.remove(poolIndex);
            }
            encode(candidate, registries).ifPresent(result::add);
        }

        int unique = result.size();
        if (ALLOW_DUPLICATES_IF_POOL_SMALL && unique > 0 && unique < target) {
            // Pool exhausted before N: fill with random repeats of patterns already produced from this pool.
            while (result.size() < target) {
                result.add(result.get(random.nextInt(unique)).copy());
            }
        } else if (unique == 0) {
            LOG.warn("Pattern pack {} produced no patterns: no usable recipes found", type);
        }

        LOG.debug("Opened {} -> rolled {}, unique {}, total {}", type, target, unique, result.size());
        return result;
    }

    private static Candidate takeRandom(List<Candidate> pool, RandomSource random) {
        int index = random.nextInt(pool.size());
        Candidate picked = pool.get(index);
        Candidate last = pool.remove(pool.size() - 1);
        if (index < pool.size()) {
            pool.set(index, last);
        }
        return picked;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Pool building
    // ---------------------------------------------------------------------------------------------------------------

    private static Map<String, List<Candidate>> categories(ServerLevel level) {
        RecipeManager recipeManager = level.getRecipeManager();
        CachedPools current = cache;
        if (current != null && current.recipeManager() == recipeManager) {
            return current.categories();
        }

        HolderLookup.Provider registries = level.registryAccess();
        Map<RecipeType<?>, List<RecipeHolder<?>>> byType = new LinkedHashMap<>();
        for (RecipeHolder<?> holder : recipeManager.getRecipes()) {
            try {
                byType.computeIfAbsent(holder.value().getType(), k -> new ArrayList<>()).add(holder);
            } catch (RuntimeException e) {
                LOG.debug("Skipping recipe {} while indexing types", holder.id(), e);
            }
        }

        Map<String, List<Candidate>> categories = new LinkedHashMap<>();

        // Furnace: smelting with useful tags, no food.
        List<Candidate> furnace = new ArrayList<>();
        for (RecipeHolder<?> holder : byType.getOrDefault(RecipeType.SMELTING, List.of())) {
            if (isUsefulFurnaceRecipe(holder, registries)) {
                furnace.add(new Candidate(holder, false));
            }
        }
        categories.put(CAT_FURNACE, furnace);

        // Molecular: shaped/shapeless crafting, no special recipes, no empty ingredients.
        List<Candidate> molecular = new ArrayList<>();
        for (RecipeHolder<?> holder : byType.getOrDefault(RecipeType.CRAFTING, List.of())) {
            if (isValidCraftingRecipe(holder.value())) {
                molecular.add(new Candidate(holder, true));
            }
        }
        categories.put(CAT_MOLECULAR, molecular);

        // Inscriber: ae2:inscriber (includes addon recipes registered under the same type).
        List<Candidate> inscriber = new ArrayList<>();
        for (String typeId : INSCRIBER_RECIPE_TYPES) {
            for (RecipeHolder<?> holder : recipesOfType(byType, typeId)) {
                inscriber.add(new Candidate(holder, false));
            }
        }
        categories.put(CAT_INSCRIBER, inscriber);

        // Crusher: known crush/enrich types of ATM10 mods, plus fallback for any processing recipe producing dusts.
        Map<ResourceLocation, Candidate> crusher = new LinkedHashMap<>();
        for (String typeId : CRUSHER_RECIPE_TYPES) {
            for (RecipeHolder<?> holder : recipesOfType(byType, typeId)) {
                crusher.putIfAbsent(holder.id(), new Candidate(holder, false));
            }
        }
        for (Map.Entry<RecipeType<?>, List<RecipeHolder<?>>> entry : byType.entrySet()) {
            if (entry.getKey() == RecipeType.CRAFTING) {
                continue;
            }
            for (RecipeHolder<?> holder : entry.getValue()) {
                if (producesTag(holder, registries, CRUSHER_FALLBACK_TAG) && hasUsableInputs(holder.value())) {
                    crusher.putIfAbsent(holder.id(), new Candidate(holder, false));
                }
            }
        }
        categories.put(CAT_CRUSHER, new ArrayList<>(crusher.values()));

        // Universal extras (vanilla processing types).
        categories.put(CAT_BLASTING, plain(byType.get(RecipeType.BLASTING)));
        categories.put(CAT_SMOKING, plain(byType.get(RecipeType.SMOKING)));
        categories.put(CAT_STONECUTTING, plain(byType.get(RecipeType.STONECUTTING)));

        LOG.info("Pattern pools built: furnace={}, molecular={}, inscriber={}, crusher={}, blasting={}, smoking={}, "
                + "stonecutting={}", furnace.size(), molecular.size(), inscriber.size(), crusher.size(),
                categories.get(CAT_BLASTING).size(), categories.get(CAT_SMOKING).size(),
                categories.get(CAT_STONECUTTING).size());

        cache = new CachedPools(recipeManager, categories);
        return categories;
    }

    private static List<Candidate> plain(List<RecipeHolder<?>> holders) {
        List<Candidate> list = new ArrayList<>();
        if (holders != null) {
            for (RecipeHolder<?> holder : holders) {
                list.add(new Candidate(holder, false));
            }
        }
        return list;
    }

    private static List<RecipeHolder<?>> recipesOfType(Map<RecipeType<?>, List<RecipeHolder<?>>> byType,
            String typeId) {
        ResourceLocation id = ResourceLocation.tryParse(typeId);
        if (id == null || !BuiltInRegistries.RECIPE_TYPE.containsKey(id)) {
            return List.of();
        }
        RecipeType<?> type = BuiltInRegistries.RECIPE_TYPE.get(id);
        return byType.getOrDefault(type, List.of());
    }

    private static boolean isUsefulFurnaceRecipe(RecipeHolder<?> holder, HolderLookup.Provider registries) {
        try {
            Recipe<?> recipe = holder.value();
            ItemStack output = recipe.getResultItem(registries);
            if (output.isEmpty()) {
                return false;
            }
            if (SKIP_FOOD_IN_FURNACE && (output.has(DataComponents.FOOD) || hasFoodInput(recipe))) {
                return false;
            }
            if (hasAnyUsefulTag(output)) {
                return true;
            }
            // Keep the recipe if any input item belongs to a useful tag (e.g. ores -> ingots).
            for (Ingredient ingredient : recipe.getIngredients()) {
                for (ItemStack in : ingredient.getItems()) {
                    if (hasAnyUsefulTag(in)) {
                        return true;
                    }
                }
            }
            return false;
        } catch (RuntimeException e) {
            LOG.debug("Skipping furnace recipe {}", holder.id(), e);
            return false;
        }
    }

    private static boolean hasFoodInput(Recipe<?> recipe) {
        for (Ingredient ingredient : recipe.getIngredients()) {
            for (ItemStack in : ingredient.getItems()) {
                if (in.has(DataComponents.FOOD)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasAnyUsefulTag(ItemStack stack) {
        for (String tag : FURNACE_USEFUL_TAGS) {
            if (stack.is(itemTag(tag))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isValidCraftingRecipe(Recipe<?> recipe) {
        if (!(recipe instanceof CraftingRecipe crafting) || crafting.isSpecial()) {
            return false;
        }
        if (!(recipe instanceof ShapedRecipe) && !(recipe instanceof ShapelessRecipe)) {
            return false;
        }
        for (Ingredient ingredient : crafting.getIngredients()) {
            if (!ingredient.isEmpty() && ingredient.getItems().length == 0) {
                return false; // broken modded ingredient
            }
        }
        return true;
    }

    private static boolean hasUsableInputs(Recipe<?> recipe) {
        NonNullList<Ingredient> ingredients = recipe.getIngredients();
        if (ingredients.isEmpty()) {
            return false;
        }
        for (Ingredient ingredient : ingredients) {
            if (ingredient.getItems().length == 0) {
                return false;
            }
        }
        return true;
    }

    private static boolean producesTag(RecipeHolder<?> holder, HolderLookup.Provider registries, String tag) {
        try {
            return holder.value().getResultItem(registries).is(itemTag(tag));
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static TagKey<Item> itemTag(String id) {
        return TagKey.create(Registries.ITEM, ResourceLocation.parse(id));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Encoding
    // ---------------------------------------------------------------------------------------------------------------

    private static Optional<ItemStack> encode(Candidate candidate, HolderLookup.Provider registries) {
        try {
            if (candidate.crafting()) {
                return encodeCrafting(candidate.holder(), registries);
            }
            return encodeProcessing(candidate.holder(), registries);
        } catch (RuntimeException e) {
            LOG.debug("Failed to encode recipe {}", candidate.holder().id(), e);
            return Optional.empty();
        }
    }

    @SuppressWarnings("unchecked")
    private static Optional<ItemStack> encodeCrafting(RecipeHolder<?> holder, HolderLookup.Provider registries) {
        if (!(holder.value() instanceof CraftingRecipe crafting)) {
            return Optional.empty();
        }
        NonNullList<Ingredient> ingredients = crafting.getIngredients();
        ItemStack[] grid = new ItemStack[9];
        Arrays.fill(grid, ItemStack.EMPTY);

        if (crafting instanceof ShapedRecipe shaped) {
            int width = shaped.getWidth();
            for (int i = 0; i < ingredients.size(); i++) {
                Ingredient ingredient = ingredients.get(i);
                if (ingredient.isEmpty()) {
                    continue;
                }
                int row = i / width;
                int col = i % width;
                if (row >= 3 || col >= 3) {
                    return Optional.empty();
                }
                ItemStack picked = pickItem(ingredient);
                if (picked == null) {
                    return Optional.empty();
                }
                grid[row * 3 + col] = picked;
            }
        } else {
            if (ingredients.size() > 9) {
                return Optional.empty();
            }
            for (int i = 0; i < ingredients.size(); i++) {
                ItemStack picked = pickItem(ingredients.get(i));
                if (picked == null) {
                    return Optional.empty();
                }
                grid[i] = picked;
            }
        }

        ItemStack output = crafting.getResultItem(registries);
        if (output.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(PatternDetailsHelper.encodeCraftingPattern(
                (RecipeHolder<CraftingRecipe>) holder, grid, output, true, false));
    }

    private static Optional<ItemStack> encodeProcessing(RecipeHolder<?> holder, HolderLookup.Provider registries) {
        Recipe<?> recipe = holder.value();
        List<GenericStack> inputs = new ArrayList<>();

        if (recipe instanceof InscriberRecipe inscriber) {
            // Middle is required; top/bottom are optional press slots (may be empty).
            ItemStack picked = pickItem(inscriber.getMiddleInput());
            if (picked == null) {
                return Optional.empty();
            }
            inputs.add(toGeneric(picked));
            for (Ingredient optional : List.of(inscriber.getTopOptional(), inscriber.getBottomOptional())) {
                if (optional.isEmpty()) {
                    continue;
                }
                ItemStack optionalPick = pickItem(optional);
                if (optionalPick != null) {
                    inputs.add(toGeneric(optionalPick));
                }
            }
        } else {
            for (Ingredient ingredient : recipe.getIngredients()) {
                if (ingredient.isEmpty()) {
                    continue;
                }
                ItemStack picked = pickItem(ingredient);
                if (picked == null) {
                    return Optional.empty();
                }
                inputs.add(toGeneric(picked));
            }
        }

        if (inputs.isEmpty()) {
            return Optional.empty();
        }

        ItemStack output = recipe.getResultItem(registries);
        if (output.isEmpty()) {
            return Optional.empty();
        }
        List<GenericStack> outputs = List.of(toGeneric(output));
        return Optional.of(PatternDetailsHelper.encodeProcessingPattern(inputs, outputs));
    }

    private static GenericStack toGeneric(ItemStack stack) {
        return new GenericStack(AEItemKey.of(stack), stack.getCount());
    }

    /**
     * Resolves an ingredient to one concrete item, preferring {@link #NAMESPACE_PRIORITY} namespaces so tags do not
     * produce random duplicates. Returns {@code null} for ingredients that have no items (broken modded recipes).
     */
    private static ItemStack pickItem(Ingredient ingredient) {
        ItemStack[] items = ingredient.getItems();
        if (items.length == 0) {
            return null;
        }
        ItemStack best = null;
        int bestPriority = Integer.MAX_VALUE;
        for (ItemStack candidate : items) {
            if (candidate.isEmpty()) {
                continue;
            }
            int priority = namespacePriority(candidate);
            if (best == null || priority < bestPriority) {
                best = candidate;
                bestPriority = priority;
            }
        }
        return best == null ? null : best.copyWithCount(1);
    }

    private static int namespacePriority(ItemStack stack) {
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        int index = NAMESPACE_PRIORITY.indexOf(key.getNamespace());
        return index < 0 ? NAMESPACE_PRIORITY.size() : index;
    }
}
