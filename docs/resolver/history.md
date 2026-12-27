# What each round found

The paragraphs below say what was built, in order, without dates. A round played after
2026-12-20 has a record with its date, commit and verdicts under
[tests/rounds](../../tests/rounds/README.md).

Built: the plan, its JSON and report, and the dry run; the registration
timing for ModLoader under StationAPI; the class ownership order (pipeline
after MixinExtras, jar-mod reshaping); the Forge static accessor fix and the
per-block mining choice. With those, a headless host with StationAPI, Stone
Walls, ModLoaderMP, ModLoader and Forge 1.0.7 starts and ticks a world.

Built since: the id ranges and the record checked at registration, with the 1.2.5
facade's entries in it. Two guests join a host with StationAPI, Stone Walls,
ModLoader and Forge and use its Stone Walls, ModLoader and Forge blocks, the
walls above 255 included (`java tests/accept/StationHostAcceptance.java`,
host.md).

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
and the game stops (as it would without Lazuria). Starting ModLoader that early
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
