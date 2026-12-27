# Minecraft 1.2.5 mods

`java` translates a 1.2.5 mod to Beta as it loads. `game` is the 1.2.5 ModLoader, Forge and game API those mods call, rebuilt on Beta.

**Not here:** It gives Beta no 1.2.5 content of its own.

| | |
| --- | --- |
| Starts at | `Bridge125Adapter` |
| Uses | `api`, `core`, `mods/modloader`, `mods/wideids` |
| Rules | [bridge-125.md](../../../docs/reference/bridge-125.md) |

| `java/` folder | What it does |
| --- | --- |
| `translate` | rewrites a 1.2.5 mod's classes for Beta, after checking that all they name exists |
| `sites` | changes game classes where Forge 1.2.5's own code asked the mods |
| `jar125` | reads the player's 1.2.5 JAR |
