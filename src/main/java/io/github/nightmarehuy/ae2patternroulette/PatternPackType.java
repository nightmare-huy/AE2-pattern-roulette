package io.github.nightmarehuy.ae2patternroulette;

/**
 * The five pattern pack flavours. Each pack is a single-use loot box that
 * drops 20-50 encoded AE2 patterns drawn from its own recipe pool.
 */
public enum PatternPackType {
    FURNACE("furnace_pattern_pack"),
    MOLECULAR("molecular_pattern_pack"),
    INSCRIBER("inscriber_pattern_pack"),
    CRUSHER("crusher_pattern_pack"),
    UNIVERSAL("universal_pattern_pack");

    private final String id;

    PatternPackType(String id) {
        this.id = id;
    }

    /** Registry name of the pack item (without the mod id namespace). */
    public String getId() {
        return id;
    }

    /** Translation key of the tooltip line describing this pack's recipe pool. */
    public String getTooltipKey() {
        return "tooltip." + AE2PatternRoulette.MOD_ID + "." + id;
    }
}
