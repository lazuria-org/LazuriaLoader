# Hosting a client world (`hosting` adapter)

Beta single player runs the world inside the client, so mods written only for single player carry
all their logic there. The `hosting` adapter serves that world to other lazuli-loader clients: the
host's world is the authority, guests are thin and untrusted. It is off by default; with every
setting below at its default the adapter registers nothing and the game is unchanged.

| Setting (`lazuli.loader.<key>` or `config/lazuli-loader.properties`) | Default | Meaning |
| --- | --- | --- |
| `host.mode` | `off` | `lan`: serve the single-player world this client opens. `dedicated`: the same, in a headless client started by `Launch host` |
| `host.port`, `host.bind` | `25565`, `0.0.0.0` | Listen address |
| `host.view-distance` | `10` | Chunks around each guest (3 to 15) |
| `host.max-players` | `20` | |
| `host.broadcast`, `host.motd` | `on` | LAN announcement, `[MOTD]motd[/MOTD][AD]port[/AD]` to UDP 4445 of 224.0.2.60, the LAN broadcast address and this machine, every 1.5 s |
| `host.join` | `off` | `on`: this client may join a host (asks for the host side channel at login) |
| `host.discover` | `off` | `on`: listen for announcements; logs each host and fills the multiplayer address field |
| `host.packet` | `209` | Packet id of the host side channel; must be free on every peer |
| `host.world`, `host.seed`, `host.name` | `world`, `0`, `Host` | Dedicated host: the world folder, its seed when new, the client player's name |
| `host.script`, `host.trace`, `host.trace-box`, `host.trace-every` | | Proof hooks (below) |

## What a guest sees, and how

- **Login.** A guest asks for the host side channel in the login seed (`LoginFeatures`); a client
  that did not ask is refused with a message saying how to join. When the host keeps wide block ids
  (`ids.extend=on`), the guest must have asked for them too. The host's first side-channel packet
  carries its id tables (blocks, items, entities, block entities by class); a guest whose tables
  differ leaves, naming the first differences.
- **World.** Chunks, block changes (one block, a list under ten, else the changed box), wide ids
  before each, block entities as their own save data whenever it changes (behind the chunk data in
  the send queue), time, weather, world events, block events. A chunk is announced as it enters a
  guest's square; its data follows on a later tick, nearest first, once the announcement has left
  the send queue and while fewer than four packets wait in the chunk data queue, as the original
  server paces it. Sent together, the data could overtake its announcement and the guest would
  keep an empty chunk.
- **Movement.** A guest's moves are checked as the original server checks them. Once the host
  places a guest (login, respawn, a correction, `tp`), its moves are ignored until its client echoes
  that place; at login and respawn the place goes out once the guest's own chunk has. A knockback
  reaches the guest once and is then spent, as the original server's player loses it to friction.
- **Entities.** The original tracker's ranges and intervals; base-game entities by the original
  spawn packets, any other registered entity by its save data on the side channel; absolute
  moves, velocity, synced data, riders, equipment, entity events. A guest builds other players
  with its own player class, so mods that cast any player to it keep working.
- **Actions.** Each guest action runs the game's own single-player code (a survival interaction
  manager per guest) with the game's player context (`Minecraft.player`) pointed at that guest:
  mining (timed as the original server times it), using blocks and items, attacking, interacting,
  dropping. Range is checked first.
- **Menus.** Vanilla menus as the original server opens them. A menu a mod opens during a guest's
  action is kept off the host's screen, mirrored to the guest, and its window id sent on the side
  channel; a guest whose client did not open it (a mod that opens menus only outside network
  worlds) replays the action as in single player. A guest declares which menu class it has open;
  clicks in a menu the host does not have open are refused and the guest resynchronised.
- **Storage.** The world saves in the single-player format; guests' players go to
  `players/<name>.dat` with the world, as an original server keeps them. A guest's network world
  gets single-player storage of its own (`saves/lazuli-guest-<seed>`) for mods that keep per-world
  files.
- **Console** (dedicated host, standard input) and ops in chat: `list`, `stop`, `save-all`, `say`,
  `tell`, `me`, `time set|add`, `give`, `tp`, `kick`, `op`, `deop`, `ban`, `pardon`, `ban-ip`,
  `pardon-ip`, `whitelist on|off|list|add|remove`. Lists in `ops.txt`, `white-list.txt`,
  `banned-players.txt`, `banned-ips.txt`; white-list enforcement in `lazuli-host.properties`.

## Proof hooks

`host.script` runs scripted actions (`<tick> <action> <args>`, ticks from the first tick in a world)
through the client's own interaction manager, so one script plays in single player, as the LAN
host's own player, or as a guest. `host.trace` appends a record every `host.trace-every` ticks
(`T LABEL time WORLD_TIME wall MS`, with the wall clock, since a world's clock can stand still): a
hash of the blocks in `host.trace-box`, each block entity's save data hash, each player's position
and inventory (`P`) with its rotation, motion, on-ground, head-in-water, health, air, fire, hurt and
invulnerability timers (`Q`), other entities by class and position, and on a host the item conservation counters:
moves (clicks, closing a menu) that changed the item count, and the box's balance (items held,
stored and dropped there, plus blocks of the same ids). A host also writes a line for each chunk it
sends a guest (`K GUEST CHUNK_X CHUNK_Z TIMES tick N`); `TIMES` above 1 is a chunk sent again.

## Known limits

- The dedicated host is a client with no window: it needs a null-GL LWJGL on the class path.
- One dimension: guests do not travel through portals.
- Mod logic that reads the local player outside a guest's action (per-tick player effects) runs
  for the host's player only.
- Sounds a mod plays on the host stay there; explosions reach guests as block changes only.
