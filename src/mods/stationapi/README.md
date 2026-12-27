# StationAPI and Babric

Lets StationAPI mods share the game with classic ones: textures, recipes, items, storage and dimensions. `launch` renames Babric mods before Fabric finds them.

**Not here:** It does not contain StationAPI.

| | |
| --- | --- |
| Starts at | `StationApiAdapter`, `launch/.../BridgeStep` |
| Uses | `api`, `launch` |
| Rules | [resolver/README.md](../../../docs/resolver/README.md) |

| `compat/` folder | What it settles between classic mods and StationAPI |
| --- | --- |
| `textures` | who draws a block or item picture, and from which sheet |
| `recipes` | whose recipe a crafting grid or furnace uses |
| `blocks` | block numbers, block storage and mining |
| `guests` | StationAPI's worlds and numbers on a client that joined a host |
| `worlds` | dimensions and animals |
| `screens` | menus two mods lay out at once |
| `start` | what starts before what |
| `shape` | gives a jar-mod's copy of a game class the form StationAPI's mixins look for |
