# World kit (`worldkit` tool)

A test tool shipped in the client loader archive, off by default. With every `worldkit.*` setting
empty it registers nothing and the game is unchanged. It runs inside a client world (single player
or the hosting adapter's dedicated host), so mods that only run in single player build and run
their own blocks. Nothing in it names a mod: what a world holds comes from the registries and from
data files.

| Setting (`lazuria.<key>`) | Meaning |
| --- | --- |
| `worldkit.export=DIR` | Write the registry snapshot to `DIR` once a world is open |
| `worldkit.census=N` | With an export: `world.tsv`, how many of each block the N by N chunks about the world's centre hold, and between which heights |
| `worldkit.city=FILE` | Build the layout `FILE` into the open world, once (a marker in the world's `data/` folder keeps it from building twice) |
| `worldkit.scenery=FILE` | Dress a world that already holds a layout with the scenery file `FILE` (below), once (a marker in the world's `data/` folder keeps it from dressing twice) |
| `worldkit.out=DIR` | Where the build writes `lots.json` and `build.log`, and the scenery pass `scenery.log` (default: `out/` beside the layout or scenery file) |
| `worldkit.decorate=N` | Ticks between loading the layout's chunks and building, so terrain decoration (including any a mod defers) is done first (default 200) |
| `worldkit.settle=N` | Ticks to run after the build (or export) before saving (default 200) |
| `worldkit.exit=on` | Save and end the process after settling |
| `worldkit.watch=LOTS`, `worldkit.watch-out=FILE`, `worldkit.watch-every=N` | Observation rows per lot every `N` ticks (default 200) while the world runs |
| `worldkit.keep-alive=NAME,...` | While the world runs, put each named player whose health falls under 10 back at 20, where the world's authority is (single player, or a host for its guests), so a scripted test player hit by a mob plays on |
| `worldkit.keep=LOTS`, `worldkit.keep-every=N` | While the world runs, every `N` ticks (default 100), in loaded chunks: set back the age of each dropped item of the lots' `displays` (or drop it again when gone), and spawn again each living entity a pen showed when its pen holds none of its kind (and the last one seen there despawned inside its whole pen); every tick, set each spawner cage's delay back to 32767, so a cage never spawns; each pass, remove a monster of a kind a pen shows that stands outside every pen of its kind with no player within 128 blocks (the despawn single player gives it: a host with no guest near has no player, and a pen's Floob ship would fill the world with Floobs) |
| `worldkit.shots=FILE`, `worldkit.open=WORLD`, `worldkit.shot-ticks=N` | Overview screenshots in a windowed client (below) |
| `worldkit.gallery=DIR` | In a windowed client, with the world `worldkit.open` names, a picture of each item's icon and of each block standing, page by page, with `icons.tsv` and `blocks.tsv` saying what each place shows; then the process ends |
| `worldkit.gallery-blocks=FILE` | With a gallery: only the blocks whose `id metadata` the file lists, a line each, so that two games show the same pages |

A dedicated host answers a chunk no guest holds with the empty chunk, and terrain decoration reads
the chunks around the one it decorates, so a generation run on one sets `host.load-any-chunk=on`
(the host then loads any chunk asked for, as single player). A typical generation run is a dedicated host (`Launch host`) with `worldkit.city`, `worldkit.out`
and `worldkit.exit=on`; the saved world is then served by any host.

## Registry export

Tab-separated files with a header row. The `mod` column is the file name of the archive the class
belongs to, or `game`. The game loads the last copy (jar-mods in install order, later ones replacing
earlier copies, `mods/` archives last, as a jar-mod agent orders them); a class that several archives
ship belongs to the largest of them, so a small patch that replaces a mod's class, or a small mod
that carries a copy of another's, does not take what the class registers. The `owner` column names
both, `HOME<LOADED`, when they differ (`game<ARCHIVE` for a base game class an archive replaced).
A derived copy is skipped. Its label can contain `>` and need not be a file path. A
base-game class reused for a new id is attributed to the archive whose class holds the object in a
static field.

| File | One row per |
| --- | --- |
| `blocks.tsv` | block id and distinct metadata value: a value counts when its six face sprites, dropped metadata or item name differ from every lower value's. Columns: class, translation key, item name, material class (`liquid`, `fire`, `portal`, `explosive`, `plant`, `air`, `solid`), block entity key and class |
| `items.tsv` | item id and distinct damage value (by name, for items with subtypes) |
| `entities.tsv`, `block-entities.tsv` | registered key |
| `recipes.tsv`, `smelting.tsv` | recipe; attributed to the result's owner, plus the recipe class's owner and the cells in a row (0 for a shapeless recipe) |

A recipe row's `inputs` are its cells as `id:damage xcount`, `_` for an empty cell. A StationAPI cell holds a
tag or a stack: a tag reads as the lowest-numbered item in it. A Forge ore-dictionary cell (1.2.5's
`ShapedOreRecipe` and `ShapelessOreRecipe`, and IndustrialCraft's) holds a stack, a list of stacks or an ore's name:
a list or name reads as its first stack.
A tag with no item found and an empty list read as `?`, never as an empty cell; `-` means no cells were read.
| `mods.tsv` | archive, with its counts |

## Layout file

```json
{
  "name": "City", "names": "names.tsv", "center": [0, 0],
  "floor": 63, "radius": 200, "clear_to": 127, "floor_lights": 6, "avenue": 2, "hub": 15,
  "districts": [
    {"name": "Museum", "where": "north", "kind": "museum", "dir": -1, "start": 12, "x": [-295, 295],
     "plot_width": 34, "fill_slots": 9, "fill_count": 4, "skip": ["game"], "skip_entities": [], "skip_displays": [],
     "power": [{"mod": "ARCHIVE", "block": "class:Name", "meta": 0, "fuel": {"item": "263", "count": 64, "slot": 1}}]},
    {"name": "Industrial", "kind": "fixtures", "dir": 1, "start": 12, "x": [3, 295],
     "fixtures": ["fixtures/a.json"]}
  ]
}
```

- `center` defaults to the world spawn. The builder moves the player to the centre and loads each
  chunk it touches through the world's chunk cache, so the square is not bound to the player's
  surroundings; every chunk of the square stays loaded until the world is saved, which bounds the
  radius by the heap (300, on a 3 GB host with its mod packs, leaves the heap little
  room). A district that reaches past the radius is listed in `build.log`. `floor_lights: N` sets a glowstone
  in the floor every `N` blocks each way, so open ground between lots spawns no hostile mobs at night
  (6 keeps every floor block at light 9 or more). The base is a flat square of `radius` at `floor` (grass, dirt,
  stone below; caves and water under the surface filled), with every chunk loaded first so terrain
  decoration is done before anything is built.
- A hub plaza sits at the centre, with a sign per district. A north-south avenue and an east-west
  road cross it.
- Districts pack lots in rows along three-wide streets that start at the avenue; `dir` is the side
  (+1 south, -1 north), `start` the distance from the hub, `x` the span across. Lots face their street
  (front row two blocks from its centre line), so a bot walks hub, avenue, street, post in straight lines.
- `names` (optional) is a tab-separated file mapping archive file names to display names for lot
  names and signs.

### Museum districts

One fenced plot per archive that registers something of its own (a block or item id outside the base
game's, or an entity), minus `skip`, smallest first (`range: [from, to]` takes a slice of that order,
so a museum can span two districts). An archive that only registers base-game ids again (a tweak of a
game block) gets no plot. A plot holds, from the street back:

- a front row of the archive's container blocks (the stations, filled with the archive's own items)
  and chests holding one of each of its items (stations too);
- rows of its block ids, each a sign naming the id followed by its variants two blocks apart (a block
  with an item: each distinct damage value of the item, placed by the item's own code, which makes the
  block entity and orientation as a player's placement does; a block without one: each distinct
  metadata value, set directly); liquids get a glass basin, fire a netherrack base;
- the archive's items that place a block when used on the floor (anything else they do is undone);
- its items as dropped items in glass cases, a wall sign naming each (`item_rows`, default 2 rows),
  and up to `recipes` (default 3) of its crafting recipes: the ingredients as dropped items on a 3x3
  grid under glass, read as a crafting grid from the street, the result beside it; recipes go beside
  a single row of cases when they fit there. A dropped item is a live entity that mobs see through
  glass: items whose translation key is in `skip_displays` are never dropped, only kept in the chests
  (`item.SioChiuLe`, which Fossils' penned Mosasaurus chases from 120 blocks away while
  its mod prints a chat line every tick). b1.7.3 has no item frames, and a dropped item is removed
  6000 ticks after it was dropped (a saved one keeps at most 32768 more), so on a world that runs
  longer than that the items stay on show only with `worldkit.keep` (below); the chests and signs stay;
- a glass pen with a glowstone roof per entity, starting `pen_setback` (default 9) or more rows behind
  the front row, so a visitor on the street stays out of reach of a mob that hits through glass (a
  creeper's lightning), and a mob spawner cage behind each mob (its delay set
  to `cage_delay`, default 32767, the most a saved spawner keeps; it counts down only while a player is
  within 16 blocks, so without `worldkit.keep`, which holds it there, a cage spawns its mob after 27
  minutes of a player nearby: serve a museum with `worldkit.keep`). The game removes a mob some time after every player is 32 blocks off; the cage
  keeps showing it, and `worldkit.keep` puts the live one back. A non-living entity that is gone or
  moves off on its own within 60 ticks (a projectile) has its pen taken down.

A `power` entry whose `mod` is part of the archive name puts its block under each machine, with its
fuel. Every placed block entity must save and tick once, and every entity must tick three times and
save, or it is removed and recorded: one broken object never stops the build or breaks a later save.
A block of a block-entity class left without one (placed in a way its mod never places it) is removed
as well, unless the block's own factory makes none at that metadata (a Forge 1.2.5 block's
`getBlockEntity(metadata)`: Thaumcraft's plain wood and leaves have none). A block whose item has subtypes
but names every damage alike (Thaumcraft's apparatus) shows the block's distinct metadata values as its
damage values. An entity is spawned with its box's foot on the spot (a minecart's position is half its
height above its foot) and must stay where it was put. A clear that throws in a block's removal (a broken
block entity) drops the block entity and clears again. An entity whose renderer draws without reading the place it is given is a stand-in that its
mod only draws through (a block entity renderer moves to its block and draws it there); in a world,
the world renderer would draw it at the camera, on every nearby player's head. It gets no pen, is
listed in its lot's `stand_ins`, and a fixture's `entity` op records it as `stand-in`.

A plot that shows nothing is cleared and its archive goes on the board: a museum district with a
`board` title (`"board": "Patches and tweaks"`) gets one more plot, built after every district, with
rows of plank walls holding a wall sign per archive that has classes but no plot (a patch, a tweak, a
library), in title order: its name and what it does (`patches` and the mod whose classes it replaces
most, `changes game` and how many game classes it replaces, or `own code`), then a sign per stand-in
entity naming the plot it belongs to. A board leaves out the archives its district's `skip` names, so
several museum districts that each skip the others' archives (one per mod pack) get a board each,
and each board names the stand-ins of its own district's plots.

The square is levelled twice: fetching a chunk while levelling can still set off decoration (a mod's
trees) that lands in columns already levelled.

### Fixture files

```json
{"name": "a", "group": "power", "notes": "...", "size": [13, 3],
 "ops": [{"op": "use", "at": [1, 1, 0], "item": "class:Name", "damage": 0, "yaw": 0}],
 "stations": [{"at": [10, 1, 0], "role": "harvest", "slots": [2]}],
 "expect": [{"at": [10, 1, 0], "slot": 2, "item": "key:item.x", "min": 1, "within": 2400}],
 "conserve": {"in": ["15"], "out": ["key:item.x"], "rule": "..."},
 "boundary": [0, 0, -1, 12, 3, 2]}
```

Positions are lot coordinates `[u, y, v]`: `u` along the street, `v` away from it (row 0 is the
front row), `y = 1` the first block above the floor. Blocks and items are named by reference: a
number or `id:N`, `key:TRANSLATION_KEY`, or `class:NAME` (simple or dotted runtime name; lowest id
wins). Ops: `set` (at, block, meta, quiet), `fill` and `outline` (from, to, block, meta, quiet),
`use` (at, item, damage, yaw: the item's own placement code, as a player's right click on the block
below), `put` (at, slot, item, damage, count), `entity` (at, key, yaw), `sign` (at, lines), `fire`
(at). Every other key passes through to the lot metadata, positions converted to world coordinates
and item references to ids. Station roles: `operate` (watch_ticks), `feed` (slot, item, count),
`take` (slot), `harvest` (slots), `build` (item); `together: true` makes contention.

## Scenery

A scenery file dresses a built layout with vanilla blocks only (ids up to 96, never a mod's). It runs
at the end of a build when the layout names it (`"scenery": "FILE"`), or alone on a saved world with
`worldkit.scenery`, where its `layout` and `lots` keys name the layout and the build's `lots.json`.
Nothing goes into a lot's box (its bounds and fixture boundary, at every height), onto a road from the
floor to `road_clear` (default 4) above it, or outside the square, and loose pieces (trees, beds,
lamps) keep out of columns earlier scenery took. A piece is placed whole or not at all.

```json
{"layout": "city.json", "lots": "out/lots.json", "prefabs": ["prefabs.json"], "light": {"min": 8, "up": 24},
 "place": [{"prefab": "fountain", "at": [12, 0, 7], "mirror": ["", "x", "z", "xz"]},
           {"prefab": "tower", "lot": "LOT NAME", "at": [0, 0, 9]}, {"pond": [9, 6], "at": [60, 0, -194]}],
 "halls": {"kind": "industrial", "roof": 10, "pillar": [17, 0], "deck": [20, 0], "beam": [5, 0], "edge": [44, 3],
           "chimney": [45, 0], "chimney_top": 16, "stripes": [[35, 4], [35, 15]], "catwalk": 6},
 "plots": {"kind": "museum", "hedge": "hedge", "post": "hedge-post", "gate": "gate-post", "post_every": 6},
 "road_lamps": {"prefab": "lamp", "every": 12, "offset": 1},
 "paths": [{"from": [-190, -182], "to": [190, -182], "width": 3, "block": [13, 0], "edge": [4, 0], "light_every": 8}],
 "border": {"inset": 0, "layers": [[4, 0], [18, 0]], "post": "border-post", "gate": "border-gate", "post_every": 8},
 "rows": [{"from": [26, 7], "to": [196, 7], "every": 7, "items": ["tree:oak", "bed:7x3"], "mirror": ["", "x"]}],
 "scatter": [{"area": [-198, -198, 198, 198], "step": 8, "jitter": 2, "seed": 11, "items": {"tree:oak": 6, "none": 3}}]}
```

Positions are `[x, y, z]` from the layout's centre (`y = 0` is the floor), or from a lot's box corner
(lowest x and z) with `lot`. The pass runs in this order:

1. The floor lights on open ground are taken up.
2. `place`: named prefabs, trees (`"tree": "oak"`, `birch`, `spruce`, `bush`), ponds and flower beds
   (`[w, d]`), once per entry of `mirror` (along `x`, `z` or both).
3. `halls` over every lot of a kind: pillars in the gaps beside it, a glass roof with plank beams two
   blocks above its box (the lot's columns are opened from there up), a chimney, a striped yard and a
   catwalk behind it, and a wall sign with its title over the street. `plots` around every lot of a
   kind: a hedge with lit posts in the gaps beside it and the row behind it, and a post with its title
   at its front corner. `road_lamps` beside every road, sides alternating.
4. `paths` (paved strips, lit under glass every `light_every` blocks on the centre line or
   `edge_light_every` on the edges; `dash` dashes the centre line), the `border` (`layers` from the
   floor up, posts, a gate pillar beside each road that reaches it), `rows` and `scatter` (items
   `tree:KIND`, `bed:WxD`, `pond:WxD`, `prefab:NAME`, `none`).
5. The night light. Block light is worked out over the square, up to `up` above the floor. Every cell
   outside the lots where a hostile mob could spawn (a solid block below, room for its body) gets
   `min` or more, from a floor light (glowstone under glass, or flush where that does not reach) or by
   turning the scenery block it stands on into glowstone; every such cell inside a lot keeps at least
   the light it had before the pass (counted up to `min`).

A prefabs file maps names to op lists: `["fill", x0, y0, z0, x1, y1, z1, id, meta]`, `["set", x, y,
z, id, meta]`, `["sign", x, y, z, rotation, lines...]`, `["wall", x, y, z, facing, lines...]` (a wall
sign), `["district", x, y, z, facing, index]` (a wall sign with the layout's district `index`: its
name, where it lies, its lot count), `["title", x, y, z, rotation]` (the lot's title; rotation -1
faces its street), `["ring", x, y, z, radius, id, meta]`, `["tree", x, z, kind]` and `["prefab",
name, x, y, z]`. A mirror turns stairs, signs, torches, ladders and pumpkins with it.

`scenery.log` has placed and refused counts per kind, each refused piece with the reason, the night
light's counts and any cell it could not light. A scenery file with `"edits": false` opens, passes
and saves the world the same way and changes nothing: the control for the layout check.

## Layout check

`java -cp LOADER_CLIENT_JAR lazuria.tools.worldkit.LayoutCheck LOTS BEFORE AFTER [SCENES] [--strict]`
compares two saves of one layout, read from their region files outside the game, and exits 1 on any
difference in a lot box (bounds, fixture boundary, and every `observe` box of the scenes in `SCENES`):
a block id or metadata, or a block entity appearing, going or changing kind. It also compares each
station's block, the floor and the two cells above it along each station's walking path, and each
scene's start pose. Block entities whose saved state differs (a generator that burned on while the
world was open) are counted by kind and fail only with `--strict`. Opening and saving a world moves
clocks and redstone even without edits, so `BEFORE` may name several saves, comma-separated, and a cell
passes when it matches any of them: give the untouched save and a control run of the same pass.

## `lots.json`

`format` (`worldkit-lots 1`), `name`, `center`, `spawn`, `floor`, `districts`, `summary` and one
`lots` entry per lot, one per line: `name`, `kind`, `mod`, `title`, `bounds` (world box, fence
included, 8 high), `street_z`, `dir`, `front`, `stations` (each: `pos`, `block`, `meta`, `role`,
`post`, `path`, plus the fixture's keys), `entities` (key, position, spawn status, `cage`), `displays`
(dropped items on show: x, y, z, item id, damage), `stand_ins` (entity keys), `facts` (counts,
and a fixture's `expect`, `conserve`, `boundary`, `notes`), `failures` (first 50) and
`failure_count`.

## Scenes and station plans

`java -cp LOADER_CLIENT_JAR lazuria.tools.worldkit.Scenes LOTS OUT [WORLD]` writes, per lot:

- `OUT/scenes/<lot>.twin`: a twin scene (`twin-scene 1`). The driver keys (`ticks`, `time`,
  `frames-every`, `kit`, the timeline) are the twin driver's. Lot scenes add keys for the runner and
  comparator: `fixture`, `world` (the built world to copy in), `start X Y Z YAW PITCH` (the subject's
  pose at tick 0), `observe CHANNEL BOX` (`blocks`, `block-entities`, `items`, `entities`) and
  `pass RULE` (`same CHANNEL`, `conserve-items`, `menu-opens N X Y Z`, `expect JSON`). The timeline
  walks from post to post along the street, opens each station, takes a frame and closes it.
- `OUT/plans/<lot>.json`: a `lazuria-loadbot stations --plan` plan, one bot per station, with the
  lot's road path as `via` waypoints and a `give` setup line for each feeding bot.
- `OUT/index.tsv`.

## Watch rows

`tick time wall_ms tps lot block_entities items entities players detail`: per lot (a fixture's
`boundary`, else its bounds), the block entities inside, the items they hold plus items lying there
(total, and `id:meta=count` in `detail`), other entities, players, and the tick rate since the last row.

## Overview pictures

`worldkit.shots=FILE` (with `worldkit.open=WORLD`, `worldkit.shot-ticks=N`, default 200) in a
windowed client: opens the save `WORLD` from the title screen, holds the player at each
`LABEL X Y Z YAW PITCH [TIME]` line of `FILE` (`TIME`: the time of day in ticks, default 6000, noon) for
`N` ticks with the HUD hidden, saves the frame as
`screenshots/worldkit-N.png` (read from the back buffer, not through the game's screenshot class,
which a pack may patch), and ends the process after the last one. It logs `[worldkit] hold LABEL`
40 ticks before each picture, so a script can also grab the display then.
