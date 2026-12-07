# World kit (`worldkit` tool)

A test tool shipped in the client loader archive, off by default. With every `worldkit.*` setting
empty it registers nothing and the game is unchanged. It runs inside a client world (single player
or the hosting adapter's dedicated host), so mods that only run in single player build and run
their own blocks. Nothing in it names a mod: what a world holds comes from the registries and from
data files.

| Setting (`lazuli.loader.<key>`) | Meaning |
| --- | --- |
| `worldkit.export=DIR` | Write the registry snapshot to `DIR` once a world is open |
| `worldkit.settle=N` | Ticks to run after the export before saving (default 200) |
| `worldkit.exit=on` | Save and end the process after settling |

A typical run is a dedicated host (`Launch host`) with `worldkit.export` and `worldkit.exit=on`.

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
