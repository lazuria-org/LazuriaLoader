# The 1.2.5 bridge (`bridge-1.2.5`)

A Minecraft 1.2.5 ModLoader mod dropped in `mods/` runs on the Beta 1.7.3 client: the loader
translates its classes to Beta's names when the game starts, or stops the game and tells you exactly
which 1.2.5 class or method Beta does not have. This page lists what translates, what the bridge
provides in place of ModLoader 1.2.5, and what each refusal means.

## Quick reference

| Question | Answer |
| --- | --- |
| Which archives? | A `mods/` archive with a `mod_*` class, in any package as Forge 1.2.5 finds them, that declares or inherits from a class of the same archive `load()` and `getVersion()` (the 1.2.5 `BaseMod` shape). Beta ModLoader mods declare `Version()` and stay with the `modloader` adapter. |
| Which side? | The client (single player). A server with a 1.2.5 mod stops at boot: `bridge125.side`. |
| How are names found? | Calamus gen2 intermediary, shared by both versions (below). |
| What runs the mod? | The bridge's own `BaseMod` and `ModLoader` (below), not ModLoader 1.2.5. |
| What if something is missing? | The boot stops before the first game class loads, with one finding per missing reference. |
| Adapter priority | 400, after `modloader` (200). |

## How a 1.2.5 name becomes a Beta name

A 1.2.5 mod is compiled against the 1.2.5 client's obfuscated names (`pb` is `Block`, `yr` is `Item`).
Ornithe's Calamus gen2 mappings give a class or member that survives between versions the same
intermediary name in every version, so the bridge maps in two steps:

```text
1.2.5 client name  --(Calamus gen2 1.2.5)-->  intermediary  --(host mappings)-->  runtime name
pb                                            C_81592558                          uu (official) or C_81592558
pb.a_(I)I                                     m_79262324(I)I                      uu.a(I)I
```

| 1.2.5 reference | Translated to |
| --- | --- |
| A game class Beta also has | its Beta class in the runtime namespace |
| A game field or method Beta also has, by intermediary name and descriptor | the Beta member, found through the class that declares it |
| A mod method that overrides a shared game method | renamed with it, so Beta's own code calls the override |
| A class of the mod archive | unchanged |
| `BaseMod`, `ModLoader` | `lazuli/loader/adapter/bridge125/api/BaseMod`, `.../api/ModLoader` |
| A JDK class (`java/`, `javax/`) or a library the game ships (LWJGL, JInput, the sound system) | unchanged |

The 1.2.5 class hierarchy is not read from a 1.2.5 JAR: a shared class's parents are Beta's. A
member that 1.2.5 declares on a class Beta lacks is therefore never found, and is refused.

The 1.2.5 mappings (`calamus-intermediary-gen2-1.2.5`, CC0) are a pinned build dependency; the
client archive carries them as `lazuli/bridge125/calamus-1.2.5.tiny`.

## What the bridge provides

The relocated API calls the Beta game's own tables, which have the same shape as 1.2.5's.

| 1.2.5 API | On Beta 1.7.3 |
| --- | --- |
| `BaseMod.load()`, `getVersion()`, `modsLoaded()`, `getName()`, `getPriorities()` | called as ModLoader 1.2.5 calls them |
| `ModLoader.registerBlock(Block)`, `registerBlock(Block, Class)` | the block's item, of the mod's class when given |
| `ModLoader.addName(Object, String)` | `<translation key>.name` in the game's language table |
| `ModLoader.addRecipe`, `addShapelessRecipe` | the game's crafting manager |
| `ModLoader.addSmelting(int, ItemStack)` | the game's smelting table |
| `ModLoader.getLogger()`, `getLoadedMods()`, `isModLoaded(String)` | as in ModLoader 1.2.5 |

Lifecycle: at `mod.init` each mod class is constructed and its `load()` runs, archives in discovery
order and each archive's `mod_*` classes by name; at `mod.post-init` each mod's `modsLoaded()` runs.
The blocks and items a mod adds are recorded in the registry facade, owned
`bridge-1.2.5:<mod class>`.

## Refusals

Every refusal is an `ERROR` finding in `lazuli-loader-report.tsv` with the subject
`<archive>!<class>`, followed by the fatal `bridge125.refused`. Nothing of a refused archive is
translated.

| Code | Means | Example message |
| --- | --- | --- |
| `bridge125.missing-class` | a 1.2.5 game class Beta 1.7.3 does not have | `names the 1.2.5 class aic (net/minecraft/unmapped/C_...), which Beta 1.7.3 does not have` |
| `bridge125.missing-member` | a 1.2.5 field or method Beta 1.7.3 does not have | `uses the 1.2.5 member yr.bx Lyr; (...C_98888256.f_01382254), which Beta 1.7.3 does not have` |
| `bridge125.unbridged` | a ModLoader method, or an overridden `BaseMod` callback, the bridge does not provide yet | `calls the ModLoader API ModLoader.addOverride(...)I, which the 1.2.5 bridge does not provide yet` |
| `bridge125.library` | a class that is not in the archive, the game, the bridge or the JDK (the Forge 1.2.5 API, another mod) | `names forge/MinecraftForge, which is not in the mod archive, ...` |
| `bridge125.side` | a 1.2.5 mod on a server | |

An overridden callback is refused rather than ignored: a mod whose `generateSurface` or
`onTickInGame` never runs would load and quietly behave differently.

## Known limits

- **Block ids** stay in Beta's 1 to 255 range; the core's `ids.remap` handles ids above it as for any mod.
- **Reflection by name** (`Class.forName("pb")`) is not translated.
- **Textures** (`ModLoader.addOverride`) are refused; a mod that uses terrain sprite indices works.
- **The player's own Beta ModLoader** also scans `mods/` for `mod_*` classes; a pack with both is
  not tested yet.
- **Single player only**, and not yet run in a live client: the tests load the official Beta client
  classes and run the mod through the game's own block, item, crafting, smelting and language code.

## Where the code is

| Part | Path |
| --- | --- |
| Adapter, name mapping, reference check, translation | `loader/adapters/bridge125/src/` |
| Relocated `BaseMod`, `ModLoader` and the mod starter (built against the game) | `loader/adapters/bridge125/game/` |
| Test mod, written in 1.2.5 names against compile-only shapes | `loader/tests/fixtures/mod125/` |
| Tests | `loader/tests/src/lazuli/loader/adapter/bridge125/` |
