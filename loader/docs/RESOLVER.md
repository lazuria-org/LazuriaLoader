# The resolver

One host can carry mods from three ecosystems at once: classic jar-mods and
ModLoader, ModLoaderMP and Forge mods (MangoPack), StationAPI mods (Pitstop
Pack) and 1.2.5 mods through `bridge-1.2.5` (Cross Era Pack). Each ecosystem
assumes it owns the game: its own block and item ids, its own copy of a game
class, its own answer to "how hard is this block". The resolver is the step
that settles those claims before the game starts, and says how it settled each.

This page is the design and its state. Rules a change must keep are in bold.

## What it decides

The resolver runs at launch, after the adapters claimed the archives and
before the first game class loads. It reads every installed archive and
produces one plan with three tables.

| Table | Question it answers | Today |
| --- | --- | --- |
| Ids | Which numeric block, item and entity id each mod gets, across ecosystems | per ecosystem only |
| Class ownership | Who changes each game class, and in which order | fixed order, below |
| Rule authority | Who decides a contested rule for a block (hardness, harvest) | `StationBlocks` |

**A launch with one ecosystem gets the identity plan: nothing moves.** Gold
lockstep runs and MangoPack alone behave exactly as without the resolver.

### Ids

Classic mods have fixed numeric ids, from their config files or their
defaults; worlds already store them. StationAPI mods name their blocks
(`stonewall:...`) and take whatever number the registry hands out. 1.2.5 mods
ask `bridge-1.2.5`'s registry facade, which records each id under
`bridge-1.2.5:<mod class>`.

The plan therefore:

1. reserves the classic ids first, within the game's limits (256 blocks, or
   the wide-ids adapter's limit when it is on);
2. gives the 1.2.5 mods the ids the facade asks for, moved when they collide
   with a classic id, and records the move in the facade table;
3. gives StationAPI identifiers numbers outside both;
4. sends the final table to guests, as the host id tables are sent today.

Registration timing is part of this table. StationAPI freezes its registries
while the game starts; ModLoader used to start later and could not register
its stats. ModLoader now starts before the freeze, and what the classic mods
put in StationAPI's registries is named `modloader:<kind>_<id>`
(`ModLoaderTiming`, `ModLoaderEarly`, `ClassicEntries` in the stationapi
adapter).

### Class ownership

A game class can be replaced by a jar-mod, changed by the loader's compat
transforms and mixed into by StationAPI. The order is fixed:

1. jar-mod copy replaces the game's class (`REPLACE`, before Mixin);
2. the copy is reshaped to the game's class shape so mixins find their
   targets (`jar-mod-compat`);
3. Mixin applies every mixin, MixinExtras' late injectors included;
4. the loader's `PATCH` transforms run on the result (`PipelineExtension`
   keeps them after MixinExtras).

**A transform that rewrites a class must run after step 3.** Rewriting before
MixinExtras' late injectors drops them without an error.

### Rule authority

When two owners both answer a rule, one answer wins per block. Today the
mining rules follow `StationBlocks`: StationAPI decides for blocks its mods
define, Forge for every other block. The resolver's table generalises this to
other contested rules and reports each choice.

## The report

The plan is written before boot, next to `lazuli-loader.log`, as
`resolver-report.txt`. Each line is one claim and what happened to it:

```
id block 200 mod_Foo kept
id block 201 bridge-1.2.5:mod_Bar moved to 202 (201 is mod_Foo's)
class C_81592558 forge replace, stationapi mixins, patch forge-mining
rule hardness stonewall:wall stationapi
refused id item 31000 mod_Baz: past the item limit 32000 with wide ids off
```

A conflict the resolver cannot settle is a named refusal in the report, not a
crash halfway through the game's start. **The report is the scoreboard: the
goal is zero refusals with all three packs installed.**

## State

Built: the registration timing for ModLoader under StationAPI, the class
ownership order (pipeline after MixinExtras, jar-mod reshaping), the Forge
static accessor fix and the per-block mining choice. With those, a headless
host with StationAPI, Stone Walls, ModLoaderMP, ModLoader and Forge 1.0.7
starts and ticks a world.

Not built yet: the shared id table across ecosystems, the takeover of the
1.2.5 facade's ids, the rule table beyond mining, and the report file.
