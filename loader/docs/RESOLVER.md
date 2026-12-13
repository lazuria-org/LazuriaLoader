# The resolver

One host can carry mods from three ecosystems at once: classic jar-mods and
ModLoader, ModLoaderMP and Forge mods (MangoPack), StationAPI mods (Pitstop
Pack) and 1.2.5 mods through `bridge-1.2.5` (Cross Era Pack). Each ecosystem
assumes it owns the game: its own block and item ids, its own copy of a game
class, its own answer to "how hard is this block". The resolver is the step
that settles those claims before the game starts, and says how it settled each.

This page is the design and its state. Rules a change must keep are in bold.

## What it decides

The resolver runs at launch, before Fabric starts and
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

## The plan and the report

Each launch writes two files into the game folder before Fabric starts:
`resolver-plan.json` for tools and `resolver-report.txt` for people. To get
them without starting the game:

```sh
java -cp lazuli-loader-launch-0.1.0.jar lazuli.loader.launch.Launch resolve --dry-run --gameDir <dir> [--server]
```

It prints the report and exits 1 when anything is refused. Worldline's Doctor
and Playtest read the JSON; **tools call this entry instead of computing a
plan of their own.**

The report, one decision per line:

```
lazuli.resolve.v1 resolved 64268e43...
ecosystem classic jarmods/forge.zip jarmods/mlmp.zip jarmods/modloader.zip
ecosystem stationapi mods/StationAPI-2.0.0-alpha.6.5.jar mods/stonewall-1.3.0.jar
conflict class MLProp: replaced by several jar-mods -> the last in jarmods.list wins: jarmods/modloader.zip
rule mining: StationAPI for the blocks its mods define, Forge for the others
0 unresolved
```

A conflict the resolver cannot settle is a named refusal, not a crash halfway
through the game's start. **The count of unresolved lines is the scoreboard:
the goal is 0 with all three packs installed.**

### Schema `lazuli.resolve.v1`

| Key | Value |
| --- | --- |
| `schema` | `"lazuli.resolve.v1"` |
| `identity` | `true` when at most one ecosystem is installed: the plan changes nothing |
| `ecosystems` | ecosystem (`classic`, `stationapi`, `bridge-1.2.5`, `fabric`) to its archives, relative to the game folder |
| `ids` | `planned` (false until the shared id table exists) and `entries`: `kind`, `id`, `owner`, `status` |
| `classes` | per class a jar-mod holds: `class` (official name) and `order`, the steps that change it, first to last |
| `rules` | `rule` and `authority`, who decides it |
| `conflicts` | `kind`, `subject`, `claims`, `reason`, `resolution` |
| `refusals` | `code`, `subject`, `reason` |

The plan's fingerprint is the SHA-256 of the JSON file. The launch puts it in
the system property `lazuli.loader.resolve.fingerprint`.

### Host and guest

When the plan is not the identity, the host's first side-channel packet
carries the plan's decisions next to its id tables: `plan fingerprint <hash>`,
then one line each for the ecosystems, conflicts, rules and refusals, without
file names (two machines name the same archive differently). A guest whose
lines differ leaves, naming the first difference (`ids.same-plan` in
HOST_CONTRACT.md). **A guest plays the host's plan or leaves; it never plays
one of its own.** An identity plan adds no lines, so a single-ecosystem login
is unchanged.

## State

Built: the plan, its JSON and report, and the dry run; the registration
timing for ModLoader under StationAPI; the class ownership order (pipeline
after MixinExtras, jar-mod reshaping); the Forge static accessor fix and the
per-block mining choice. With those, a headless host with StationAPI, Stone
Walls, ModLoaderMP, ModLoader and Forge 1.0.7 starts and ticks a world.

Not built yet: the shared id table across ecosystems (classic ids are known
only once their mods run), the takeover of the 1.2.5 facade's ids and the rule
table beyond mining.
