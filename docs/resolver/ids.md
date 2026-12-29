# Block and item numbers

## Ids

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

## Classic id sources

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

**Reservation.** With StationAPI or the 1.2.5 bridge installed, each claimed
number is reserved: a
block's among the blocks and the items (a block's item has its number), an
item's among the items, and among the numbers StationAPI gives its own blocks,
whose block items take them (`StationReserved`, rule
`ids.station-around-reserved`; StationAPI's fluids took RedPower 1.2.5's item
defaults before). With the 1.2.5 bridge installed too, 1.2.5's discs Beta
lacks (items 2258 to 2266) are reserved: the bridge builds them at 1.2.5's
numbers when a 1.2.5 mod reads them (Thaumcraft does), and StationAPI numbers
its own items from 2258, so a first launch stopped on Better Than Modern's
carrots and discs there (`ids.conflict item 2259`). The bridge gives a 1.2.5
game block it has to move no reserved number: it gave nether brick 4094, which a
Railcraft file brought from 1.2.5 names, and each thing that named nether brick
named Railcraft's loaders. The block and item constructors' head (sites
`registry.block-id`, `registry.item-id`) gives a block or item StationAPI
numbers itself the next number its registry has not handed out and the plan
does not reserve. A reserved classic block above 255 is no conflict. Each
machine reads its own files, so the reserved lines stay out of the host's first
packet; the id tables the host sends compare the numbers given.

## Classic id findings

A classic pack alone keeps its numbers. Without ID Resolver the plan checks for
collisions between config files whose names match installed root mod classes
(after dropping the extension and optional mod_ prefix). A leftover file or
registration record from an earlier pack cannot stop this launch. A mod whose
file has another name may still collide at registration. No ranges are reserved.
Back up an existing world before changing a number. Restore its original
configuration if the world used the old number.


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

**A 1.2.5 mod put over another mod's block or item is a named finding
(`ids.replaced`), in the log and in `resolver-findings.txt`.** It takes a number
given by hand, or a configuration file from another game: `block.id=396` in
EnderStorage's file, a bow's number in a Beta pack, turned the bow a chest held
into an Ender Chest with not a word. The game goes on, since the file asked for
it. A number the mods choose themselves is free of this.

**A number two owners claim is a named conflict (`ids.conflict`), not a
crash later.** At registration:

- StationAPI's registries are read once the classic mods have registered
  (`StationIds`): each block and item by its name, the classic mods' under
  `modloader:<kind>_<id>`. A classic block numbered 256 or above (a jar-mod that
  widens block ids) that the plan does not reserve is logged as `ids.unreserved`:
  StationAPI numbered nothing there this start, but nothing yet keeps a world
  StationAPI saved earlier from numbering one of its blocks there (a classic pack's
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
  is so (a block's, when its two neighbours are free or its own mod's too),
  else takes the highest such number whose two neighbours are free too
  (the highest such number when none has that room). A block's is below 4096,
  all that Forge 1.2.5 has: its mods keep a block id in 12 bits and in tables of
  4096 (`Ids`, rule `ids.era125-choice`); Forge's file saves it, and the
  next launch's plan reads the file (`era125/` and `config/`, above) and
  reserves it before StationAPI numbers. A block asked next to the one asked
  just before keeps that neighbour (BuildCraft's still and moving oil:
  moving = still − 1). The earlier one never moves for it, since its mod may
  have read it: Railcraft's elevator and Extra Bees' hive stood in a world under
  a number their file no longer held, and were gone at the next launch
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
  fixed number another ecosystem's item or another mod's block holds or was
  promised (BuildCraft's gates and pipe wires) gets the number `config/bridge-1.2.5.cfg` gave it, else the highest
  free one, saved there in Forge's item category as `<class>.<asked>`, which
  the next plan reserves as any Forge file's (`FixedIds`, rule
  `ids.era125-fixed`). A mod that keeps its numbers in a file format of its own
  (Equivalent Exchange's `mod_EE.props`) has each new `Block...` and `Item...`
  default chosen the same way, before its file saves it (`OwnFiles`, rule
  `ids.era125-own-file`). **A 1.2.5 game block or item never lands on another
  ecosystem's.** The bridge builds the 1.2.5-only blocks and items a mod
  reads (`Block.VINE`, `Item.BLAZE_ROD`) at 1.2.5's numbers, after the
  classic mods registered; a classic pack's ID Resolver hands a game-package class
  its asked number, so the 1.2.5 cauldron, vines and stone bricks took the
  places of IC2's machines, RedPower's lamps, Equivalent Exchange's dark
  matter and Better Than Wolves' items (48 entries in the mix with
  Thaumcraft, Forestry and Railcraft): a world's IC2 machines read as
  cauldrons. With several ecosystems the bridge copies the tables before each
  such block or item is built; one built over another mod's gives the number
  back and takes the number `config/bridge-1.2.5.cfg` gave it before, else
  the highest free one, saved there as `minecraft125.<kind>.<asked>` (Forge keys are letters, digits and dots)
  (`Displaced`, rule `ids.era125-vanilla`). A new item property whose default
  is a number of the game's own items (1.2.5's, 256 to 385 and the records)
  keeps the default, as alone: the number is no item's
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
  before, EnderStorage's ender chest took a classic pack's zipline's type, and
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
`ids.host-numbered-stacks`). On a StationAPI pack host with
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

StationAPI's blocks above 255 do not fit the protocol's byte. A StationAPI-only
plan has no ranges to reserve but needs the same packets as a mixed pack.
The same holds for 1.2.5 mods, numbered from 4095 down, and for a pack whose
jar-mods replace the game's chunk. On both host and guest any of the three
sets the default below the player's files and command line. The plan turns
on wide ids (`ids.extend=on`, `ids.extend.storage=loader` with StationAPI,
unless the player set them): the wide-ids adapter carries the full ids to guests, next to each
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
