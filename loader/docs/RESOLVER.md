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
| Ids | Which numeric block, item and entity id each mod gets, across ecosystems | ranges, and a record checked at registration |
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

Classic and 1.2.5 ids are known only once their mods run, so the table has two
halves: ranges planned before launch, and a record taken at registration and
checked against them.

| Kind | Range | Owners | Status |
| --- | --- | --- | --- |
| block | 1-255 | classic, bridge-1.2.5 | `asked`: each mod asks for its number |
| block | 256- | stationapi | `planned`: StationAPI numbers its blocks from 256, above the protocol's byte |
| item | 256-31999 | all | `recorded`: shared, each number checked at registration |
| entity | 1-255 | classic, bridge-1.2.5 | `recorded` |
| block, item | the numbers ID Resolver gave | classic | `reserved`: StationAPI numbers around them |

With classic mods and StationAPI both installed, the plan reserves the numbers
ID Resolver, the classic id manager, recorded in
`config/IDResolverknownIDs.properties`: each block's number (above 255 too) and
each item's (the game's index, which ID Resolver records: its config id plus
256), the numbers the classic mods take on the
next start and that their worlds store. The block and item constructors' head
(sites `registry.block-id`, `registry.item-id`) gives a block or item StationAPI
numbers itself the next number its registry has not handed out and the plan does
not reserve, so StationAPI's identifiers are numbered around the classic ones. A
reserved classic block above 255 is no conflict.

**A number two owners claim is a named conflict (`ids.conflict`), not a
crash later.** At registration:

- StationAPI's registries are read once the classic mods have registered
  (`StationIds`): each block and item by its name, the classic mods' under
  `modloader:<kind>_<id>`. A classic block numbered 256 or above (a jar-mod that
  widens block ids) is in StationAPI's range: conflict. A classic entry asking
  for a number a StationAPI name holds: conflict. A classic mod replacing a game
  block or item takes its number, as it always did.
- The 1.2.5 facade's entries, owned `bridge-1.2.5:<mod class>`, go into the
  same record; a number already recorded for another owner is a conflict.

The record is `resolver-ids.txt` in the game folder (`<kind> <id> <owner>`).
Its lines also ride in the host's first packet (`ids <kind> <id> <name>`), so a
guest whose StationAPI gave a name another number leaves; class names alone
would not tell Stone Walls' five walls apart.

StationAPI numbers some entries in the order mods hand them over, which two
processes need not share (Microblocks' items, NyaLib's fluids). The host's first
packet therefore also carries StationAPI's numbering, as StationAPI's own server
sends it to its clients: one `station <registry> <entry> <raw id>` line per entry
of each registry StationAPI syncs and marks modded. A guest renumbers its
registries to those lines with StationAPI's client remap before the first chunk
arrives, then compares the tables as above. On a Pitstop Pack host with
Microblocks, NyaLib and BuildCraft, a guest renumbers 1550 entries and joins.

StationAPI's blocks above 255 do not fit the protocol's byte. The plan turns
on wide ids (`ids.extend=on`, `ids.extend.storage=loader`, unless the player
set them): the wide-ids adapter carries the full ids to guests, next to each
chunk and block packet. StationAPI's own worlds keep their blocks in its
flattened chunks, but a guest's world, joined to a host that is not a
StationAPI server, has the game's chunks of one byte per block, so there the
adapter keeps the high bytes.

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
| `ids` | `planned` (true when the plan is not the identity) and `entries`: `kind`, `id` (a range), `owner` (space-separated ecosystems), `status` (`asked`, `planned`, `recorded`) |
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

Built since: the id ranges and the record checked at registration, with the 1.2.5
facade's entries in it. Two guests join a host with StationAPI, Stone Walls,
ModLoader and Forge and use its Stone Walls, ModLoader and Forge blocks, the
walls above 255 included (`java loader/tests/accept/StationHostAcceptance.java`,
HOST.md).

Built since: the classic reservations from ID Resolver's record, which StationAPI
numbers around, and StationAPI's numbering sent to guests.

Not built yet: reservations from classic config files without ID Resolver,
moving a 1.2.5 number off a classic one (today a named conflict), and the rule
table beyond mining.
