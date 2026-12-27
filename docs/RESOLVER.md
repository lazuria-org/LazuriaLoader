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
produces one plan. It answers eight questions:

| Table | Question it answers | Today |
| --- | --- | --- |
| The same mod | Which copy runs when one mod is installed in two ecosystems: the one the player, the world or the host settles | `ResolveMods`, `ResolveSettle`, `[mods.prefer]` |
| Recipes | Which recipe a crafting grid, a furnace or a mod reading the recipe list gives when mods of several ecosystems claim it | `RecipePlan`, `RecipeReaders`, `SmeltingPlan`, `[recipes]` |
| Ids | Which numeric block, item and entity id each mod gets, across ecosystems | ranges, and a record checked at registration |
| Class ownership | Who changes each game class, and in which order | fixed order, below |
| Rule authority | Who decides a contested rule for a block (hardness, harvest) | `StationBlocks` |
| Dimensions and block storage | Who opens a saved dimension; which store holds block ids | `DimensionOwners`, `ChunkReads` |
| Textures | Who draws into the terrain and item textures | `ClassicTextures` |
| The start's end | Where the game's start ends when a title screen runs the game | `StartEnd` |

**A launch with one ecosystem gets the identity plan: nothing moves.** Gold
lockstep runs and MangoPack alone behave exactly as without the resolver.

### The same mod

**The same mod in two ecosystems runs once.** MangoPack carries Beta builds of
IC2, BuildCraft, RedPower, Equivalent Exchange, Iron Chests and Aether; the
Pitstop Pack and the Cross Era Pack carry StationAPI and 1.2.5 builds of some
of them. Two copies of one mod register the same blocks, items, achievements
and recipes twice, and one blocks the other, so the plan keeps one copy and
does not load the others (`ResolveMods`, rule `mods.same-mod`).

A mod is known across ecosystems only by evidence, each match logged with it
(`[lazuli-loader] mods.same-mod <mod>: <archive> (<ecosystem>, <evidence>); ...`
and an `evidence` line of the report):

| Evidence | Read from | Example |
| --- | --- | --- |
| mod class | a `mod_` class (not an inner one): Beta's at an archive's root, 1.2.5's in any package | `mod_IC2` in MangoPack's IC2 and in IC2 1.2.5 |
| Fabric id and name | `fabric.mod.json`'s top-level `id` and `name`, lower case, letters and digits only | `mocreatures`; Battle Towers' name `Battle Towers` and `mod_BattleTowers` |
| curated rename | `src/mods/patches/samemod/same-mod.txt`, for names that differ | `aether-stapi`'s id `aether` and `mod_Aether`; BuildCraft's module classes and Pitstop's `buildcraft`; `mod_coral` and `coralreef`; `mod_FCBetterThanWolves` and `wolves`; `mod_Arrows` and `elementalarrows`; `mod_PaxelAetherCompt` and `paxels`; `mod_HowManyItems` and `hmifabric` |

A name that two unrelated mods share across ecosystems is listed there as
`distinct` and never matched by name alone: ModLoader's Mod Menu
and Prospector's Fabric Mod Menu.

**A curated rename needs evidence that the archives are one mod, not similar
content.** A port is one mod: Elemental Arrows carries the Arrows Mod's five
arrows with its textures pixel for pixel, Paxels (StationAPI) the nine paxels
of MangoPack's Paxels for Aether with their textures and recipes, and HMI
Fabric Port names How Many Items' own repository. Two mods that only add
similar things are two mods, and the recipe plan settles their clashes:
MangoPack's Snowmen and the Pitstop Pack's Snow Golem both draw the release
snow golem's texture; More Creeps and Weirdos shares five mobs' textures with
the StationAPI Mo' Creatures port, which also ports the Mo' Creatures copy
MangoPack runs; UniTweaks carries BetaTweaks' panoramas among many other
tweaks; Apron carries GuiAPI's theme images as a library.

**No copy wins by default: a duplicate is a conflict someone settles.** In
this order:

1. **The player.** `[mods.prefer]` in `lazuria.toml` names the copy:

   ```toml
   [mods.prefer]
   ic2 = "1.2.5"          # classic, stationapi, fabric or 1.2.5
   ```

   A choice naming an ecosystem the mod has no copy in is refused
   (`mods.prefer`). A choice is refused too when a saved world holds the
   other copy's content (`mods.same-mod-world`): no saved content may vanish.
2. **The world.** When the worlds under `saves/` hold content of exactly one
   copy, that copy runs, and the plan logs that the world settled it, with the
   evidence (`settled mods.same-mod <mod>: the classic copy, settled by the
   world saves/world: ...`). Content of two copies refuses the launch, naming
   both (`mods.same-mod-world`).
3. **The host.** A client that joins hosts (`[host] join = true`) runs the copy
   its host runs, asked before the game starts (below).
4. **Nobody.** A fresh world, or worlds holding content of no copy: the launch
   is refused before any game class loads, one finding per mod
   (`mods.same-mod-unsettled`). It names each copy (archives, ecosystem,
   evidence), what choosing it leaves out (the other copies and the archives
   that extend them) and the line that chooses it:

```
refused mods.same-mod-unsettled ic2: one mod in bridge-1.2.5 and classic, and no saved world holds content of any copy; choose the copy in lazuria.toml: [mods.prefer] ic2 = "1.2.5" runs mods/industrialcraft-2-client_1.103.jar (bridge-1.2.5, mod class mod_IC2), leaves out jarmods/bc19bcdb-....jar and with it jarmods/...; [mods.prefer] ic2 = "classic" runs jarmods/bc19bcdb-....jar (classic, mod class mod_IC2), leaves out mods/industrialcraft-2-client_1.103.jar
fix mods.same-mod-unsettled ic2: [mods.prefer] ic2 = "1.2.5"
fix mods.same-mod-unsettled ic2: [mods.prefer] ic2 = "classic"
```

A world holds a copy's content when (`ResolveWorlds`, `ResolveHeld`, each match
named):

| Evidence | Read from | Example |
| --- | --- | --- |
| names | a StationAPI world's saved names in a StationAPI copy's namespace | `name coralreef:coral_brown` |
| 1.2.5 numbers | the numbers the last launch's record (`resolver-ids.txt`) gave a 1.2.5 copy's mod class, as `modloader:<kind>_<number>` in a StationAPI world, as blocks and stacks in another | `modloader:item_31743 (1.2.5 record)` |
| classic numbers | the numbers a classic copy's mod class (ID Resolver's lines) or its config file claims, as `modloader:<kind>_<number>` in a StationAPI world; in another, chunk blocks (with MangoPack's `UpperBlocks` or the wide-ids sidecar for the high byte) and stack ids | `block 250 (claimed)`, `item 30216 (claimed)` |
| ids | entity, block entity and spawner ids that only one copy's classes pass as a string literal, and no other archive of the game folder does (a world of a combined pack holds every mod's ids: MineColony's `Builder` is no copy's evidence), besides the game's own; a StationAPI copy's only in a world StationAPI saved, a 1.2.5 copy's only where the record shows the bridge ran it | `id Macerator`, `id FireCreeper` |
| the launch that saved it | a world saved after the launch whose record names the copy: `resolver-same-mod.txt` (the copies each launch ran, written as it starts) or the loader's report `lazuli-loader-report.tsv` (the archives the last launch loaded, by SHA-256) | `saved after the launch that loaded jarmods/0c733148-....jar (lazuli-loader-report.tsv)` |

A number both a classic claim and the 1.2.5 record name is the 1.2.5 copy's.
The live MangoPack world, copied with the Pitstop Pack's and the 1.2.5 copies
added, settles all twelve mods to the classic copy by itself (Mineshaft, which
saves only game blocks, by the loader's report).

Each blocked copy is a conflict of the plan, with both archives named:

```
conflict mods.same-mod ic2: one mod in classic and bridge-1.2.5: the classic copy runs -> kept jarmods/bc19bcdb-....jar; not loaded: mods/industrialcraft-2-client_1.103.jar (settled by the world saves/world)
```

**An archive that only extends a blocked copy leaves with it** (`ResolveExtenders`):

- a Fabric mod that requires a blocked mod's id (`depends`): Aether Expansion
  leaves with Pitstop's Aether, Logistics Pipes with Pitstop's BuildCraft;
- a classic or 1.2.5 archive whose classes extend or implement a class only
  the blocked archives of its ecosystem define, when at least a tenth of its
  classes do (IC2's Advanced Machines with MangoPack's IC2). Under a tenth it
  is a compatibility shim of another mod: it runs, and a conflict names the
  classes that fail if used (InfSprites' Aether parachute renderer);
- a classic jar-mod with no mod class of its own whose named classes all
  belong to the blocked copy: a patch of it;
- a classic or 1.2.5 archive whose code, as its start reaches it, names a class
  only the blocked archives of its ecosystem define (a field read, a call, a
  `new`, a cast) out of any guard (`ResolveRefs`, rule
  `mods.same-mod-references`): MangoPack's Equivalent Exchange reads classic
  IC2's `mod_IC2` fields in its items' static start, so `ic2 = "1.2.5"` leaves
  it out with classic IC2 (before, the host stopped in EE: IC2 1.2.5's own
  `mod_IC2` has none of those fields). The start reaches the mod classes and
  the game classes an archive replaces, then each class their code names out
  of a guard. A reference is soft, and the archive stays with an `evidence`
  line naming the guard, when the code reaches it only under a check that the
  class is there (`ModLoader.isModLoaded("mod_IC2")` and its branch, a flag
  stored from such a check, the rest of a method that returns when it answers
  false, a helper given the class's name, a class whose boolean method answers
  such a check before its other code runs: a compat patcher's `shouldApply`),
  or inside a catch of a linkage error: Iron Chests' IC2 recipe, How Many
  Items' IC2 and BuildCraft tabs, BlockHelper's BuildCraft plugin, BetaTweaks'
  Aether sheep and InfSprites' Aether patcher stay. Fabric mods name what they
  need in `depends`. A class a kept jar-mod also carries counts as the blocked
  copy's when the blocked copy's jar-mod comes after it in `jarmods.list`, so
  its copy was the one the game loaded with that ecosystem alone, and the kept
  copy declares under half its fields and methods (a stub; ModLoader's own
  class, which classic mods carry whole, stays the kept jar-mod's): Moon Mod
  carries a stub of the Aether's `AetherItems` (one field), and with `aether =
  "stationapi"` the Aether axes and Equivalent Exchange, whose starts read the
  Aether's items, leave with the classic Aether (before, the host stopped in
  the axes' `ModsLoaded` on the stub).

A copy the rule keeps that would need a blocked copy (IC2 1.2.5 implements
BuildCraft 1.2.5's interfaces, MangoPack's Paxels for Aether reads the classic
Aether's classes) refuses the launch, naming both (`mods.same-mod-needs`):
keep both mods in one ecosystem.

**A choice that leaves out an archive a saved world holds content of is
refused**, as one that leaves out a copy the world holds (`ResolveDependents`,
rule `mods.same-mod-dependents-world`). Each archive that leaves with a copy is
asked as the worlds ask a copy (its numbers, the ids only it spells, the
launch that loaded it): the live MangoPack world refuses `ic2 = "1.2.5"` naming
Equivalent Exchange's blocks as well as IC2's, with the line that keeps it
(`[mods.prefer] ic2 = "classic"`), and an unsettled mod's choice that would
leave such an archive out is marked `refused` in its `choices`.

Leaving classic mods out changes what the kept ones meet. Per-mod
patches, each matched by the code it changes (a pack's download repacks its jar-
mods, so an archive's hash misses them) and applied only with several
ecosystems, keep the choices that do so starting:
- ID Resolver's dialog on a dedicated host (`IdResolverHostPatch`): Millenaire
  numbers its items with ModLoader's entity counter, which moves when the rule
  leaves classic mods out, onto numbers StationAPI's items hold; ID Resolver
  then asks the player, and a host has no window (the dialog's renderer stopped
  on the null-GL LWJGL). On a dedicated host an item ask gets the highest free
  item number, as the dialog's "automatic, from the top" button gives, saved in
  ID Resolver's file, which guests are given. Block asks, a block's own item
  and a client with a window keep the dialog.
- Millenaire's building block check (`MillenaireBlockCheckPatch`): it reads the
  block at its configured number, where MangoPack's ID Resolver put IC2's
  rubber leaves, and stopped on the empty slot with classic IC2 left out; an
  empty slot now reads as the clash it logs with IC2 there.
- How Many Items' damage count (`HmiSubtypesPatch`): its item list counts each
  item's damage values until a name and icon repeat; IC2 1.2.5's upgrade module
  never repeats (its icon is its base plus its damage), and a guest's heap
  filled with millions of stacks as its first screen opened. The count ends past
  32767, the highest damage a stack keeps in a save or a packet. Each stack it
  makes is compared only with the hidden stacks of its item and damage
  (`HiddenStacks`): walking the whole hidden list held a three-pack guest's
  first screen until its host dropped it.

**A guest runs its host's copies.** A guest has no world of its own to settle
with and never needs its own `[mods.prefer]`. A client that joins hosts
(`[host] join = true`) and has a mod no choice settles asks its host before
any game class loads (`ResolveAsk`): the original handshake, then a login
asking for the `plan-query` feature (HOST_CONTRACT.md, "Login negotiation"),
which the host answers with its plan's same-mod lines (`plan conflict
mods.same-mod <mod>: ...: the <ecosystem> copy runs`) as the disconnect
reason, and plays nothing. The host is `lazuli.loader.host.server`
(`host:port`), else `options.txt`'s last server. The answer is kept in
`resolver-host-plan.txt`, which later launches read first; no host named or
none answering leaves the mod unsettled, refused as above. At each login the
guest keeps the host's lines there again (`HostPlans`), and a guest that runs
other copies than its host leaves asking for a restart (`This host runs ic2's
classic copy: restart the game to follow it`), so host and guest always agree
(`ids.same-plan`).

**One mod twice in one ecosystem runs once too.** Two archives that Fabric
runs under one `fabric.mod.json` id are two copies Fabric would pick one of by
its own order (ModMenu Beta 1.8.5-beta.11 and Mod Menu Babric 1.1.1, both
`modmenu`, with two APIs). No copy wins by default here either:
`[mods.prefer]` names the copy by its Fabric version (`modmenu =
"1.8.5-beta.11"`), else a joining client's host runs its own (the plan-query
line `one mod in stationapi twice: the 1.8.5-beta.11 copy runs`), else the
launch is refused before any game class loads, one fix line per copy
(`ResolveSameId`, rule `mods.same-id`):

```
refused mods.same-mod-unsettled modmenu: one mod twice in stationapi (mods/modmenu-1.1.1.jar (stationapi, fabric id modmenu, version 1.1.1); mods/modmenu-1.8.5-beta.11.jar (...)), and Fabric runs one copy of an id; choose it: ...
fix mods.same-mod-unsettled modmenu: [mods.prefer] modmenu = "1.1.1"
fix mods.same-mod-unsettled modmenu: [mods.prefer] modmenu = "1.8.5-beta.11"
```

No world settles it: a mod of one ecosystem saves the same names and numbers
whichever copy ran. The other copy leaves as a blocked copy does (below), but
the mods that only wrote an entrypoint for it stay: **an entrypoint written
for a copy the plan does not load leaves with that copy.** Both menus read
every mod's `modmenu` entrypoint as their own interface, so the one that runs
would stop the start loading a screen written for the other (BetterF3's for
Mod Menu Babric). Before Fabric hands out entrypoints, each whose class
extends or implements a class only the archives the plan does not load define
is taken out of Fabric's table, named (`mods.same-mod-entrypoints: entrypoint
'modmenu' <class> needs <class> of <archive>, which the plan does not load;
left out`; `ForeignEntrypoints`); the mod's other entrypoints run. A launch
whose plan loads every archive is unchanged.

Blocked archives leave discovery (`Discovery`), the StationAPI bridge's
Fabric folder (`PreDiscovery`) and Beta ModLoader's own listing of `mods/`
(`BlockedMods`), so none of their classes is defined. **Beta ModLoader never
lists an archive the 1.2.5 bridge claims** either (the bridge's own claim, not
a guess from the bytes: MangoPack's LegacyFix has a `mod_` class naming
`getVersion` and stays listed): the bridge starts it from its translated
copy, and once no jar-mod class shares its `mod_` class's name, Beta's
ModLoader loaded the archive's own untranslated class (BuildCraft 1.2.5's
`mod_BuildCraftCore` with the classic BuildCraft blocked, Thaumcraft's
`mod_ThaumCraft`) and stopped the start. The findings are
conflicts of the plan, so host and guest agree on them (`ids.same-plan`). The
listing is filtered after ModLoader reads it, so ModLoaderFix's redirect of that
read keeps applying; with nothing blocked or claimed it is left alone. The
1.2.5 mod set the agreement names leaves blocked archives out. A launch with
one ecosystem matches nothing.

**Each copy of a mod keeps its own files, as if it were alone** (rule
`mods.copy-files`, `ResolveFolders`). Only one copy runs, but the game folder
keeps the files of every copy that ever ran there, and a 1.2.5 build of a
classic mod names the same paths as its namesake: both BuildCraft builds keep
`buildcraft/config/buildcraft.cfg` (Logistics Pipes keeps its file beside it),
both RedPowers `config/redpower.cfg`, both IC2s `config/IC2.cfg`. Read by the
other copy, the file hands it numbers it never chose: BuildCraft 1.2.5 read
MangoPack's oil (still 217, moving 218, the classic order) and stopped the
combo host's start ("Oil Still id must be Oil Moving id + 1"). So beside
another copy, a 1.2.5 copy's game folder is `era125/` in the game folder: the
bridge hands its classes that folder for `Minecraft.getMinecraftDir()` and
`mcDataDir` (`OwnFolders`, `Worlds.ownDirectory`), so BuildCraft 1.2.5 keeps
`era125/buildcraft/config/buildcraft.cfg` and writes its own defaults there on
its first launch. A classic, StationAPI or Fabric copy keeps its files where it
names them in the game folder, as alone (the Pitstop Pack's BuildCraft keeps
`config/buildcraft/`, apart from both). Only the copy's own archive moves: an
archive that carries a copy's API (Forestry, Railcraft and Thaumcraft carry
BuildCraft's) keeps the game's folder, and Forestry still finds Extra Bees in
the game's `mods/`; a mod that reads the copy's folder through the copy's own
code (Logistics Pipes asks BuildCraft's `getBuildCraftBase()`) follows the
copy. **A mod in one ecosystem keeps its paths**: a MangoPack, a Pitstop Pack
or a Cross Era Pack alone has no copy and reads exactly the files it read
before. The report names each copy's folder (`files mods.copy-files
buildcraft mods/buildcraft-client-A-core-3.1.5.zip (bridge-1.2.5): era125/ (as alone, its
game folder)`, `files mods.copy-files buildcraft mods/Buildcraft-1.8.0.jar
(classic): the game folder, as alone`), and the JSON plan's
`same_mod.files` gives per mod each copy's `archive`, `copy` and `folder`
(`.` for the game folder). The numbers in `era125/` only reserve, as an
archive's own folder's do (classic id sources, below): they are the 1.2.5
copy's, never a classic copy's content in a world.

### Recipes

The game finds a crafting grid's recipe by walking one list and taking the
first that matches, and keeps one smelting recipe per input item, the last
stored. With several ecosystems that order is only the order their mods
happened to register in. **With ModLoader and StationAPI installed, a crafting
grid, a furnace and a mod reading the recipe list give the recipe the plan
chooses** (`RecipePlan`, `RecipeReaders`, `SmeltingPlan`, rules `recipes.plan`,
`recipes.readers` and `recipes.smelting`):

- Each recipe has an owner, taken when it is added to the game's list or
  table: the first class on the stack that is no platform's (Java, the loader,
  StationAPI's registries and event bus, ModLoader, Forge, Mixin's merged
  code), named `<ecosystem>:<mod>` by the archive the plan loaded it from
  (`classic:mod_IC2`, `stationapi:nfc`, `bridge-1.2.5:mod_EnderStorage`), or
  `game` for the game's own classes (`RecipeOwners`, `RecipeList`). The
  StationAPI bridge's and plain Fabric mods are one family, `stationapi`.
- Of the recipes a grid matches, a mod's whose ecosystem ranks below another
  matching mod's leaves the choice: classic, then StationAPI, then 1.2.5. The
  first left in the list wins, as the game's lookup chooses. So two mods of one
  ecosystem keep their order, and a game recipe no mod removed keeps its place,
  as in each ecosystem alone.
- A mod that removes a game recipe replaces it: allowed, and named
  (`recipes.replaced-game`). A mod that removes the recipe of a mod of
  another, higher-ranked ecosystem has the removal undone (`recipes.removed`).
- A player puts mods ahead of the order in `lazuria.toml`:

```toml
[recipes]
first = ["nfc", "mod_IC2"]   # Fabric ids and mod classes, the first wins
```

- Recipes of a mod the same-mod rule blocks never exist.

**A furnace's input has recipes in three tables, and the plan asks all
three.** The game's table by item id holds ModLoader's, Forge's and the 1.2.5
bridge's `addSmelting(id, result)`; StationAPI's `SmeltingRegistry` puts
recipes by stack (id and metadata) or by tag in the same table; Forge 1.2.5's
`addSmelting(id, metadata, result)` is kept by the bridge (`Smelting`), and the
plan keeps a copy with its owner. The furnace's read of its result
(StationAPI's lookup by stack and tag, the bridge's by metadata, the game's by
id) becomes the plan's (`RecipeSites`): of the recipes the stack in the furnace
matches, in the order each ecosystem's furnace looks alone (StationAPI's keys
in the order they were stored, then the metadata recipe, then the recipe by
id), a mod's whose ecosystem ranks below another matching mod's leaves, and
the first left wins. Forge's `getSmeltingResult(stack)`, which 1.2.5 machines
call, answers the same. The table keeps what the plan keeps (`SmeltingTable`):
a store by id or by stack over a recipe of the same item that a mod of a
higher-ranked ecosystem stored is not kept, and a store by id of such a mod
takes the lower-ranked stacks of its item out; over the game's recipe or one of
its own ecosystem's it replaces it, as alone. So a recipe viewer or another mod
reading the table finds what the furnace does. A tag stays in the table; only
the furnace and Forge's lookup weigh it against a higher-ranked mod's recipe
for each stack (a mod's own call of StationAPI's `getResultFor` reads
StationAPI's lookup over the plan's table).

**A mod that reads the recipe list gets the list in the plan's order.** A
recipe viewer (How Many Items, Always More Items), Crafting Table II, an
auto-crafting table (Tube Stuff's) or Project Beta Expanded's stack crafting
walks the crafting manager's list itself and takes the first recipe a grid
matches. The manager's getter gives them a view of the list (`RecipeView`),
settled where the game's start ends from the example grids the plan asks
(`RecipeReaders`): a recipe the plan overrules on its own example grid and
chooses on none is left out, and a recipe the plan chooses over one listed
before it goes just before that one. Each grid's first match in the view is
the plan's choice; a grid where it still is not is named
(`recipes.readers-differ`). Writes through the view (a mod adding or removing
a recipe) go to the game's list. The game's lookup and the plan's lines read
the list itself.

**A classic mod reads the smelting table by item id.** The game's table has
numbers for keys, and a classic mod that walks it takes each key for one (How
Many Items' smelting page). Such a mod's read of the table gives a view
(`ClassicSmelting`, rule `recipes.classic-smelting`): the recipes by id, then
StationAPI's by stack under their item's id where the item has none by id. Its
writes go to the table.

Where the game's start ends, the plan reads each recipe's example grid (its
ingredients in place; a shapeless recipe's in a row; an ingredient of any
metadata as metadata 0, an ore name's first item), asks every recipe that
shares an item with it, and writes one line per grid that recipes with
different outputs match, with each owner, output and the plan's choice, one
line per furnace input (an id, a stack, an id and metadata) that recipes with
different outputs match, and the readers' count, to `resolver-recipes.txt`
beside the id record and to the log; a recipe whose ingredient is a StationAPI
tag has no example grid or input, and is asked by the others'. Items are named
by StationAPI's registry, so a host and a guest name them alike. The lines'
SHA-256 joins the host's plan lines (`plan recipes <hash> <count>`): a guest
whose recipe plan differs leaves, so its crafting preview is the host's.

```
recipes.conflict stationapi:hauntedsands hauntedsands:sugar_cube:0x1 | classic:mod_mocreatures modloader:item_4032:0x1 -> classic:mod_mocreatures modloader:item_4032:0x1 (a mod of classic ranks first)
recipes.replaced-game minecraft:piston:0x1: stationapi:nfc removed the game's recipe -> allowed
recipes.readers 63 of 63 grids: a mod walking the list finds the plan's recipe first; 38 recipes the plan overrules left out
smelting.conflict <item>:<metadata>: <owner> <output> | <owner> <output> -> <owner> <output> (<reason>)
```

The plan is the lookup's own order whenever one ecosystem's mods match: a
launch with one ecosystem changes nothing, and none of these sites is patched
without both ModLoader and StationAPI. In the full combo (the default Pitstop
Pack, MangoPack, Iron Chests, EnderStorage, BuildCraft, IC2 and RedPower 1.2.5,
the fourteen mods settled to their classic copies) no furnace input has
recipes of two ecosystems: StationAPI's stack recipes there smelt items no
other mod smelts (coal, redstone and lapis ore, glass), and the 1.2.5 mods
with recipes by metadata (IC2's iron ingot into refined iron, Thaumcraft's
greatwood) are blocked copies with the classic copies chosen. With `ic2 =
"1.2.5"` IC2 1.2.5's recipe by metadata is the furnace's: a guest smelts an iron
ingot into its refined iron there.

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
| block, item | each number a classic mod claims | classic | `reserved`: StationAPI numbers around them |

#### Classic id sources

With classic mods and another ecosystem installed, the plan reads the numbers
the classic mods claim before launch. An item's number is the one the game
indexes it by: its config id plus 256.

| Source | Read from | Gives | Owner named |
| --- | --- | --- | --- |
| ID Resolver | `config/IDResolverknownIDs.properties` | the number it gave each ask | the mod class (`mod_IC2`) |
| Forge config | `config/**/*.cfg`, and `config/**/*.conf`, with categories in braces | the `block` and `item` categories | the file (`config/IC2.cfg`) |
| ModLoader properties | `config/**/mod_*.cfg` | each property named for a block or item id | the file (`config/mod_Aether.cfg`) |
| Mod property files | `*.properties`, `*.props`, `*.txt` beside the game and in a mod's own folder under `mods/`; a `config/**/*.cfg` of neither shape above | each property whose name ends in `blockID` or `itemID` | the file (`MineColony.properties`) |
| Last launch | `resolver-classic-ids.txt` | the numbers the classic mods registered | none |

**ID Resolver.** Its line `BlockID.<name>|<mod>|<asked>=<given>` gives the
number `<given>`, above 255 too. Its item numbers are already the game's index.
With ID Resolver installed (a jar-mod holding `IDResolver.class`), a config ask
of the same mod that its file records is left out: the number it gave wins.

**Forge config.** Only the keys inside `block { }` and `item { }` count; the
`general` category holds screen ids and settings.

**ModLoader properties.** A property counts when its name holds `id` and
`block` or `item`, and not `entity` or `gui` (`idBlockQuicksoil`,
`idItemKey`); a block property is a block, else an item. Properties with other
names are read from the last launch's record instead.

**Mod property files.** A classic mod may keep its ids outside `config/`:
MineColony's `MineColony.properties` (`MinerBlockID=850`), Zipline's
`mods/zipline/zipline.txt` (`rope.blockID=31200`, `arrowRope.itemID=31204`).
A property whose name ends in `blockID` or `itemID` (dots and underscores
ignored) counts, so those numbers are reserved on a first launch too, before
any record exists. A config file with no categories that is no `mod_*.cfg`
reads the same way: CodeChickenCore's `config/EnderStorage.cfg` keeps the
ender chest's number as `block.id=1451`. Unread, a guest given the host's file
numbered a StationAPI block there (Tropicraft's foliage) before EnderStorage
asked for it, and stopped (`ids.conflict block 1451`).

**Last launch.** The stationapi adapter writes the record when ModLoader's
mods have registered (`ClassicEntries`): `<kind> <id>` per classic block and
item, and `conflict <kind> <id> <name>` per classic entry that asked for a
number `<name>` held. Each launch that gets there replaces the file; a launch
that stops earlier leaves the last one. It covers mods with no config file and
ids hard-coded in a mod.

**Reservation.** With StationAPI installed, each claimed number is reserved: a
block's among the blocks and the items (a block's item has its number), an
item's among the items, and among the numbers StationAPI gives its own blocks,
whose block items take them (`StationReserved`, rule
`ids.station-around-reserved`; StationAPI's fluids took RedPower 1.2.5's item
defaults before). With the 1.2.5 bridge installed too, 1.2.5's discs Beta
lacks (items 2258 to 2266) are reserved: the bridge builds them at 1.2.5's
numbers when a 1.2.5 mod reads them (Thaumcraft does), and StationAPI numbers
its own items from 2258, so a first launch stopped on Better Than Modern's
carrots and discs there (`ids.conflict item 2259`). The block and item constructors' head (sites
`registry.block-id`, `registry.item-id`) gives a block or item StationAPI
numbers itself the next number its registry has not handed out and the plan
does not reserve. A reserved classic block above 255 is no conflict. Each
machine reads its own files, so the reserved lines stay out of the host's first
packet; the id tables the host sends compare the numbers given.

#### Classic id findings

**Two classic mods claiming one number is a named finding, never settled
silently.** The plan compares the claims from config files, and from ID
Resolver when it is installed; two files or classes of one mod (`IC2.cfg`,
`mod_IC2`) are one claimant.

| Finding | When | Table | Resolution |
| --- | --- | --- | --- |
| `ids.claim` | several mods replace one game block (1-96) or item (256-359, 2256-2257) | conflicts | a classic mod replacing a game entry takes its number: the last to load |
| `ids.claim` | several mods ask for one number and ID Resolver is installed | conflicts | ID Resolver gives each ask its own number as the mods register |
| `ids.claim` | the last launch found a classic entry on a number a StationAPI name held | conflicts | reserved: StationAPI numbers around it |
| `ids.classic-collision` | several mods ask for one number, without ID Resolver | refusals | none: the launch stops |
| `ids.classic-collision` | ID Resolver's file gives one number twice | refusals | none: the launch stops |
| `ids.classic-collision` | the last launch found two classic entries on one number | refusals | none: delete `resolver-classic-ids.txt` once one moves |

A refusal stops the launch before any game class loads, naming each refused
number. The dry run prints the same lines and exits 1:

```
conflict ids.claim block 130: several classic mods ask for one number -> ID Resolver gives each ask its own number as the mods register
refused ids.classic-collision block 195: claimed by config/mod_Aether.cfg config/mod_Zeppelin.cfg
```

A plan with one ecosystem reads no claims and has no findings.

**A number two owners claim is a named conflict (`ids.conflict`), not a
crash later.** At registration:

- StationAPI's registries are read once the classic mods have registered
  (`StationIds`): each block and item by its name, the classic mods' under
  `modloader:<kind>_<id>`. A classic block numbered 256 or above (a jar-mod that
  widens block ids) that the plan does not reserve is logged as `ids.unreserved`:
  StationAPI numbered nothing there this start, but nothing yet keeps a world
  StationAPI saved earlier from numbering one of its blocks there (MangoPack's
  fixed-config blocks 850-858 and 31200-31202 are such on a first launch; the
  last launch's record reserves them from the next). A classic entry asking for
  a number a StationAPI name holds: conflict. A second classic entry on a number
  a classic entry holds is left to the classic side, as without StationAPI:
  StationAPI's registry keeps the first. A classic mod replacing a game block or
  item takes its number, as it always did. A classic block or item is named
  under the number the game indexes it by once made (`Block.id`, `Item.id`):
  ID Resolver gives an entry another number than the one it asked for, after
  StationAPI reserved the asked one, so the reservation moves to the given
  number. Named under the asked number, the entry would sit unnamed in the
  world's chunks, which StationAPI cannot save. **Of two classic entries on one
  number, the one the game's table holds gets the name**: a mod that puts its
  own item on its block's number (BuildCraft's engines, Better Than Wolves'
  items) replaced the item ModLoader made for the block, as the game sees it
  (`ClassicEntries`, rule `ids.classic-current`). **A classic block on another
  block's number gets that number's block item** in StationAPI's block-to-item
  map, as the game's item places whatever block holds its number (BetaTweaks'
  tall grass: `ClassicBlockItems`, rule `blocks.classic-items`).
- The 1.2.5 facade's entries, owned `bridge-1.2.5:<mod class>`, go into the
  same record; a number already recorded for another owner is a conflict.
- **A 1.2.5 number never lands on another ecosystem's.** StationAPI numbers
  its own entries before the 1.2.5 mods start, so on a first launch, with no
  record yet, the bridge gives each new 1.2.5 number one no ecosystem holds:
  its block and item slots empty, not reserved by the plan, not handed out
  before. A configuration's new block or item id keeps its default when that
  is so, else takes the highest such number whose two neighbours are free too
  (the highest such number when none has that room), wide when StationAPI widens
  the tables (`Ids`, rule `ids.era125-choice`); Forge's file saves it, and the
  next launch's plan reads the file (`era125/` and `config/`, above) and
  reserves it before StationAPI numbers. A block asked next to the one asked
  just before keeps that neighbour (BuildCraft's still and moving oil:
  moving = still − 1), the earlier moved while it is not made yet when it got
  its own default; one that had moved already stays, since its mod may have
  read it (Extra Bees' hive, saved in a world under a number its file no
  longer held)
  (`Configuration`, rule `ids.era125-neighbours`). A mod's own search for a
  free block number, a loop over the block table bounded by 255
  (CodeChickenCore's `getFreeBlockID`, RedPower's `Config.getBlockID`),
  searches the wide table, where a number whose item slot is held reads as
  taken (`BlockSearches`, rule `ids.era125-search`). Only the loop's own reads
  do: RedPower's check of its configured number, before its search, reads the
  game's table, where a number its own file claims (reserved by the plan)
  read as taken and stopped a guest given the host's file ("BlockID 31584
  occupied"). RedPower 1.2.5's own search for a free item number
  (`Config.getItemID`, from 1024 where its default is held) returns the table
  index it found but saves the index less 256, and its item's constructor
  raises the returned number by 256 again: the index stays free, so each later
  item saved the same number (768) and the next launch, or a guest given the
  file, stopped on "ItemID 768 exists". A per-mod patch for RedPower Core
  2.0pr5b2, matched by its archive's SHA-256 (`src/mods/patches/redpower`),
  returns the number the search saves, hands it to the bridge, and lets the
  search read the bridge's item view (`Ids.searchItems`: a number a mod's own
  file claims or the bridge handed out reads as taken). An item whose code asks a
  fixed number another ecosystem's item holds (BuildCraft's gates and pipe
  wires) gets the number `config/bridge-1.2.5.cfg` gave it, else the highest
  free one, saved there in Forge's item category as `<class>.<asked>`, which
  the next plan reserves as any Forge file's (`FixedIds`, rule
  `ids.era125-fixed`). **A 1.2.5 game block or item never lands on another
  ecosystem's.** The bridge builds the 1.2.5-only blocks and items a mod
  reads (`Block.VINE`, `Item.BLAZE_ROD`) at 1.2.5's numbers, after the
  classic mods registered; MangoPack's ID Resolver hands a game-package class
  its asked number, so the 1.2.5 cauldron, vines and stone bricks took the
  places of IC2's machines, RedPower's lamps, Equivalent Exchange's dark
  matter and Better Than Wolves' items (48 entries in the combo with
  Thaumcraft, Forestry and Railcraft): a world's IC2 machines read as
  cauldrons. With several ecosystems the bridge copies the tables before each
  such block or item is built; one built over another mod's gives the number
  back and takes the number `config/bridge-1.2.5.cfg` gave it before, else
  the highest free one, saved there as `minecraft125.<kind>.<asked>` (Forge keys are letters, digits and dots)
  (`Displaced`, rule `ids.era125-vanilla`). A new item property whose default
  a game item holds keeps the default, as alone: the number is no item's
  (Extra Bees keeps its first bee species, 65, among its item ids; moved to
  the highest free item number, it ran past Forestry's allele table). A
  Forge-format `.conf` file (Forestry's `config/forestry/base.conf`) is read
  as a Forge `.cfg` (classic id sources, above): Forestry numbers its crates
  late in its start, and Extra Bees' new machines took two of their numbers.
  A guest given the host's configuration files takes
  the host's numbers on its own first launch, without the host's record. A
  guest whose files differ from the ones the host's first launch read (more
  claims, fewer) can number the new ids apart, and leaves naming the entries
  it lacks. Alone, a 1.2.5 mod keeps Forge's rule.
- Block render types are numbers too: Beta's ModLoader and the 1.2.5 bridge
  both count them from 1000. With Beta's ModLoader in the game the bridge
  takes its types from Beta's counter (`Models`, rule `models.one-counter`);
  before, EnderStorage's ender chest took MangoPack's zipline's type, and
  drawing it stopped the client.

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
arrives, then compares the tables as above. StationAPI's remap renumbers every
item stack the process holds; the client builds a packet's stacks when it reads
the packet, before it handles the lines, so the inventory sent right behind
them was already built in the host's numbers and was moved as the guest's own:
a rejoining guest saw its Microblocks items as other items, another set on each
join, while the host kept and saved the right ones. **Stacks read from the host
keep the host's numbers**: the stacks of packets read but not handled yet keep
the numbers they were read with (`EarlyStacks`, rule
`ids.host-numbered-stacks`). On a Pitstop Pack host with
Microblocks, NyaLib and BuildCraft, a guest renumbers 1550 entries and joins.
The lines leave out StationAPI's stats named `modloader:`: such a stat
belongs to a StationAPI item and is named by the item's number, which the two
processes give apart before the guest renumbers, so the same stat would carry
two names (`ids.station-classic-stats`). A guest that still cannot take a line
names, in its leaving message, the first entries it lacks.
The plan lines a guest compares name each block and item by its number; once
the guest took the host's numbering they are read again from its renumbered
registries, so entries its own start numbered in another order (New Frontier
Craft's and BuildCraft's fluids) compare as the host's (`StationIds`, rule
`ids.renumbered-agreement`).

StationAPI's blocks above 255 do not fit the protocol's byte. The plan turns
on wide ids (`ids.extend=on`, `ids.extend.storage=loader`, unless the player
set them): the wide-ids adapter carries the full ids to guests, next to each
chunk and block packet. StationAPI's own worlds keep their blocks in its
flattened chunks, and so does the world of a guest whose host shares its
StationAPI numbering ("Guest worlds" below). Any other joined world has the
game's chunks of one byte per block, and there the adapter keeps the high bytes.

Registration timing is part of this table. StationAPI freezes its registries
while the game starts; ModLoader used to start later and could not register
its stats. ModLoader now starts before the freeze, and what the classic mods
put in StationAPI's registries is named `modloader:<kind>_<id>`
(`ModLoaderTiming`, `ModLoaderEarly`, `ClassicEntries` in the stationapi
adapter).
A StationAPI mod asks Fabric for the mod of a name's namespace, so Fabric gets a
mod `modloader` with no files (`ClassicContainer`, rule
`mods.classic-container`).
The 1.2.5 bridge starts its mods at the same place when StationAPI shares the
game (`registries.open`, rule `start.registries-open`): at the game's start's
end, where it starts them otherwise, StationAPI no longer takes a block.

### Dimensions

A saved world names its dimension by a number. MangoPack's dimension API
(Shockah's `DimensionBase`, which its World copy asks for the provider) and
StationAPI's dimension registry both answer "which provider has number n".
The owner of each number decides:

| Number | Owner | Who opens it |
| --- | --- | --- |
| held by a StationAPI mod (a registry name outside `minecraft:`) | stationapi | StationAPI's provider |
| held by a classic `DimensionBase` other than the Overworld and the Nether | classic | the jar-mod World's own choice |
| the game's (0, -1; StationAPI's unused Skylands 1) | the World a jar-mod replaced | that World's own choice, as without StationAPI |

**A number both a StationAPI mod and a classic dimension claim is a named
conflict (`ids.conflict dimension <n>`), not one opened as the other.** The
record lists each mod dimension (`dimension <n> <name>`, classic ones as
`modloader:<class>`), so guests compare them with the other ids; a world
opening a contested number stops with the same conflict. The dimension lines
are recorded where the game's start ends (below), once StationAPI registered
its dimensions. The loader does not touch StationAPI's dimension registry
before: a registry loaded by then is frozen empty with the others, and
StationAPI could no longer register the game's dimensions.

In the World copy, the loader puts the game's choice back in front of the
copy's own (`DimensionChoice`): StationAPI's mixins find the game's test and
lookup there, and the provider they give stands only when `DimensionOwners`
says the number is a StationAPI mod's. The copy's read of the number goes
through a method of its own, so StationAPI's redirect of that read never feeds
`DimensionBase` its "registered" answer instead of the number.

Not built: StationAPI numbering its mods' dimensions around the classic ones
(today a shared number is the conflict above), and travel. A portal of one
API into the other's dimension, and Mango's respawn in a StationAPI dimension,
still ask only their own API.

### Guest worlds

**A guest's world is StationAPI's, as on StationAPI's own server.** StationAPI
takes a server that does not greet it for one without StationAPI and gives its
client the game's chunks. Those hold no block state, and none of the mixins
StationAPI's mods put on StationAPI's chunk runs there: NyaLib and Catalyst tell
a new block entity its block from such a mixin, so RetroStorage's advanced
assembler opened with 27 slots on the host and 9 on the guest, whose game
stopped on the first slot it lacked. Once a guest took its host's StationAPI
numbering, the worlds of that connection get StationAPI's chunks
(`GuestWorlds`, rule `blocks.guest-chunks`). The host's chunk packets stay the
original ones; the guest writes their bytes into StationAPI's sections, each
wide id whole, with no block callback (`GuestChunks`).

**The states travel behind the block packets.** The original packets carry a
number and metadata per block. Behind each, the host sends the StationAPI block
states of its region that are not their block's default, and the guest writes
them (`GuestStates`, rule `blocks.states`,
[host-states.format](../src/multiplayer/formats/host-states.format)).

A broken block's event is written with StationAPI's widths on both sides, 28
bits of number; the guest reads it so too, where it took the low 8 bits for a
host without StationAPI and played another block's particles and sound.

A mod that asks StationAPI for the server's mods reads an empty list on such a
connection (`GuestWorlds.hostMods`, rule `packets.host-mods`), where StationAPI
has null for a server that does not greet it. Release Tweaks asks at each use
of a block, whether to send a placement packet of its own, and ended the game
on the null. The host runs the client game and lacks the server half such a
packet goes to, so "none" is the answer that makes the mod send the game's own
packet. A server that is no loader host keeps StationAPI's answer.

### Block storage

**One block store per world: with StationAPI installed, its flattened chunks
hold every block id.** Classic wide ids (MangoPack's, up to 16 bits) are
reserved in StationAPI's numbering (above), so they live in the same store. A
jar-mod's own wide-id read of a chunk (`MangoBlockIds.blockId(chunk, index)`:
the chunk's byte plus Mango's `upperBlocks` byte) is put back to the game's
read, `chunk.blocks[index] & 255`, where StationAPI's mixins redirect it to
its store (`ChunkReads`). Mango's `upperBlocks` stays empty in such a world.

A jar-mod chunk generator may fill a new chunk's own arrays instead of the
array it made the chunk with (NetherCraft's Nether writes `chunk.blocks` and
Mango's `chunk.upperBlocks`). StationAPI makes each new chunk a flattened one,
which has neither array. The generator's reads of them get the array it made
the chunk with, and a high byte array of the loader's; when the generator
returns the chunk, its blocks go into StationAPI's store, a wide id by its full
number (`ChunkWrites`). A chunk with its own arrays keeps them.

**Slot 0 of the game's block table holds StationAPI's air.** StationAPI's
flattened chunks look the air up there whenever a block is set to 0. A classic
mod's store of null there (Single Player Commands empties it as a player
starts) is taken out of the mod's code (`ClassicAir`).

**A classic mod's block read under a chunk stops as on Beta.** Beta's chunk
throws for a height under 0 (a negative index of its block array); StationAPI's
flattened chunk answers air. Millenaire scans a village's columns up to 127 with
a byte that wraps to -128: on Beta the exception ends the scan and the village
is given up, with air the scan never ended and a new world never opened. The
reads in classic mods' code check the height first (`ClassicDepth`);
StationAPI's own mods keep its answer.

Not built: carrying a MangoPack world saved without StationAPI into
StationAPI's store. Its high bytes are under Mango's own chunk tag, which
StationAPI's conversion does not read.

### Textures

**With ModLoader and StationAPI installed, StationAPI's atlas owns the terrain
and item textures.** StationAPI answers `/terrain.png` and `/gui/items.png`
with its atlas and draws only the texture binders that name an atlas sprite.
A classic binder (ModLoader's `ModTextureStatic` and `ModTextureAnimation`, a
mod's own `TextureFX`) names none: it would size itself from the atlas as if it
were the terrain image, and be drawn over the atlas's corner.

Each class that extends the game's texture binder in a mod gets the name of
the atlas sprite of its index (`ClassicTextures`): the terrain's sprite, or
the items' when its image is 1. Where it measured the bound texture
(`glGetTexLevelParameteri` for the width or height), it reads 16 tiles of that
sprite's size, as it would read a texture pack's terrain. StationAPI then
draws the binder into that sprite. A binder whose index the atlas has no
sprite for is not added to the texture manager: a `textures.owner` line names
it, and it is never drawn into another sprite. A launch without ModLoader
changes no binder.

**The classic indices past the game's 256 get atlas sprites of their own
numbers.** InfSprites makes ModLoader's index tables longer than the game's 256
sprites of each image, and MangoPack's mods take indices from there (terrain to
396, items to 466: 226 binders, and the blocks and items that show them).
StationAPI numbers the sprites its mods add from 256 too, each time it builds
its atlases, so a classic index past 255 named some StationAPI mod's sprite.
With ModLoader and StationAPI installed and a table longer than 256, the
stationapi adapter listens first to StationAPI's texture registration
(`ClassicSprites`, rule `textures.classic-sprites`): each atlas, still holding
the game's 256 sprites, gets one sprite per index up to the highest ModLoader
handed out, in order, so the sprite's number is the classic index, and
StationAPI's mods' sprites come after. The places of the game's own sheets
the game leaves free (93 of the terrain's, 133 of the items') are the first
ModLoader hands out, and StationAPI names no sprite there: they get one too,
with or without InfSprites. StationAPI draws every sprite without a source at
one place, its missing texture, where the binders drew over each other and
every NetherCraft item had one icon. Its reader of the atlas's sources
(`AtlasLoader`) so gets the game's two sheets cut into their 256 places, which
keeps what a jar-mod's sheet has there, and a blank sprite per index past them
(`ClassicCells`, rule `textures.classic-cells`). Each such binder is then added and
drawn into its sprite (`textures.classic-sprites: StationAPI's terrain atlas
holds the classic indices 256 to 396`); none is left undrawn. An atlas that
already holds more than the game's sprites at that point gets none, logged.

**The game's renderers stay in place.** InfSprites draws indices past 256 by
putting a subclass of its own for each renderer (world, chunks, blocks, items,
particles, texture manager), whose methods are copies of the game's. With one
atlas they have nothing left to do, and they hide each mixin StationAPI and its
mods apply to the game's methods: items showed pieces of the atlas, and
UniTweaks' render distance never reached the world renderer, which laid the
world out again in each frame (no terrain, 4 frames a second, and a crash as
the inventory drew the player before a world was ever drawn). The subclasses
lose their copies and are not put in place (`AtlasRenderers`, rule
`textures.atlas-renderers`); the long index tables stay.

A mod made for InfSprites asks it for the image or the tessellator of an
index's sheet (Portal Gun's blocks, ziplines, items in BuildCraft's pipes).
Nobody draws those tessellators here, so portals, grids and panels were
invisible. Such a mod gets the game's tessellator and the atlas, and the loader
keeps the sheet it asked for: the coordinates it gives next name sprites of
that sheet, until the next block or the next sheet asked for.

**A binder of its own image draws there.** A binder class that replaces the
game's `bind` draws into its mod's sheet (Forestry's and Railcraft's liquids).
StationAPI's tick binds nothing, so such a binder was drawn over the atlas
sprites of the same numbers: stone, dirt, gravel and glass. It binds its sheet
first, and the atlas is bound again after it (`OwnImages`, rule
`textures.own-image`).

**A mod's own sheet keeps its coordinates.** Forge 1.0.6 and 1.2.5 give a
block or item a texture file of 16 by 16 sprites, and a mod's renderer binds
one itself. StationAPI's renderer turns each index into atlas coordinates,
whatever is bound. The loader notes each texture the game and the mods bind;
while it is not the atlas, StationAPI's handlers give the game's coordinate
back, and StationAPI's item renderers bind the item's file and draw its index
there (`OwnSheets` and `SheetSites`, rule `textures.own-sheet`).

**A classic mod's own quads on the terrain find their sprite.** RedPower's
covers and BuildCraft's entities work a quad's coordinates out of an index,
for a sheet of 16 by 16 sprites. With the atlas bound those coordinates show
other sprites, so once a classic mod's class has given the fourth vertex the
quad moves to the atlas sprite of that index (`SheetPlaces` and `SheetQuad`,
rule `textures.sheet-places`). A quad over several sprites stays, as do the
display lists a mod compiles before StationAPI has built its atlas.

StationAPI asks its resource packs first for each texture pack resource, and
refuses a path that is no resource name (Xie's `orange juice.png` has a
space) with an exception. A path StationAPI cannot name is no resource of its
packs, so with ModLoader installed it is asked as one they do not hold, and
the texture pack serves it as before (`ResourceNames`).

### Classic animals

**A classic mod's animal answers a player's click itself.** Better Than Modern
redirects the player's click on any animal to its feeding, which never asks the
animal's own answer. Its pack has the game's animals; MangoPack and the 1.2.5
mods bring animals a player rides, opens or feeds, and none of them answered:
the travelling trunk of Thaumcraft stayed shut. Where the clicked animal's
class, or a classic one it extends, has an answer of its own, the click goes to
it (`ClassicAnimals`, rule `entities.classic-animals`). An answer that ends in
the game animal's still reaches the feeding there. The game's animals and
StationAPI mods' stay Better Than Modern's, as in its own pack.

### Screens

Two packs' mods add buttons to one screen without knowing of each other. The
resolver leaves their layouts alone but on two screens. The first is the one that
makes a world. MangoPack's world settings move "Create New World" and "Cancel" to the
bottom edge, Hardcore puts its button where that is free on the game's layout,
and on a window of 480 pixels the second lies over the first two. The game hands
a click to each button under it, so the world started, Hardcore's action then
ran on the screen already left, where Aether's copy takes the player away, and
the game ended. Before the screen draws, a button that covers an earlier one
moves beside another one, as half a row when a whole one has no room
(`CoveredButtons`, rule `screens.new-world-buttons`).

The second is the pause menu in a world of one's own. BetaLAN halves "Options"
for its "Open to LAN", a whole row on the game's layout; MangoPack's photo mode
has "Options" on half a row already, and neither text fitted its quarter.
"Options" gets its half back and "Open to LAN" a row under the last one (rule
`screens.halved-button`).

Each tick Aether puts its own inventory, with the accessory slots, in the place
of the game's. BHCreative's creative list is part of the game's screen, so a
creative world had no list. A ModLoader mod's tick that looks for the game's
screen does not find it while the creative list is open in it (`CreativeInventory`, rule `screens.creative-inventory`). The
list's inventory tab closes the list, and Aether's inventory comes as before.

### Sounds

The game fetches its sounds from an index that is gone, then registers each
name. MangoPack's copy of the download thread fetches nothing and registers what
the index names; alone it finds no index and takes the files on disk. A mod of a
StationAPI pack answers for the index, so beside it the copy registered names
without files (`random.explode`), and the game's sound library never comes back
from such a file: the first explosion stopped the game. The sound manager takes
no file that is not there (`MissingSounds`, rule `resources.missing-sounds`).

### The start's end

**With ModLoader and StationAPI installed, the game's start ends where it
opens its title screen.** The start (`Minecraft.init`) opens the title screen
as its last act; StationAPI's mods do their start's end work after it:
StationAPI registers the game's dimensions at the start's tail, then posts its
init-finished event and checks its registries once the start returns. A
ModLoader mod may run the whole game loop inside that title screen
(BetaTweaks' `GuiInitialHijack`, until a world opens), and a world opened from
there found no dimension, on a real client as on the host.

The mixin callbacks at the start's tail and right after the start, those that
ignore their `CallbackInfo`, move to just before each title screen opening, in
their order; then the loader records the mod dimensions (`StartEnd`).
Callbacks of another shape, and the loader's own hook at the start's end, stay
where they are. A title screen opening a mod wrapped (MixinExtras'
`@WrapOperation`: UniTweaks chooses the title screen) counts as an opening. A
launch without both changes nothing.

ModLoader itself starts earlier than on its own, where StationAPI's registries
are still open (`ModLoaderTiming`): right after the texture manager, before
the game makes its text renderer. A mod that measures text while it loads (a
button made in `mod_Nether`'s constructor, which Translated Legacy measures)
found none, so the game's text renderer is made first, as the game makes it
(`ModLoaderEarly`, rule `start.text-renderer`). The game then makes its own
game renderer over the one ModLoader and its mods had set, so the one they left
is made again after it: ModLoader's proxy, or a mod's over it. OverrideAPI's
gives a screen the buttons of other mods (`ModLoaderEarly`, rule
`start.mods-renderer`).

### Class ownership

A game class can be replaced by a jar-mod, changed by the loader's compat
transforms and mixed into by StationAPI. The order is fixed:

1. jar-mod copy replaces the game's class (`REPLACE`, before Mixin), and gets
   the Fabric mods' access wideners Knot gave the game's class (a merged JAR
   would have given them the copy: Glass Networking widens `Minecraft.INSTANCE`);
   with several ecosystems installed, the copy of the class Fabric writes its
   mods' start into (`Minecraft`) starts them where its constructor ends
   (`FabricStart`), on a host, a guest and a player's client alike;
2. the copy is reshaped to the game's class shape so mixins find their
   targets (`jar-mod-compat`);
3. Mixin applies every mixin, MixinExtras' late injectors included;
4. the loader's `PATCH` transforms run on the result (`PipelineExtension`
   keeps them after MixinExtras), JarModAgent's transforms among them.

**The jar-mod's copy owns the code it rewrote.** With several ecosystems, an
injection of a Fabric mod's mixin into a class a jar-mod replaced is applied as
optional: an injection point the jar-mod's code no longer has (a call, a
constant, a string MangoPack's copy changed) leaves the copy's code as it is,
and a required one that injected nothing is named on the log
(`classes.jar-mod-code <class>: <mixin>.<handler> found no injection point`;
`JarModInjections`). The mixin's other targets keep their requirements. In the
full combo 62 injections are named so, among them Translated Legacy's pause
menu strings and Better Than Wolves' cake (MangoPack's own Better Than Wolves
rewrote the cake).

**A mixin that took a code site first keeps it.** JarModAgent's transforms run
after the mixins (step 4); with several ecosystems one whose target is gone is
logged by its library and skipped, where the library would end the process
(UniTweaks' front view over FrontViewMod's: `AgentLibrary`, rule
`classes.agent-after-mixins`).

**A call two mods redirect belongs to the redirect Mixin applies first.**
Mixin replaces a call once: a later `@Redirect` of the same call finds
nothing and, when required, ends the game's start. Before Mixin applies a
class's mixins, a redirect whose call (its target method, its point's kind and
the member it redirects, read through its mixin's refmap) an earlier mixin of
another mod also redirects is applied as optional; once the class is done, one
that redirected nothing is named (`classes.redirect-owner: <class>: <mixin>.<handler>
(<config>) redirects a call <mixin>.<handler> (<config>) redirected first; the
first redirect stands`; `RedirectOwners`). Customizable Player Models
redirects the cape texture call MinecraftCapes redirects; Accessory API
redirects the inventory screen's title text Animated Menu redirects (each
the first, by Mixin's order). The losing mod's other handlers apply.

**A method a mod's mixin overwrites belongs to that mixin.** Mixin refuses
another mixin's injection into a method a mixin merged over the class's own
(an `@Overwrite`, or a concrete method of the same name and descriptor),
unless the injecting mixin's priority is above the overwriting one's or the
point is a plain `HEAD`, `RETURN` or `TAIL`; the refusal ends the game's
start. Before Mixin applies a class's mixins, such an injection is left out of
that class, named (`classes.overwrite-owner: <class>: <mixin>.<handler>
(<config>) injects into <method>, which <mixin> (<config>) overwrites; the
overwrite stands`; `OverwriteOwners`): New Frontier Craft's ice block replaces
the break that melts ice into water, and Midas Touch's hook in that melt
stays out. The overwrite is the mod's own rewrite of the method, as a jar-mod's
copy is (above).

Both rules hold in any launch, one ecosystem too, and act only where Mixin
would end the game's start: a launch that starts without them applies the same
injections with them, and only gains the named lines of redirects that lost a
call (Pitstop alone: FOV Slider's FOV read, which RetroSprint redirects first
and which FOV Slider leaves optional).

**A mixin's own state is made before the jar-mod's constructor body.** With
several ecosystems, in a game class a jar-mod replaced, a Fabric mod's handler
at a constructor's tail whose only work is putting new objects, made with no
arguments, in fields its mixin added runs right after the super constructor
(`MixinStateFirst`, rule `classes.mixin-state-first`). The jar-mod's copy owns
the constructor's body, and that body can reach the mod's other handlers
before the tail: MangoPack's World makes its spawn area inside its
constructor, a TelsTerrain spring flowing there drops an item, and Good
Clumps' entity handler gave it to an item tracker its tail had not made yet
("itemTracker is null"). A handler that reads anything, takes an argument or
sets a field the class had, and a constructor that hands over to another of
its own, stay where Mixin put them; each move is logged
(`classes.mixin-state-first: <class>: <handler> makes its mixin's state after
the super constructor`).

**A method a jar-mod's copy adds runs as the `super` of a mixin's override.**
A mixin's method the game's class does not declare is an override that calls
`super`. Where a jar-mod's copy of the class declares it, Mixin takes the
copy's for the game's and puts the mixin's over it. PlayerAPI's copy of the
client's player adds the death that tells each mod's player base; Good Death
Messages' override took its place, and no classic mod heard of a death:
Accessory Drop left the Aether's accessories where they were. The copy's method
keeps a name of its own and the mixin's `super` call goes to it
(`JarModSuper`, rule `classes.jar-mod-super`), each one named
(`classes.jar-mod-super: <class>: a mixin's <method> calls the jar-mod's, which
it would have replaced`). A method the game's class declares too is the
overwriting mixin's (above), and one that calls no `super` replaces the copy's,
which the line then says.

**An abstract method a mixin adds answers nothing in a subclass that lacks
it.** A mod that adds an abstract method to a game class writes it for the
subclasses it knows, the game's. Another ecosystem's mod brings subclasses of
its own, and the first call on one ends the game: Better Than Modern asks each
animal for its breeding food as a player clicks it with an item, and
Thaumcraft's travelling trunk is an animal. With several ecosystems the method
gets a body that answers an empty list, set or map, zero or null
(`MixinAbstracts`, rule `classes.mixin-abstract`), each one named
(`classes.mixin-abstract: <class>: a mixin's <method> answers nothing in a
subclass that lacks it`). The subclasses that have the method keep theirs.

**The achievements screen belongs to a jar-mod copy that keeps its own
pages.** MangoPack's achievements screen pages through Shockah's page list
(`ACPage`, `SAPI.acPageNext`), and StationAPI's achievements screen mixin
adds a second page list to the same screen: its own previous and next
buttons and title, and hooks in the screen's drawing that look for the game's
code the copy rewrote (the StationAPI audit's 3 failing parts: one found no
injection point, two landed elsewhere). With several ecosystems, when the copy
that replaced the game's screen calls Shockah's page list, StationAPI's
achievements screen mixin stays out of it, each removal logged
(`classes.achievements-owner: <class>: <mixin> stays out of the jar-mod's
achievements screen`; `AchievementsOwner`), and the first time the screen is
made, each StationAPI page but the game's own becomes a page of the copy's list
with its title and achievements (`AchievementPages`, rule
`classes.achievements-pages`): Tropicraft's, Fishin' Food Tweaks' and What Are
You Scoring's pages are pages of MangoPack's screen. StationAPI's per-page
background is not drawn there; the copy draws its own. Other mixins into the
screen, a copy without its own pages and a single-ecosystem launch are
unchanged.

**A class name belongs to the classic mod that has it; a 1.2.5 archive that
has the same name moves to its own namespace.** One class loader holds one
class per name. A 1.2.5 build of a mod MangoPack also ships (BuildCraft,
RedPower, IC2) is the same mod and does not load at all ("The same mod",
above); the namespace is for a 1.2.5 archive of another mod whose class names
a classic archive also has. When a classic archive (a jar-mod or a Beta ModLoader mod) has a class
name a 1.2.5 archive also has, the bridge moves that archive's classes under
`era125/` before it translates them, and with it each 1.2.5 archive that
shares a named package with a moved one (BuildCraft's modules and its core
share `buildcraft/`, and package access crosses archives). The references of
every 1.2.5 archive follow, and so do their string constants that spell a
moved class, dotted or slashed (`Class.forName`, `isModLoaded`): IC2 finds the
1.2.5 BuildCraft it was built for. A 1.2.5 game class an archive carries keeps
its name; resources keep their paths. A 1.2.5 archive in `mods/` is never
the `mods/` copy of a jar-mod's class (the copy Beta's ModLoader would load
first): Beta's ModLoader, scanning `mods/`, gets the jar-mod's class by that
name (`JarModAdapter`). Each moved archive is logged
(`classes.era125-namespace: <archive> moves its classes under era125/`), and a
1.2.5 mod's registry owner carries the moved name
(`bridge-1.2.5:era125.mod_BuildCraftCore`). Without a collision nothing moves
(`Namespace125`). **A moved class gets the game's own folder.** The move is
for class names; the one 1.2.5 archive whose files a classic mod also keeps
is a build of that mod (both BuildCraft builds keep
`buildcraft/config/buildcraft.cfg`, both RedPowers `config/redpower.cfg`),
which the same-mod rule never runs beside it and which keeps its files in
`era125/` beside its namesake (`mods.copy-files`). Forestry, Thaumcraft, Railcraft
and Extra Bees move for the BuildCraft API classes they carry, and Forestry
finds Extra Bees by scanning the game's `mods/` (before, a moved class got
`era125/` in the game's folder, and the combo's Forestry scanned an empty
`era125/mods`: Extra Bees never started). The copy of a mod another
ecosystem also has keeps its files in `era125/` by its own rule, not by the
move (`mods.copy-files`, "The same mod"); the resolver reads the Forge
configuration files under `era125/` as reservations (classic id sources,
above).

A JarModAgent mod's own classes look the game up as a jar-mod does, in
official names and through `Thread.target` (FrontViewMod's `getMC`). When the
game runs in other names, they get the same reflection redirect as jar-mods
(`JarModAgentAdapter`, rule `reflect.agent-mods`); without it the guest's
front view stops the frame with a missing game.

In step 2 a copy's code that means what the game's code means, in another
form, goes back to the game's form where StationAPI's mixins look for it, so
StationAPI's change lands and the jar-mod keeps its own: a renamed private
field (ItemNBT's tag map), an enum constructor that repeats the name and
ordinal (the Aether paxels' tool materials), ItemNBT's four-argument item stack
(the game's constructor, then its tag), ID Resolver's `instanceof ItemBlock`
in the two methods where StationAPI redirects the game's id test, and a table
length where the game has 256 (`Members`, `GameCalls`, `WidthSites`). Block ID
Expansion's furnace, in Forge's form, adds the result's count to the output
where the game adds one; StationAPI's furnace mixin turns the first constant one
of that method into the result's count it read at the first count read, so on
the copy it turned the input's decrement and stopped the host's tick on a null
result the first time an item cooked into an empty slot. The copy adds the
game's one and StationAPI makes it the result's count, the same sum
(`FurnaceCounts`). A copy's
method loses its local variable names where the game's method has none: Mixin
then names each local by its slot (`var3`), as in the game's method, where a
mod's mixin looks for that name (Entity Render Distance; `ClassShape`).
Forge's tessellator keeps its growing buffer's size in `rawBufferSize`, which
takes the game's size field name so StationAPI grows the buffer Forge grows;
MangoPack's copies (with the shaders mod's changes) also keep a static native
size under that game name, which gives the name up (`ForgeTessellator`).
Without it StationAPI kept growing the static size while Forge shrank the
buffer, and a guest's chunk drawing wrote past it.

**A transform that rewrites a class must run after step 3.** Rewriting before
MixinExtras' late injectors drops them without an error.

### Java version

The full Pitstop Pack needs Java 21: fourteen of its mods are built for it
(Accessory API, RetroAuth, the Good mods) and Fabric refuses to start them on
an older Java. MangoPack's mods find the game through the game thread's task,
`Thread.target`, which Java 19 dropped (ModLoader's and OverrideAPI's
`getMinecraftInstance`), and search the field lists of `Thread` and `Field`
by name (OverrideAPI, BetaTweaks). For code written against the official names
(jar-mods, ModLoader mods), a lookup of `Thread.target` the JDK lacks gets a
stand-in whose read gives the thread's task, and the field lists of `Thread`
and `Field` hold the stand-ins too (`ThreadTargets`, `FinalFields`). On a Java
that still has the fields nothing is redirected, so MangoPack alone on Java 8
is unchanged. The launch opens `java.lang` to the loader, as it does for
jar-mods already.

### MixinExtras

Fabric Loader 0.19.3 carries MixinExtras 0.5.4, whose redirect wrapper reads
a `@Redirect`'s `at` as one annotation. A class file may hold it as an array
of one, which Mixin itself reads (Release Tweaks, Modern Sounds for Beta,
MinecraftCapes, Beta Cubic Chunks); 0.5.4 then stops the game's start with a
`ClassCastException` in `FactoryRedirectWrapperMixinTransformer`. The
loader's archives nest MixinExtras 0.5.5 (`build/deps.properties`), which
reads `at` as a list, and Fabric runs the newest copy of a nested mod, so 0.5.5
replaces 0.5.4 in each launch the loader is in. The two archives differ in
that one class, the version class and `fabric.mod.json`, so a launch whose
mods hold no array `at` (Gold, MangoPack, the 1.2.5 mods) runs the same
injections as before. Moving to a later Fabric Loader is not needed for it.

### Mods that need a window

A dedicated host is a client with no window: its LWJGL is a null-GL one
whose `Display` opens nothing. A mod that replaces or patches LWJGL's
`Display` (LegacyFix patches it with javassist, Pylon swaps it for SDL through
its own LWJGL 3, Starac ships its own `Display` over LWJGL 3) cannot run
there, and it changes nothing the host owns: it registers no block, item,
entity or recipe and adds no packet. **A mod that needs a window is a client
mod: the host leaves it out and a player's windowed client keeps it.** The
loader cannot tell such a mod from its archive, so its pack marks it (the
Pitstop Pack's `pack.toml` key `window`, from a `# window:` line in
`mods.list`) and the pack's host start leaves it out. A guest that runs it
joins the host: the id tables and the plan lines a guest compares
(`ids.same-tables`, `ids.same-plan`) name no archive by file, and such a mod
adds no entry to them. The pack's headless test guest has no window either,
so it runs the host's mods.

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
java -cp lazuli-loader-launch-0.1.0.jar lazuli.loader.launch.Launch resolve --dry-run [--json] --gameDir <dir> [--server]
```

It prints the report, or with `--json` the JSON plan, and exits 1 when
anything is refused. `--dry-run` writes nothing into the game folder; without
it, `resolve` writes both files as a launch does. Its log lines (the same-mod
evidence) go to stderr, so `--json`'s stdout is the JSON alone. Worldline's
Doctor and Playtest read the JSON; **tools call this entry instead of
computing a plan of their own.**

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
| `rules` | `rule` and `authority`, who decides it: `mining` (StationAPI and Forge), and with ModLoader and StationAPI `textures` (StationAPI's atlas, the classic binders drawn into their indices' sprites) and `recipes` (the recipe plan's order) |
| `conflicts` | `kind`, `subject`, `claims`, `reason`, `resolution`, and `category`: `arrangement` for a fixed arrangement between ecosystems (`class *`, `registry`, `ids`), `clash` for one between mods; classic id findings have `kind` `ids.claim` and `subject` `<kind> <number>`; `classes.achievements-owner` (an arrangement) names the jar-mod's achievements screen that keeps its pages and, in `resolution`, the StationAPI mods whose pages join it, read from their classes. A `mods.same-mod` row of a copy also has `copy` (the ecosystem that runs, empty for none), `settled_by`, `kept` and `not_loaded`; one of an archive left out with a copy has `blocked_by`, the blocked archives it requires or extends |
| `refusals` | `code`, `subject`, `reason`, `claims` (the archives or mods involved, space-separated; empty when none), `fixes` (each set of `lazuria.toml` lines that settles it, as the file holds them, `"[mods.prefer]\nic2 = \"1.2.5\""`; empty when no line can) and `fix` when exactly one does. A classic id collision has `code` `ids.classic-collision`; `mods.same-mod-unsettled` also has `choices`, one per copy: `copy`, `fix`, `runs`, `evidence`, `not_loaded`, `also_not_loaded` (the archives that extend the copies left out) and `refused` when that choice is refused itself; `mods.same-mod-needs` also has `blocked_by` |
| `same_mod` | when a mod has copies in several ecosystems: `blocked`, each archive not loaded to its mod; `evidence`, one line per match; `settled`, per mod its `copy`, `by` (`[mods.prefer]`, `the world <worlds>`, the host) and the world `evidence`; `files`, per mod each copy's `archive`, `copy` (its family) and `folder`, where it keeps its files (`.` the game folder, `era125` a 1.2.5 copy's own; rule `mods.copy-files`) |
| `names` | a readable name per archive: a jar-mod's comment line above it in `jarmods.list` (MultiMC's component name), a Fabric mod's `name`, a `mod_` class, else the file name |
| `last_launch` | in the written file and `--json` only, when a launch with several ecosystems left records: `plan` (the fingerprint `resolver-launch.txt` names) and `current` (it is this plan's); `recipes` (`resolver-recipes.txt`: `plan`, `current`, `lines`); `ids_record` (`resolver-ids.txt`: `plan`, `current`, `entries`, `dimensions`); `findings` (`resolver-findings.txt`: `plan`, `current`, `lines`, the findings the running game made: `ids.conflict`, `ids.unreserved`, `textures.owner`, `textures.classic-sprites`, `classes.achievements-pages`) |

Recipes, the id record, the dimensions and the findings of the running game
are only known once the game runs: the dry run shows what the last launch
left, each marked `current` when it was made under the dry run's plan. **No
finding is the log's alone** (rule `resolve.launch-findings`): a launch writes
the plan's fingerprint to `resolver-launch.txt` as it starts, starts
`resolver-findings.txt` under it and heads `resolver-recipes.txt` with it
(`# plan <fingerprint>`); each finding the game makes goes to the log and to
`resolver-findings.txt` (`LaunchFindings`, and the 1.2.5 bridge's own id
conflict), before the game stops on it when it is a conflict. What is known
before a game class loads is the plan's own (rule `resolve.owners-before-game`,
`ResolveOwners`): the `textures` and `recipes` rules and the achievements
screen's arrangement with the StationAPI pages that join it.

The plan's fingerprint is the SHA-256 of the JSON without `last_launch`. The
launch puts it in the system property `lazuli.loader.resolve.fingerprint`.

### Host and guest

When the plan is not the identity, the host's first side-channel packet
carries the plan's decisions next to its id tables: `plan fingerprint <hash>`,
then one line each for the ecosystems, conflicts, id ranges, rules and
refusals, without file names (two machines name the same archive differently)
and without the classic id reservations and `ids.claim` findings, which each
machine reads from its own files. A guest whose
lines differ leaves, naming the first difference (`ids.same-plan` in
HOST_CONTRACT.md). **A guest plays the host's plan or leaves; it never plays
one of its own.** An identity plan adds no lines, so a single-ecosystem login
is unchanged, except with 1.2.5 mods: then the lines also name each 1.2.5
archive by its SHA-256 (`plan bridge-1.2.5 <hash>`), alone or beside other
ecosystems, so host and guest share the 1.2.5 mod set the host's custom
payload channel exists for (HOST_CONTRACT.md, "Custom payloads").

**A host and its guests speak the original packet format.** On the host
wire both ends run the client's handlers of a packet: a host runs the client
game, so Fabric keeps a mod's handlers limited to the client
(`@Environment(CLIENT)`) and leaves out those limited to the server, as on a
guest. A packet mixin whose client handlers on the packet's stream both write
and read speaks one format at both ends (Glass Networking's handshake flag).
One whose client handlers only read the stream, or only write it, pairs with
the server's half the host does not run: Hardcore Mod's client reads a login
flag only its server writes, and Frame Animation's client marks its login for
a server check, so a host would wait for a byte no guest sends, or send its
guests the mark. On a host (`host.mode` other than `off`) and on a client that
joins hosts (`host.join`), those one-sided handlers are left out of the packet
class, named (`packets.side-split: <class>: <mixin>.<handler> (<config>) reads
the packet for one side only; left out on the host wire`; `PacketSides`,
HOST_CONTRACT.md); the mods' other handlers apply. The server halves (Hardcore
Mod's flag, Frame Animation's check) do not run on a host: they need the
server's classes, which the client game does not have. A launch that neither
hosts nor joins is unchanged, and a client that joins hosts speaks the host
wire to any server.

## State

The paragraphs below say what was built, in order, without dates. A round played after
2026-12-20 has a record with its date, commit and verdicts under
[tests/rounds](../tests/rounds/README.md).

Built: the plan, its JSON and report, and the dry run; the registration
timing for ModLoader under StationAPI; the class ownership order (pipeline
after MixinExtras, jar-mod reshaping); the Forge static accessor fix and the
per-block mining choice. With those, a headless host with StationAPI, Stone
Walls, ModLoaderMP, ModLoader and Forge 1.0.7 starts and ticks a world.

Built since: the id ranges and the record checked at registration, with the 1.2.5
facade's entries in it. Two guests join a host with StationAPI, Stone Walls,
ModLoader and Forge and use its Stone Walls, ModLoader and Forge blocks, the
walls above 255 included (`java tests/accept/StationHostAcceptance.java`,
HOST.md).

Built since: the classic reservations from ID Resolver's record, config files
and the last launch's record, which StationAPI numbers around, the classic id
findings, and StationAPI's numbering sent to guests.

Built since: the dimension and block storage rules, and the game's form given
back to jar-mod copies where StationAPI's mixins look (class ownership, step
2). The StationAPI audit with MangoPack's jar-mods finds 3 failing parts with
Stone Walls and with 24 Pitstop mods (20 before), all in the achievements
screen. A headless host with MangoPack and those 24 mods starts ModLoader, its
mods and StationAPI's resources on Java 17 (Java 8 mods read `Thread.target`,
gone in Java 19).

Built since: the texture owner. The combo host now reserves MangoPack's
fixed-config blocks from its second launch, gets through ModLoader's texture
overrides and opens its world. It stops in StationAPI's biome modifier: the
game's dimensions are not in StationAPI's registry, because StationAPI
registers them where the game's start ends, and BetaTweaks' title screen runs
the whole game loop from inside that start, so it never ends. Letting the start
end (a host closing no screen while the game starts) then meets StationAPI's
dimension registry already frozen: the loader's own record had loaded it
before StationAPI froze its registries.

Built since: the start's end, the dimension record moved there, the access
wideners and Fabric's start for jar-mod copies of game classes, a generator's
chunk arrays and the air slot in StationAPI's store, and classic entries named
by the number ID Resolver gives. The combo host with MangoPack and the 24
Pitstop mods opens its world and its Nether and ticks at 20 per second. A guest
with the same mods joins it, places a Pitstop block (Colored Planks, 338) and
a MangoPack block above 255 (Twilight Forest stone brick, 1123), and a second
guest joining after sees both. The host's record holds no number twice and
logs no `ids.unreserved`; the StationAPI audit still finds the same 3 failing
parts.

Built since: the full combo. The full default Pitstop Pack (196 mods, five
parked for MangoPack, below) and MangoPack start on one host on Java 21, open
the world and the Nether and tick at 20 per second: the jar-mod copy owns the
code it rewrote, a mixin that took a code site first keeps it, the copies'
local names, the mod property files, the classic entry the game's table holds,
the block items of classic blocks, the text renderer before ModLoader, a
wrapped title screen opening and `Thread.target` on Java 21. A guest joins it:
it takes the host's StationAPI numbering (1864 entries) and compares its
renumbered entries, leaves out the classic-named stats, finds FrontViewMod's
game through the official names and draws its chunks through Forge's
tessellator with StationAPI's buffer. With Iron Chests, EnderStorage and
CodeChickenCore from the Cross Era Pack on the same host (the 1.2.5 bridge
starting before StationAPI's freeze, its render types counted with Beta's
ModLoader), a guest places Colored Planks (Pitstop, 500), Twilight Forest
stone brick (MangoPack, 1123), an iron chest (1.2.5, 31999) and an ender chest
(1.2.5, 102), and a second guest joining after sees all four.

Built since: the loader drops the archives' bytes once it has started (a
full-combo guest's live heap after a full GC went from 836 MB to 482 MB, its
host's from 893 MB to 574 MB, flat over five minutes), the 1.2.5 namespace
and folder (class ownership, above), 1.2.5 packet numbers beside classic ones,
1.2.5 `modsLoaded()` while StationAPI takes entries, and the last launch's
conflicts reserved. BuildCraft 1.2.5 (core, factory, transport, silicon) runs
beside MangoPack's BuildCraft in the full combo: a guest with a 1 GB heap
places Colored Planks (500), Twilight Forest stone brick (1123), an iron chest
(31999), an ender chest (31990) and BuildCraft's Automatic Crafting Table
(31996), and a second guest joining after sees all five.

Built since: the 1.2.5 numbers on a first launch (Ids, above): a new 1.2.5
number one no ecosystem holds, neighbours kept, a mod's own free-block search
on the wide table, fixed item asks in `config/bridge-1.2.5.cfg`, the default
id files 1.2.5 archives carry and RedPower's nested categories read by the
plan, and StationAPI's blocks numbered around the reserved item numbers. A
fresh host with the full Pitstop Pack, MangoPack and 1.2.5 Iron Chests,
EnderStorage with CodeChickenCore, and BuildCraft (core, energy, factory,
transport, silicon) hosts on its first launch, with no configuration set by
hand; a guest on its own first launch, given the host's configuration files
but not its record, places Colored Planks (500), Twilight Forest stone brick
(1123), an iron chest (31743), an ender chest (1263, CodeChickenCore's own
search on the wide table), BuildCraft's Automatic Crafting Table (31727) and
engine (31736), and a second guest joining after sees all six. BuildCraft's
moving oil is its still oil's neighbour (31733, 31734). The second launch keeps
the same numbers. With IC2 1.2.5 added (its BuildCraft triggers ask Forge's
five-argument `getIconIndex`, which the bridge now carries), a first-launch
guest places those blocks and an IC2 generator (31724), and a second guest sees
them; the numbers differ from the run without IC2 (31585 for the iron chest),
as IC2's files take their share, and host and guests agree. With RedPower 1.2.5
too the host starts on its first launch.

Built since: stacks read from the host keep its numbers, a mixin's own state
before the jar-mod's constructor body, a sign line cut to the packet's 15
characters, RedPower 1.2.5's item search and its configured block number. On
a fresh full combo host (the default Pitstop Pack with Starter Kit, MangoPack,
Iron Chests, EnderStorage, BuildCraft), a guest holding classic items, a
MangoPack item above 255, StationAPI items (New Frontier Craft's, Microblocks')
and 1.2.5 items (an iron chest, a BuildCraft gear) gets them back as the same
items on a rejoin and after the host restarts; before, its Microblocks items
came back as other items on each join. A guest standing still picks up what
the console gives it, with Good Clumps too. Eight fresh combo hosts with Good
Clumps start and host. With RedPower 1.2.5 (Core and Lighting) and IC2 1.2.5
too, a fresh host saves distinct RedPower item numbers, and a second guest sees
the RedPower lamp a first guest placed beside the other ecosystems' blocks.

Parked in the Pitstop Pack for the combo: Better World Options and Translated
Legacy (both below). Good Clumps no longer needs parking (class ownership,
above), and Aether and Aether Expansion no longer need it either (the same mod,
above): in the combo the classic Aether runs and both StationAPI copies stay
out.

Built since: the Mango Tweaks grid read and a flat config file's claim, the
read queue's lock for early stacks, the achievements screen's owner and the
classic sprites past 255. On a fresh full combo host with Starter Kit, a guest
holding the kit's items and a filled inventory (36 slots: classic, MangoPack,
StationAPI and 1.2.5 items, picked up standing still without Good Clumps) gets
them back on a rejoin and after a host restart, and the host logs no item
stack without StationAPI's name: the four on each player load were Mango
Tweaks' empty crafting grid slots, read as empty stacks. Better Than Wolves'
own block items (its omni slab, companion cube, unfired pottery, planter and
vase, on their blocks' numbers) save under their names (`modloader:item_246`)
and a stack of one of each survives a rejoin and a host restart. A guest opens
the achievements screen (MangoPack's, with five StationAPI pages joined) and
keeps it open; with Portal Gun's achievements on (`haveAchievements=1`) the
mod stops in `ModLoader.AddAchievementDesc` on its own, as with MangoPack
alone: it never makes its `portal_hepKill` achievement, and the pack ships it
off. The classic binders past index 255 are added with atlas sprites of their
own numbers (no `textures.owner` line on a host or a guest); a headless guest
does not check their pixels.

Built since: the same mod and the recipe plan (both above). On a fresh full
combo host (the default Pitstop Pack with its two Aethers, MangoPack, Iron
Chests, EnderStorage, BuildCraft, IC2 and RedPower 1.2.5) the plan blocks
twelve mods' extra copies (Aether, Battle Towers, Better Than Wolves,
BuildCraft, Coral Reef, Elemental Creepers, IC2, Iron Chests, Mineshaft, Mo'
Creatures, Nether Storage, RedPower; the classic copy won each, the default
then) and four
mods that extend a blocked copy (Aether Expansion, Logistics Pipes, Brick
Forgery, Harder Than Wolves), and the host logs no `classes.era125-namespace`
line. The recipe plan settles 80 findings (19 game recipes a StationAPI mod
replaced, the rest between mods; no furnace conflict). A guest places Colored
Planks (Pitstop), Twilight Forest stone brick (MangoPack, 1123) and an ender
chest (1.2.5), and crafts four sugar into Mo' Creatures' sugar lump (4032),
the plan's choice over Haunted Sands' sugar cube; a second guest sees the
three blocks, and both guests compute the host's recipe plan. A world from
before the rule, holding blocked copies' blocks and entities, is refused by
name. The StationAPI audit finds 0 failing parts (146 targets).

Built since: no default copy (the same mod, above). The same fresh full combo
host without `[mods.prefer]` is refused before any game class loads, with
twelve `mods.same-mod-unsettled` findings, each naming both copies, what each
choice leaves out and its `[mods.prefer]` line (allpacks pf0). With the twelve
lines choosing the classic copies it hosts (pf1); a guest with no
`[mods.prefer]` asks the host before its launch (`plan-query`), runs the
host's twelve copies, places Colored Planks (Pitstop, 407), Twilight Forest
stone brick (MangoPack, 1123) and an ender chest (1.2.5, 1179) and crafts four
sugar into Mo' Creatures' sugar lump (4032); a second guest asks the same way
and sees the three blocks, and both compute the host's recipe plan (80
findings). Restarted with the lines removed, the host starts, each of the
twelve settled by its world (the launch record, the loader's report, IC2's and
Coral Reef's blocks, the sugar lump), and a guest joins with the same tables.
The live MangoPack world, copied with the duplicates added, settles all twelve
to the classic copy in a dry run, and `[mods.prefer] ic2 = "1.2.5"` there is
refused naming IC2's blocks in the world.

Built since: the recipe plan's furnace and readers, the same-mod ports, the
launch's findings and the owners known before the game (above). On a fresh full
combo host with the fourteen mods settled to their classic copies (Elemental
Arrows and Paxels now leave with their StationAPI copies) the plan settles 76
recipe findings, and the list mods read gives the plan's recipe first on 63 of
63 grids, 38 overruled recipes left out. A guest walking that list for four
sugar in its grid finds Mo' Creatures' sugar lump (4032), not Haunted Sands'
sugar cube registered before it, and crafts the lump. The furnace, the game's
smelting table and StationAPI's furnace lookup run through the plan (its three
sites patched); no input has recipes of two ecosystems there, and the choice
across the three tables is checked on the game's own item stacks
(`RecipePlanTests`). A guest's scripted furnace run did not open the furnace's
menu (twice), and a third ran out of its 1 GB heap in Shineko's light thread,
so no smelted item is shown by a guest yet. EnderStorage 1.2.5 starts from the
bridge alone with Beta ModLoader's listing leaving 1.2.5 archives out; with
`ic2 = "1.2.5"` and `buildcraft = "1.2.5"` the host then stops in MangoPack's
Equivalent Exchange, whose classes read classic IC2's `mod_IC2` fields (not
built: refusing a choice that a kept classic mod's classes need). Thaumcraft
1.2.5 in the combo stops in its own static start.

Built since: the mods that need a blocked copy leave with it, and a world
holding them refuses the choice (The same mod, above); the 1.2.5 bridge's claim
as Beta ModLoader's listing filter; per-mod patches for ID Resolver's dialog,
Millenaire's block check and How Many Items' damage count; a Forge-form
furnace's output count; Forge's enum constants on Java 21, other Beta mods'
biomes and 1.2.5's discs reserved for Thaumcraft. A dry run of each copy of the
fourteen duplicates, the others classic, accepts all but two: `aether =
"stationapi"` (the classic Paxels for the Aether build its gravitite paxel from
the classic Aether's floating block) and `better-than-wolves = "stationapi"`
(the classic Arrows' dispenser reads Better Than Wolves' broadhead arrow) are
refused at launch with `mods.same-mod-needs`, naming the mod to settle with it.
Fresh full combo hosts host with `ic2` and `buildcraft` 1.2.5 (Equivalent
Exchange and the other mods whose classes read classic IC2 or BuildCraft left
out with them), with `buildcraft = "1.2.5"` alone, with `iron-chests = "stationapi"`,
with `aether` and `paxels` both `"stationapi"` (the Aether's classic add-ons,
patches and readers left out with it), with the classic copies, and with
Thaumcraft 1.2.5 added on its first launch. A full-combo guest walking into
new chunks for twelve minutes keeps 430 to 470 MB live after each full
collection, with no growth in the loader's classes; a packed instance asks
for 1.5 GB. A guest on the classic combo smelts coal ore into coal by a
StationAPI stack recipe and an iron ingot into classic IC2's refined iron by
its id recipe; on the `ic2 = "1.2.5"` combo it smelts an iron ingot into IC2
1.2.5's refined iron by Forge's recipe by metadata, and cobblestone into stone.

Built since: menus built as the guest builds them. A guest's furnace menu had
57 slots where the host's had 39: Tam's Backpacks (a Pitstop mod, so the
Pitstop Pack alone had it too) adds its 18 backpack slots to the menu of each
menu screen as the screen is built, and to a server's menu as its player
starts listening; the host built the furnace's menu with neither, and a click
at slot 56 failed in the host's menu code (`Index 56 out of bounds for length
39`). The host now builds the chest's, crafting table's, furnace's and
dispenser's menus through their menu screens, as the guest's client does
(`menus.screen-slots`), and a click at an index its menu lacks fails before
the menu code runs, as the official server's packet error
(`menus.click-range`). On a fresh full combo host (the fourteen mods classic)
a guest's furnace menu has 57 slots on both sides: it clicks each index twice
and outside the window with no host error, then smelts cobblestone into stone.

Better World Options stays parked: its slab texture hook runs inside the
block table's static start (`Block` → `ItemSlab` → StationAPI's failsafe
texture → `bwo_getOldTextureSlab`), builds its world properties and with them
the game's biomes; MangoPack's biome table makes NetherCraft's Hell biome,
whose `mod_Nether` calls `ModLoader.AddArmor` before ModLoader has started,
and the game stops (as it would without Lazuli). Starting ModLoader that early
would move the game's own start for every MangoPack launch.

Translated Legacy stays parked: on a combo guest its `ButtonWidget` render
redirect cuts BetaTweaks' custom main menu labels with an unchecked
`substring` (`Range [0, 14) out of bounds for length 10`) and the guest stops
at its title screen; two fresh hosts with it start and host. The cut is the
mod's own code, so the loader does not patch it.

Built since: MixinExtras 0.5.5, the redirect and overwrite owners, one-sided
packet handlers, chunk reads outside the height, one mod twice in one
ecosystem and streamed archives (all above). Thirteen of the Pitstop Pack's
twenty-three parked mods load: five fresh Pitstop-alone hosts with them start
and host, and four of the five headless guests join for 1200 ticks with no
error line the hosts and guests before the round did not have (the fifth
connected and was never logged in, as guests of other runs before the round).
A fresh full combo host with them (and ModMenu Beta chosen in `[mods.prefer]`)
hosts and a guest joins for 1200 ticks. VanillaBlockEnhancements stays out of
the combo: its hooks into the door, chest, trapdoor, fire and block renderer
classes stand in MangoPack's jar-mod copies (`classes.jar-mod-code`), so it
runs half applied, and the host's tick stopped when a villager walked into
stairs without its `part` property. Pitstop alone runs it.

Not built yet: moving a 1.2.5 number off a classic one (today a named
conflict), and the rule table beyond mining.
