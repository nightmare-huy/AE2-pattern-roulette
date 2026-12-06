# AE2: Pattern Roulette

A NeoForge addon for **Applied Energistics 2** (Minecraft 1.21.1, AE2 19.x) that adds
five single-use **Pattern Packs** — loot boxes that instantly drop **20–50 random,
fully encoded AE2 patterns** next to the player. No GUI, no animation, no delay:
right-click, and the patterns simply appear around you.

## The packs

| Pack | Pattern type | Recipe pool |
|---|---|---|
| **Furnace Pattern Pack** | `ae2:processing_pattern` | `RecipeType.SMELTING`, filtered to useful recipes (ores, ingots, glass, …) — no armour-smelting junk, no food |
| **Molecular Pattern Pack** | `ae2:crafting_pattern` | `RecipeType.CRAFTING` (shaped + shapeless), `isSpecial()` recipes excluded |
| **Inscriber Pattern Pack** | `ae2:processing_pattern` | `ae2:inscriber` recipes, including those from addons (ExtendedAE, AdvancedAE, MegaCells, Applied Flux, …) |
| **Crusher Pattern Pack** | `ae2:processing_pattern` | Crushing/enriching types looked up by `ResourceLocation` — Mekanism, EnderIO, Occultism, Create, Modern Industrialization — with a `c:dusts` fallback. No hard dependencies on those mods |
| **Universal Pattern Pack** | mixed | All of the above plus blasting, smoking and stonecutting. Categories are picked **per pattern** (not one flat shuffled list), so thousands of crafting recipes can't drown the other types |

## How it works

- Right-click a pack → the pack is consumed (1 pc) and, on the server side only,
  20–50 `ItemEntity`s with encoded patterns spawn at the player with zero velocity.
  `InteractionResultHolder.consume(stack)` is returned, so there is **no hand-swing
  animation**, no particles, no timers, no screens.
- Patterns are encoded through the official AE2 API
  (`PatternDetailsHelper.encodeProcessingPattern` / `encodeCraftingPattern`) using
  **Data Components** — no legacy NBT anywhere.
- Recipes are drawn randomly **without repeats** per opening. If a pool is smaller
  than the rolled count, the remainder is filled with random duplicates
  (`PatternGeneratorService.ALLOW_DUPLICATES_IF_POOL_SMALL`).
- Every single recipe is encoded inside a safe `Optional` + `try/catch` guard, and
  the result is verified with `PatternDetailsHelper.decodePattern` — one exotic
  mod recipe in a huge pack like ATM10 can never break opening a pack.
- Ingredients that are tags are resolved to a representative item, preferring the
  namespaces `minecraft`, `alltheores`, `ae2`, `mekanism`.
- Recipe pools are cached per `RecipeManager`, so they survive `/reload` correctly
  and are not rebuilt on every opening.

## Crafting

Every pack is a simple 3×3 crafting-table cross of 4× `ae2:blank_pattern` around a
center item: furnace / molecular assembler / inscriber / enrichment chamber
(with a piston fallback recipe when Mekanism is not loaded) / pattern provider.

## JEI integration

An optional, soft JEI plugin (`compat.jei`) adds short info pages for the packs.
It is never referenced from the main mod class and is only loaded by JEI itself,
so the mod runs fine without JEI (or with EMI/REI instead).

## Building and testing

Requires JDK 21. Everything is built and tested in GitHub Actions
(`.github/workflows/build.yml`):

```bash
./gradlew build       # compile + jar
./gradlew runSelfTest # boot a real dedicated server and verify the mod at runtime
```

The resulting jar is in `build/libs/`. AE2 is a hard runtime dependency
(see `neoforge.mods.toml`); JEI is optional.

### Runtime self-test

CI does not only compile the mod: the `Runtime self-test on a dedicated server`
step boots a real NeoForge dedicated server with AE2 installed and runs
`debug/PatternRouletteSelfTest` (enabled with `-Dae2patternroulette.selfTest=true`,
disabled by default for players). It checks, on live data:

- every recipe pool is non-empty and every sampled recipe encodes into a pattern
  AE2 can decode again;
- all five packs produce 20–50 patterns, each of the correct AE2 pattern type;
- the universal pack really is a mix (crafting *and* processing patterns, with
  processing patterns not drowned out by the crafting pool);
- two openings differ, i.e. the randomness works.

A failure throws on the server thread, which fails `./gradlew runSelfTest` and the
workflow. The numbers are published in the job summary and as a job annotation.
Example from a real run (vanilla + AE2 only — the crusher pool grows once Mekanism,
EnderIO, Occultism, Create or MI are installed):

```
FURNACE[total=28, tried=28, encoded=28]      CRAFTING[total=1220, tried=120, encoded=120]
INSCRIBER[total=15, tried=15, encoded=15]    CRUSHER[total=8, tried=8, encoded=8]
BLASTING[total=23, tried=23, encoded=23]     SMOKING[total=9, tried=9, encoded=9]
STONECUTTING[total=289, tried=120, encoded=120]
```

## Project structure

```
src/main/java/io/github/nightmarehuy/ae2patternroulette/
├── AE2PatternRoulette.java          # main mod class
├── ModItems.java                    # DeferredRegister<Item>
├── ModCreativeTabs.java             # creative tab with all 5 packs
├── PatternPackType.java             # enum of the 5 pack types
├── PatternPackItem.java             # use() + appendHoverText()
├── service/
│   └── PatternGeneratorService.java # pools, filters, balancing, AE2 encoding
├── compat/jei/
│   └── PatternRouletteJeiPlugin.java# optional soft JEI integration
└── debug/
    └── PatternRouletteSelfTest.java # CI-only dedicated-server runtime test

src/main/resources/
├── META-INF/neoforge.mods.toml
└── assets/ae2patternroulette/
    ├── lang/{en_us,ru_ru}.json
    ├── models/item/*_pattern_pack.json
    └── textures/item/*_pattern_pack.png
└── data/ae2patternroulette/recipe/*_pattern_pack.json
```
