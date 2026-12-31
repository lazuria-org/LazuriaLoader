# Multiplayer

Serves a client's world to other players, on the LAN or as a server with no window, and keeps each guest's copy in step: chunks, entities, menus, commands. `formats` describes what goes over the wire.

**Not here:** It teaches no mod ecosystem. A fix for one mod goes in `src/mods/patches`.

| | |
| --- | --- |
| Starts at | `HostAdapter`, `game/DedicatedHost` |
| Uses | `api`, `core`, `launch`, `mods/wideids` |
| Rules | [host-contract.md](../../docs/reference/host-contract.md) |

| `game/` folder | What it holds |
| --- | --- |
| `server` | the running host: its start, settings, sockets, logins, worlds and player files |
| `plugins` | dedicated world access, edit decisions and machine ownership. The Java half owns the [plugin contract](java/lazuria/multiplayer/plugins/api/ServerPlugin.java), commands, tasks and lifecycle |
| `guest` | one guest on the host: its player, moves and actions |
| `world` | chunks, blocks, block entities, weather and sounds sent to guests |
| `entities` | which guest sees which entity, and its spawn and movement packets |
| `menus` | menus run on the host and copied to a guest, and the stacks they carry |
| `console` | commands from the console, chat and the remote console, and who may use them |
| `wire` | the side channel the loader's own messages travel on |
| `joined` | the other end: a client that joined a host |
| `modcode` | runs single-player mod code once per player |
| `proof` | scripted players and traces for tests |

`java/rules` holds decisions with no game class in them, so they are tested alone. `java/modcode` changes mod classes as
they load.
