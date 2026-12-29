# One mod in several ecosystems

**The same mod in two ecosystems runs once.** A classic pack carries Beta builds of
IC2, BuildCraft, RedPower, Equivalent Exchange, Iron Chests and Aether; the
StationAPI pack and the 1.2.5 pack carry StationAPI and 1.2.5 builds of some
of them. Two copies of one mod register the same blocks, items, achievements
and recipes twice, and one blocks the other, so the plan keeps one copy and
does not load the others (`ResolveMods`, rule `mods.same-mod`).

A mod is known across ecosystems only by evidence, each match logged with it
(`[lazuria-loader] mods.same-mod <mod>: <archive> (<ecosystem>, <evidence>); ...`
and an `evidence` line of the report):

| Evidence | Read from | Example |
| --- | --- | --- |
| mod class | a `mod_` class (not an inner one): Beta's at an archive's root, 1.2.5's in any package | `mod_IC2` in the Beta IC2 and in IC2 1.2.5 |
| Fabric id and name | `fabric.mod.json`'s top-level `id` and `name`, lower case, letters and digits only | `mocreatures`; Battle Towers' name `Battle Towers` and `mod_BattleTowers` |
| curated rename | `src/mods/patches/samemod/same-mod.txt`, for names that differ | `aether-stapi`'s id `aether` and `mod_Aether`; BuildCraft's module classes and the StationAPI build's `buildcraft`; `mod_coral` and `coralreef`; `mod_FCBetterThanWolves` and `wolves`; `mod_Arrows` and `elementalarrows`; `mod_PaxelAetherCompt` and `paxels`; `mod_HowManyItems` and `hmifabric` |

A name that two unrelated mods share across ecosystems is listed there as
`distinct` and never matched by name alone: ModLoader's Mod Menu
and Prospector's Fabric Mod Menu.

**A curated rename needs evidence that the archives are one mod, not similar
content.** A port is one mod: Elemental Arrows carries the Arrows Mod's five
arrows with its textures pixel for pixel, Paxels (StationAPI) the nine paxels
of a classic pack's Paxels for Aether with their textures and recipes, and HMI
Fabric Port names How Many Items' own repository. Two mods that only add
similar things are two mods, and the recipe plan settles their clashes:
a classic pack's Snowmen and the StationAPI pack's Snow Golem both draw the release
snow golem's texture; More Creeps and Weirdos shares five mobs' textures with
the StationAPI Mo' Creatures port, which also ports the Mo' Creatures copy
a classic pack runs; UniTweaks carries BetaTweaks' panoramas among many other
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

A world says it itself: each time one is opened, alone or by a host, the loader
writes `data/lazuria-copies.txt` in its folder, a line `<mod> <ecosystem>` for
the copy of each shared mod that runs (`WorldCopies`). A world with that file is
judged by it alone: it agrees with the choice, or the launch is refused naming
the file; its blocks, items and names count for nothing. A mod that became shared
since has no line, and is judged by the content as in a world without the file, it
alone. A file that is broken,
or names a mod or an ecosystem not known here, counts as none, and the log says
so. A launch with no shared mod takes the file away.

A world without it (saved before, or by the pack without this loader) holds a
copy's content when (`ResolveWorlds`, `ResolveHeld`, each match named):

| Evidence | Read from | Example |
| --- | --- | --- |
| names | a StationAPI world's saved names in a StationAPI copy's namespace | `name coralreef:coral_brown` |
| 1.2.5 numbers | the numbers the last launch's record (`resolver-ids.txt`) gave a 1.2.5 copy's mod class, as `modloader:<kind>_<number>` in a StationAPI world, as blocks and stacks in another | `modloader:item_31743 (1.2.5 record)` |
| classic numbers | the numbers a classic copy's mod class (ID Resolver's lines) or its config file claims, as `modloader:<kind>_<number>` in a StationAPI world; in another, chunk blocks (with a classic pack's `UpperBlocks` or the wide-ids sidecar for the high byte) and stack ids | `block 250 (claimed)`, `item 30216 (claimed)` |
| ids | entity, block entity and spawner ids that only one copy's classes pass as a string literal, and no other archive of the game folder does (a world of a combined pack holds every mod's ids: MineColony's `Builder` is no copy's evidence), besides the game's own; a StationAPI copy's only in a world StationAPI saved, a 1.2.5 copy's only where the record shows the bridge ran it | `id Macerator`, `id FireCreeper` |
| the launch that saved it | a world saved after the launch whose record names the copy: `resolver-same-mod.txt` (the copies each launch ran, written as it starts) or the loader's report `lazuria-loader-report.tsv` (the archives the last launch loaded, by SHA-256) | `saved after the launch that loaded jarmods/0c733148-....jar (lazuria-loader-report.tsv)` |

A number the record gave any 1.2.5 mod is that mod's, whatever a classic claim
says: Railcraft's machines stand on a number ID Resolver's file still gives a
classic IC2 that does not run. A start sets the record aside
(`resolver-ids.last.txt`) until it writes its own, so one that is refused or
stops midway leaves the last whole record to the next.
A live classic world, with the StationAPI and the 1.2.5 copies of twelve of
its mods added, settles all twelve to the classic copy by itself (Mineshaft, which
saves only game blocks, by the loader's report).

A number that another classic mod claims too is no evidence either: of several that
ask for one, ID Resolver gives it to any of them. The Aether's quicksoil glass
stands on the number Advanced Machines' config asks for, and a world with some of
it was refused as an old IC2 world.

Each blocked copy is a conflict of the plan, with both archives named:

```
conflict mods.same-mod ic2: one mod in classic and bridge-1.2.5: the classic copy runs -> kept jarmods/bc19bcdb-....jar; not loaded: mods/industrialcraft-2-client_1.103.jar (settled by the world saves/world)
```

**An archive that only extends a blocked copy leaves with it** (`ResolveExtenders`):

- a Fabric mod that requires a blocked mod's id (`depends`): Aether Expansion
  leaves with StationAPI's Aether, Logistics Pipes with StationAPI's BuildCraft;
- a classic or 1.2.5 archive whose classes extend or implement a class only
  the blocked archives of its ecosystem define, when at least a tenth of its
  classes do (IC2's Advanced Machines with a classic pack's IC2). Under a tenth it
  is a compatibility shim of another mod: it runs, and a conflict names the
  classes that fail if used (InfSprites' Aether parachute renderer);
- a classic jar-mod with no mod class of its own whose named classes all
  belong to the blocked copy: a patch of it;
- a classic or 1.2.5 archive whose code, as its start reaches it, names a class
  only the blocked archives of its ecosystem define (a field read, a call, a
  `new`, a cast) out of any guard (`ResolveRefs`, rule
  `mods.same-mod-references`): a classic pack's Equivalent Exchange reads classic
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
  the axes' `ModsLoaded` on the stub). A class of the blocked copy that kept
  archives only carry along counts as the blocked copy's for an archive that
  brings none itself (`ResolveRefs`; the class is of the archive with the
  most classes in its top package): Railcraft, Forestry and Thaumcraft carry
  `ic2.api.Items` to do without IndustrialCraft and stay, GraviSuite asks it
  for its recipes' items as it loads and leaves with IC2 1.2.5 (before, its
  `load()` got none and stopped the start).

A copy the rule keeps that would need a blocked copy (IC2 1.2.5 implements
BuildCraft 1.2.5's interfaces, a classic pack's Paxels for Aether reads the classic
Aether's classes) refuses the launch, naming both (`mods.same-mod-needs`):
keep both mods in one ecosystem.

**A choice that leaves out an archive a saved world holds content of is
refused**, as one that leaves out a copy the world holds (`ResolveDependents`,
rule `mods.same-mod-dependents-world`). Each archive that leaves with a copy is
asked as the worlds ask a copy (its numbers, the ids only it spells, the
launch that loaded it): a live classic world refuses `ic2 = "1.2.5"` naming
Equivalent Exchange's blocks as well as IC2's, with the line that keeps it
(`[mods.prefer] ic2 = "classic"`), and an unsettled mod's choice that would
leave such an archive out is marked `refused` in its `choices`.

Leaving classic mods out changes what the kept ones meet. Per-mod
patches, each matched by the code it changes (a pack's download repacks its jar-
mods, so an archive's hash misses them) and applied only with several
ecosystems, keep the choices that do so starting:
- ID Resolver's saved numbers and its dialog (`IdResolverPatch`): MineColony and
  Millenaire number their items with ModLoader's entity counter, which moves when
  the rule leaves classic mods out. ID Resolver keeps each number under the one
  asked for, so it knew none of them any more: MineColony's coins got numbers of
  their own, its caliper the dialog on a client and another number on a host,
  which then turned every guest away. A class of a mod whose first ask the file
  does not know is matched to the file's asks of that class in their order, and
  keeps the numbers it had without the other ecosystem. A held number with none
  to match gets the highest free one, as the dialog's "automatic, from the top"
  button gives, on a client and a host alike, saved in ID Resolver's file. Block
  asks and a block's own item keep the dialog.
- Millenaire's building block check (`MillenaireBlockCheckPatch`): it reads the
  block at its configured number, where a classic pack's ID Resolver put IC2's
  rubber leaves, and stopped on the empty slot with classic IC2 left out; an
  empty slot now reads as the clash it logs with IC2 there.
- Millenaire's look at a village's ground (`MillenaireHeightPatch`, with any
  ecosystems): it counts heights in a byte up to 127, and over ground at 102 or
  higher never ended, so a world stopped as it was made. It counts to 126.
- Crafting Table II's offers (`CraftingTablePatch`): it keeps one store of them
  for every open table and lists them from the top of a list that each screen
  rolls. Two guests at two tables saw one another's offers, and a click, which
  names a slot alone, made what the host's own list had there: trousers for a
  pickaxe. Each table has a store of its own, each guest's client lists its own
  offers, and it says which recipe it clicks right before the click. Of all that
  a click with shift made, the last one was told to no guest, and a stack thrown
  out of the window stayed on the guest's cursor; both are mended.
- Zeppelin's way with machines aboard (`ZeppelinCargoPatch`): it asks a new one of
  the machine's class how much it holds, which a Forestry engine cannot say, and
  runs the machines on in a small world without chunks, where Railcraft's item
  unloader looks for carts. Both ended the game, a host's too. A machine that
  cannot be copied goes aboard as a block, its content falls to the ground, and
  the ship's world has no entities and empty chunks.
- Zeppelin's ship for a guest (`GuestShipPatch`): each block of a ship draws itself
  from the ship's small world, which the mod hands out as it makes the ship. A
  guest has the blocks from the host and had no such world: it saw the controller
  fly alone, and a click on another block threw. There a block joins the world of
  its ship's controller, and has its place by it alone: the host's for each block
  came before the ship moved, and set the deck into the feet of who stood on it. A machine aboard shows as a new one of its kind.
- Zeppelin's keys for a guest (`GuestSteeringPatch`): a press does its work on every
  ship the game's player stands on, and a guest's game has no ship. The press goes
  to the host, which does it as that guest: whoever stands on deck steers, no
  matter who started the ship. The eight keys are the number pad's.
- Zeppelin's deck for a guest (`GuestRidersPatch`): the mod takes along whoever
  stands on a ship as it moves it. A guest's ship was set to a new place every
  third tick, and the guest fell off. It now goes there in three steps and takes
  its client's own player along, and round with it.
- Wireless Redstone's clocker (`ClockerPlacePatch`): a thread of its own switches
  the lowest bit of the damage at each clocker's place, and never looks whether
  one stands there. One that a Zeppelin carried stayed on its list once broken,
  and each block set there later lost that bit: Railcraft's signal became a post
  with a signal's block entity, which could not be drawn, clicked or broken. It
  switches only where a clocker stands.
- How Many Items' damage count (`HmiSubtypesPatch`): its item list counts each
  item's damage values until a name and icon repeat; IC2 1.2.5's upgrade module
  never repeats (its icon is its base plus its damage), and a guest's heap
  filled with millions of stacks as its first screen opened. The count ends past
  32767, the highest damage a stack keeps in a save or a packet. Each stack it
  makes is compared only with the hidden stacks of its item and damage
  (`HiddenStacks`): walking the whole hidden list held a three-pack guest's
  first screen until its host dropped it.
- How Many Items' names (`HmiNamesPatch`): beside 1.2.5 mods it asks each of
  their items for a stack's own name (`getItemDisplayName`), in its list, its
  tooltip and its search, and its list takes in each kind of the mods' creative
  lists (`Creative.kinds`). By the translated key alone all kinds of such an
  item were one: of Thaumcraft's 189, 97 were in no list, nitor among them, and
  40 stood there under their key, as the vis conduit did.

**A mod's thread that marks blocks to be drawn anew** (`RedrawMarksPatch`, on every client): the game keeps them in a plain
list, and a mark from another thread left a gap in it that ended the game at the next frame. Such marks wait for the
game's next look at the list (`RedrawMarksTests`).

**A mod's block that cannot be drawn** (`DrawFaultsPatch`, on every client): one
whose drawing throws is left out of its chunk's picture and named in the log
once. It ended the game while the chunk was drawn, and again at each start near
it: one of IC2's Advanced Machines without its block entity, which a command had
set, kept everybody away from its place.

**A mod's entity or block entity that cannot be drawn** (`ModelFaultsPatch`, on
every client): one whose drawing throws is left out for 5 s, then tried again.
What it left half done in OpenGL is undone, and the log names it once for each
cause. It ended the frame, and a guest was out of its host's world: a beam of
BuildCraft's without a picture. What is drawn is the game's own when no mod's
code is in the error, and that ends the game as before.

**A mod's error in what a guest does** (`InputFaultsPatch`, on every client):
in a network game a click, a dig or a use runs the mods' code on the player's
client too, and a mod that threw there ended the player's game: a Zeppelin
started with ThaumCraft's infuser aboard. The act fails alone, the log names
the mod and the stack once for each cause, and the host, which was told of a
use before it ran, shows what came of it. Single player stays as it was.

**A guest runs its host's copies.** A guest has no world of its own to settle
with and never needs its own `[mods.prefer]`. A client that joins hosts
(`[host] join = true`) and has a mod no choice settles asks its host before
any game class loads (`ResolveAsk`): the original handshake, then a login
asking for the `plan-query` feature (host-contract.md, "Login negotiation"),
which the host answers with its plan's same-mod lines (`plan conflict
mods.same-mod <mod>: ...: the <ecosystem> copy runs`) as the disconnect
reason, and plays nothing. The host is `lazuria.host.server`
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
a guess from the bytes: a classic pack's LegacyFix has a `mod_` class naming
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
a classic pack's oil (still 217, moving 218, the classic order) and stopped the
mixed host's start ("Oil Still id must be Oil Moving id + 1"). So beside
another copy, a 1.2.5 copy's game folder is `era125/` in the game folder: the
bridge hands its classes that folder for `Minecraft.getMinecraftDir()` and
`mcDataDir` (`OwnFolders`, `Worlds.ownDirectory`), so BuildCraft 1.2.5 keeps
`era125/buildcraft/config/buildcraft.cfg` and writes its own defaults there on
its first launch. A classic, StationAPI or Fabric copy keeps its files where it
names them in the game folder, as alone (the StationAPI pack's BuildCraft keeps
`config/buildcraft/`, apart from both). Only the copy's own archive moves: an
archive that carries a copy's API (Forestry, Railcraft and Thaumcraft carry
BuildCraft's) keeps the game's folder, and Forestry still finds Extra Bees in
the game's `mods/`; a mod that reads the copy's folder through the copy's own
code (Logistics Pipes asks BuildCraft's `getBuildCraftBase()`) follows the
copy. **A mod in one ecosystem keeps its paths**: a classic pack, a StationAPI pack
or a 1.2.5 pack alone has no copy and reads exactly the files it read
before. The report names each copy's folder (`files mods.copy-files
buildcraft mods/buildcraft-client-A-core-3.1.5.zip (bridge-1.2.5): era125/ (as alone, its
game folder)`, `files mods.copy-files buildcraft mods/Buildcraft-1.8.0.jar
(classic): the game folder, as alone`), and the JSON plan's
`same_mod.files` gives per mod each copy's `archive`, `copy` and `folder`
(`.` for the game folder). The numbers in `era125/` only reserve, as an
archive's own folder's do (classic id sources, below): they are the 1.2.5
copy's, never a classic copy's content in a world.
