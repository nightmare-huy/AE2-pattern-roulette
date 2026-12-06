# AE2-pattern-roulette

**AE2: Pattern Roulette** — addon for Applied Energistics 2 (NeoForge 1.21.1, AE2 19.x).

Five single-use **Pattern Packs**. Right-click a pack: it is consumed and instantly drops 20–50 random,
encoded AE2 patterns next to you (no GUI, no animation, no delay).

| Pack | Pattern type | Recipe pool |
|---|---|---|
| Furnace Pattern Pack | processing | `minecraft:smelting` with ore/dust/ingot/gem/glass/stone tags (food skipped) |
| Molecular Pattern Pack | crafting | shaped + shapeless crafting, no special recipes |
| Inscriber Pattern Pack | processing | `ae2:inscriber` (incl. addon recipes) |
| Crusher Pattern Pack | processing | Mekanism/EnderIO/Occultism/Create/MI crushing types that exist, fallback: any recipe producing `c:dusts` |
| Universal Pattern Pack | mixed | all of the above + blasting, smoking, stonecutting; category first, then recipe |

## Project layout

- `src/main/java/com/nightmarehuy/ae2patternroulette/`
  - `AE2PatternRoulette` — mod entry point
  - `ModItems`, `ModCreativeTabs` — `DeferredRegister`s
  - `PatternPackType` — the 5 pack types and their pattern kind
  - `PatternPackItem` — `use()` (instant drop) and `appendHoverText()` (tooltips)
  - `PatternGeneratorService` — recipe pool building (cached per `RecipeManager`), balancing, AE2 encoding
  - `gametest/PatternPackGameTests` — in-game tests run on a dedicated server
- `src/main/resources/` — `neoforge.mods.toml`, `en_us`/`ru_ru` lang, item models, placeholder textures, recipes
  (crusher has a Mekanism recipe and a piston fallback recipe, selected by `neoforge:conditions`)
- `scripts/gen_assets.py` — regenerates the PNG textures and the empty GameTest structure
- `.github/workflows/build.yml` — CI: compiles the jar and runs the GameTests on a dedicated server with AE2

## Build

```bash
gradle build           # jar in build/libs/
gradle runClient       # dev client (AE2 + GuideME in the dev runtime)
gradle runGameTestServer   # in-game tests on a dedicated server
```

Gradle 8.8+ and JDK 21 are required. The wrapper is not committed yet; CI uses Gradle 8.10.2 directly.

## Notes

- JEI is not a dependency of this mod. Tooltips (`appendHoverText`) are shown in JEI automatically, since JEI displays item tooltips.
- If a pool is smaller than the rolled amount N, the pack adds random repeats (`ALLOW_DUPLICATES_IF_POOL_SMALL`).
- If a pool is completely empty (e.g. no crusher mods), that pack drops nothing and logs a warning.
