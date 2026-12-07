# Hosting a client world (`hosting` adapter)

Beta single player runs the world inside the client, so mods written only for single player carry
all their logic there. The `hosting` adapter serves that world to other lazuli-loader clients: the
host's world is the authority, guests are thin and untrusted. It is off by default; with every
setting below at its default the adapter registers nothing and the game is unchanged.

Settings come from two files in the game directory, one rule each, then from
`config/lazuli-loader.properties`; a system property `lazuli.loader.<key>` overrides any of them.

- **`server.properties`** (dedicated host only) keeps every vanilla Beta key and is read as the
  official server reads it: a missing file or key gets the official default written back.
  `server-ip`, `server-port`, `level-name`, `level-seed` (a number, else the text's hash, empty is
  random), `max-players`, `view-distance` (3 to 15 here), `white-list`, `pvp`, `spawn-monsters`,
  `spawn-animals`, `allow-nether`, `online-mode` and `allow-flight` are read; the host does not
  authenticate (`online-mode`) and does not enforce `allow-flight` yet.
- **`lazuria.toml`** holds the new keys, in `playtest.toml`'s TOML subset (strings, integers,
  booleans, arrays, `[table]` headers). An unknown key fails with its line and the nearest name. A
  LAN host may set the vanilla settings here too (`[host] port`, `view_distance`, ...); a dedicated
  host whose `lazuria.toml` sets one refuses to start and names both lines.

| `lazuria.toml` key (loader key) | Default | Meaning |
| --- | --- | --- |
| `host.mode` (`host.mode`) | `"off"` | `lan`: serve the single-player world this client opens. `dedicated`: the same, in a headless client started by `Launch host` |
| `host.join` | `false` | this client may join a host (asks for the host side channel at login) |
| `host.discover` | `false` | listen for LAN announcements; logs each host and fills the multiplayer address field |
| `host.broadcast`, `host.motd` | `true`, `"A lazuli-loader world"` | LAN announcement, `[MOTD]motd[/MOTD][AD]port[/AD]` to UDP 4445 of 224.0.2.60, the LAN broadcast address and this machine, every 1.5 s |
| `host.packet` | `209` | packet id of the host side channel; must be free on every peer |
| `host.chunks_per_tick` (`host.chunks-per-tick`) | `6` | chunks sent to a guest per tick |
| `host.name` | `"Host"` | dedicated host: the client player's name |
| `host.unload_chunks` | `false` | unload chunks no player sees (single player never does; some mods' block entities do not survive the reload) |
| `host.stats_every` | `1200` | ticks between load lines in the log; `0` for none |
| `ids.extend`, `ids.extend_packet`, `ids.remap` | | wide block ids, below |
| `commands.guest_commands` (`commands.guests`) | `false` | LAN: guests may run op commands, mod commands and plugin commands |
| `commands.singleplayer` | `false` | the built-in commands in a single-player world that is not hosted |
| `side_split.once` | `[]` | mod classes whose per-tick hook runs once, for the host's own player only |
| `[command_owners]` `<cmd> = "minecraft" \| "mod:<id>" \| "plugin:<id>"` | | pins the owner an unqualified command goes to |

Proof hooks (`host.script`, `host.trace`, `host.trace-box`, `host.trace-every`) are system
properties only.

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
  channel with what the action used (a block, the held item, an entity); a guest whose client did
  not open it (a mod that opens menus only outside network worlds) replays that action as in single
  player. A guest declares which menu class it has open; clicks in a menu the host does not have
  open are refused and the guest resynchronised. While a guest has a menu open on a block, that
  block entity is sent every tick it changes, so a mod screen's progress moves as in single player.
- **Player ticks (side split).** A guest's own tick runs with the player context on that guest.
  A loader's in-game tick hook (`BaseMod.OnTickInGame`) runs once for the host's own player, then
  once per guest when the mod's tick code, followed through the mod's own calls, reads the local
  player, uses the world and the open screen at most to check they are there, and calls no LWJGL;
  the decision is logged per mod. During a guest's pass, mod calls to `Keyboard.isKeyDown` and
  `Mouse.isButtonDown` answer "no": input stays on each player's own client.
- **Dimensions.** One world per dimension, as the official server keeps them. A guest's portal or
  a mod's own dimension travel (both of which switch the whole single-player game to a new world)
  moves only that guest's player into the host's world of that dimension; the host ticks the other
  dimensions with the player context on a guest who is there, and drops a world nobody has been in
  for 30 s. Guests touch the blocks they stand in, as the official server's moves do (portals, webs,
  cactus, mods' blocks). `allow-nether=false` keeps guests out of the Nether.
- **Beds.** A guest's sleep and wake reach it and its watchers; the night passes when every player
  sleeps; a guest respawns in the home dimension at its own bed when the bed is still there.
- **Storage.** The world saves in the single-player format; guests' players go to
  `players/<name>.dat` with the world, as an original server keeps them. A guest's network world
  gets single-player storage of its own (`saves/lazuli-guest-<seed>`) for mods that keep per-world
  files.
- **Chunks** (`host.unload_chunks = true`). Chunks outside every player's view (the host's own player keeps its render
  distance) and, in the home world, outside the 128-block spawn area unload and save, up to 100 a
  tick, as the official server drops unwatched chunks.

## Commands

The built-in commands follow the official server's handler line for line (prefixes, messages,
quirks): `help`/`?`, `list`, `stop`, `save-all`, `save-off`, `save-on`, `op`, `deop`, `ban`,
`pardon`, `ban-ip`, `pardon-ip`, `kick`, `tp`, `give`, `time`, `say`, `tell`, `whitelist`, and for
players `/me`, `/kill`, `/tell`. They run from the dedicated host's console (standard input; a
dedicated host also writes `server.log`), from players' chat, and from the LAN host's own chat,
which also reaches every guest. Lists live in `ops.txt`, `white-list.txt`, `banned-players.txt`
and `banned-ips.txt`; `whitelist on|off` writes `white-list` back to `server.properties`.

- **Owners.** Every command has an owner: `minecraft` (built in), `plugin:<id>` or `mod:<id>`.
  Mod commands are found from bytecode: the words the mods' chat handlers (from the local
  player's chat method) compare the line with; the owner id is the class that holds them. An
  unqualified name goes to the owner `[command_owners]` pins, else a mod, else a plugin, else the
  built-in; a name nobody declares goes to the mods' chat handlers when a mod reads chat.
  `/<owner>:<name>` always reaches that owner (`/minecraft:tp`). Collisions are logged at the
  first command; `/help <cmd>` names who answers it.
- **Who runs it.** A guest's mod command runs through the mods' own chat chain with the player
  context on that guest; the chat lines it prints go to that guest.
- **Permissions.** Single player and the LAN host's own player run everything; LAN guests run op,
  mod and plugin commands only with `commands.guest_commands`; a dedicated host uses `ops.txt`.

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
- The side split is a static rule: a mod whose tick hook mixes player effects with world work
  runs once (player effects for the host's player only), and one whose player work hides behind a
  game class runs once too; `side_split.once` can only narrow it.
- When the LAN host's own player changes dimension the session ends for the guests (the other
  dimensions are saved first).
- Sounds a mod plays on the host stay there; explosions reach guests as block changes only.
- No RCON, console history or tab completion; no flight kick (`allow-flight`).
