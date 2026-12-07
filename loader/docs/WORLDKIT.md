# World kit (`worldkit` tool)

A test tool shipped in the client loader archive, off by default. With every `worldkit.*` setting
empty it registers nothing and the game is unchanged. It runs inside a client world (single player
or the hosting adapter's dedicated host), so mods that only run in single player build and run
their own blocks. Nothing in it names a mod: what a world holds comes from the registries and from
data files.

| Setting (`lazuli.loader.<key>`) | Meaning |
| --- | --- |
| `worldkit.export=DIR` | Write the registry snapshot to `DIR` once a world is open |
| `worldkit.city=FILE` | Build the layout `FILE` into the open world, once (a marker in the world's `data/` folder keeps it from building twice) |
| `worldkit.out=DIR` | Where the build writes `lots.json` and `build.log` (default: `out/` beside the layout) |
| `worldkit.decorate=N` | Ticks between loading the layout's chunks and building, so terrain decoration (including any a mod defers) is done first (default 200) |
| `worldkit.settle=N` | Ticks to run after the build (or export) before saving (default 200) |
| `worldkit.exit=on` | Save and end the process after settling |
| `worldkit.watch=LOTS`, `worldkit.watch-out=FILE`, `worldkit.watch-every=N` | Observation rows per lot every `N` ticks (default 200) while the world runs |
| `worldkit.shots=FILE`, `worldkit.open=WORLD`, `worldkit.shot-ticks=N` | Overview screenshots in a windowed client (below) |

A typical generation run is a dedicated host (`Launch host`) with `worldkit.city`, `worldkit.out`
and `worldkit.exit=on`; the saved world is then served by any host.

## Registry export

Tab-separated files with a header row. The `mod` column is the file name of the archive whose class
the game loaded (jar-mods in install order, later ones replacing earlier copies, `mods/` archives
last, as a jar-mod agent orders them), or `game`. The `owner` column adds `game<ARCHIVE` for a base
game class an archive replaced. A base-game class reused for a new id is attributed to the archive
whose class holds the object in a static field.

| File | One row per |
| --- | --- |
| `blocks.tsv` | block id and distinct metadata value: a value counts when its six face sprites, dropped metadata or item name differ from every lower value's. Columns: class, translation key, item name, material class (`liquid`, `fire`, `portal`, `explosive`, `plant`, `air`, `solid`), block entity key and class |
| `items.tsv` | item id and distinct damage value (by name, for items with subtypes) |
| `entities.tsv`, `block-entities.tsv` | registered key |
| `recipes.tsv`, `smelting.tsv` | recipe; attributed to the result's owner, plus the recipe class's owner |
| `mods.tsv` | archive, with its counts |

## Layout file

```json
{
  "name": "City", "names": "names.tsv", "center": [0, 0],
  "floor": 63, "radius": 200, "clear_to": 127, "floor_lights": 6, "avenue": 2, "hub": 15,
  "districts": [
    {"name": "Museum", "where": "north", "kind": "museum", "dir": -1, "start": 12, "x": [-295, 295],
     "plot_width": 34, "fill_slots": 9, "fill_count": 4, "skip": ["game"], "skip_entities": [],
     "power": [{"mod": "ARCHIVE", "block": "class:Name", "meta": 0, "fuel": {"item": "263", "count": 64, "slot": 1}}]},
    {"name": "Industrial", "kind": "fixtures", "dir": 1, "start": 12, "x": [3, 295],
     "fixtures": ["fixtures/a.json"]}
  ]
}
```

- `center` defaults to the world spawn. A client world keeps only the chunks within 15 of the
  player's chunk, and silently drops edits elsewhere, so the builder moves the player to the centre
  and `radius` must stay at 208 or below (the square plus a two-chunk ring inside that window); a
  district that reaches past the radius is listed in `build.log`. `floor_lights: N` sets a glowstone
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

One fenced plot per archive (minus `skip`), smallest first (`range: [from, to]` takes a slice of
that order, so a museum can span two districts): a front row of the archive's container
blocks (the stations), one row per block id with a sign and each variant two blocks apart (a block
with an item: each distinct damage value of the item, placed by the item's own code, which makes the
block entity and orientation as a player's placement does; a block without one: each distinct
metadata value, set directly), then the archive's items that place a block when used on the floor (anything else they do
is undone), then a glass pen with a glowstone roof per entity. Liquids get a glass basin, fire a
netherrack base. Containers are filled with the archive's own items. A `power` entry whose `mod` is
part of the archive name puts its block under each machine, with its fuel. Every placed block entity
must save and tick once, and every entity must tick three times and save, or it is removed and
recorded: one broken object never stops the build or breaks a later save. A block of a
block-entity class left without one (placed in a way its mod never places it) is removed as well.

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

## `lots.json`

`format` (`worldkit-lots 1`), `name`, `center`, `spawn`, `floor`, `districts`, `summary` and one
`lots` entry per lot, one per line: `name`, `kind`, `mod`, `title`, `bounds` (world box, fence
included, 8 high), `street_z`, `dir`, `front`, `stations` (each: `pos`, `block`, `meta`, `role`,
`post`, `path`, plus the fixture's keys), `entities` (key, position, spawn status), `facts` (counts,
and a fixture's `expect`, `conserve`, `boundary`, `notes`), `failures` (first 50) and
`failure_count`.

## Scenes and station plans

`java -cp LOADER_CLIENT_JAR lazuli.loader.tool.worldkit.Scenes LOTS OUT [WORLD]` writes, per lot:

- `OUT/scenes/<lot>.twin`: a twin scene (`twin-scene 1`). The driver keys (`ticks`, `time`,
  `frames-every`, `kit`, the timeline) are the twin driver's. Lot scenes add keys for the runner and
  comparator: `fixture`, `world` (the built world to copy in), `start X Y Z YAW PITCH` (the subject's
  pose at tick 0), `observe CHANNEL BOX` (`blocks`, `block-entities`, `items`, `entities`) and
  `pass RULE` (`same CHANNEL`, `conserve-items`, `menu-opens N X Y Z`, `expect JSON`). The timeline
  walks from post to post along the street, opens each station, takes a frame and closes it.
- `OUT/plans/<lot>.json`: a `lazuli-loadbot stations --plan` plan, one bot per station, with the
  lot's road path as `via` waypoints and a `give` setup line for each feeding bot.
- `OUT/index.tsv`.

## Watch rows

`tick time wall_ms tps lot block_entities items entities players detail`: per lot (a fixture's
`boundary`, else its bounds), the block entities inside, the items they hold plus items lying there
(total, and `id:meta=count` in `detail`), other entities, players, and the tick rate since the last row.

## Overview pictures

`worldkit.shots=FILE` (with `worldkit.open=WORLD`, `worldkit.shot-ticks=N`, default 200) in a
windowed client: opens the save `WORLD` from the title screen, holds the player at each
`LABEL X Y Z YAW PITCH` line of `FILE` for `N` ticks with the HUD hidden, saves the frame as
`screenshots/worldkit-N.png` (read from the back buffer, not through the game's screenshot class,
which a pack may patch), and ends the process after the last one. It logs `[worldkit] hold LABEL`
40 ticks before each picture, so a script can also grab the display then.
