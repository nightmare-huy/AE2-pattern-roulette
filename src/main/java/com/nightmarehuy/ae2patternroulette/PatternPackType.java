package com.nightmarehuy.ae2patternroulette;

/**
 * The five Pattern Pack variants. Each pack drops {@link #MIN_PATTERNS}..{@link #MAX_PATTERNS} encoded AE2 patterns.
 */
public enum PatternPackType {
    FURNACE("furnace_pattern_pack", "furnace", Kind.PROCESSING),
    MOLECULAR("molecular_pattern_pack", "molecular", Kind.CRAFTING),
    INSCRIBER("inscriber_pattern_pack", "inscriber", Kind.PROCESSING),
    CRUSHER("crusher_pattern_pack", "crusher", Kind.PROCESSING),
    UNIVERSAL("universal_pattern_pack", "universal", Kind.MIXED);

    public static final int MIN_PATTERNS = 20;
    public static final int MAX_PATTERNS = 50;

    public enum Kind {
        PROCESSING,
        CRAFTING,
        MIXED
    }

    private final String itemId;
    private final String typeKey;
    private final Kind kind;

    PatternPackType(String itemId, String typeKey, Kind kind) {
        this.itemId = itemId;
        this.typeKey = typeKey;
        this.kind = kind;
    }

    public String getItemId() {
        return itemId;
    }

    /** Suffix used for translation keys: {@code tooltip.ae2patternroulette.type.<typeKey>}. */
    public String getTypeKey() {
        return typeKey;
    }

    public Kind getKind() {
        return kind;
    }
}
