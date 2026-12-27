# Recipes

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
without both ModLoader and StationAPI. In a mix of a StationAPI
pack, a classic pack and five 1.2.5 mods (Iron Chests, EnderStorage, BuildCraft,
IC2 and RedPower), the shared mods settled to their classic copies, no furnace input has
recipes of two ecosystems: StationAPI's stack recipes there smelt items no
other mod smelts (coal, redstone and lapis ore, glass), and the 1.2.5 mods
with recipes by metadata (IC2's iron ingot into refined iron, Thaumcraft's
greatwood) are blocked copies with the classic copies chosen. With `ic2 =
"1.2.5"` IC2 1.2.5's recipe by metadata is the furnace's: a guest smelts an iron
ingot into its refined iron there.
