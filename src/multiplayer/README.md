# Multiplayer

Serves a client's world to other players, on the LAN or as a server with no window, and keeps each guest's copy in step: chunks, entities, menus, commands. `formats` describes what goes over the wire.

**Not here:** It teaches no mod ecosystem. A fix for one mod goes in `src/mods/patches`.

| | |
| --- | --- |
| Starts at | `HostAdapter`, `game/DedicatedHost` |
| Uses | `api`, `core`, `launch`, `mods/wideids` |
| Rules | [HOST_CONTRACT.md](../../docs/HOST_CONTRACT.md) |
