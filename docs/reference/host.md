# Hosting a client world (`hosting` adapter)

Beta single player runs the world inside the client, so mods written only for single player carry
all their logic there. The `hosting` adapter serves that world to other lazuria-loader clients: the
host's world is the authority, guests are thin and untrusted. It is off by default; with every
setting below at its default the adapter registers nothing and the game is unchanged.

Settings come from two files in the game directory, one rule each, then from
`config/lazuria-loader.properties`; a system property `lazuria.<key>` overrides any of them.

- **`server.properties`** (dedicated host only) keeps every vanilla Beta key and is read as the
  official server reads it: a missing file or key gets the official default written back.
  `server-ip`, `server-port`, `level-name`, `level-seed` (a number, else the text's hash, empty is
  random), `max-players`, `view-distance` (3 to 15 here), `white-list`, `pvp`, `spawn-monsters`,
  `spawn-animals`, `allow-nether`, `online-mode` and `allow-flight` are read.
- **`lazuria.toml`** holds the new keys, in `playtest.toml`'s TOML subset (strings, integers,
  booleans, arrays, `[table]` headers). An unknown key fails with its line and the nearest name. A
  LAN host may set the vanilla settings here too (`[host] port`, `view_distance`, ...); a dedicated
  host whose `lazuria.toml` sets one refuses to start and names both lines.

| `lazuria.toml` key (loader key) | Default | Meaning |
| --- | --- | --- |
| `host.mode` (`host.mode`) | `"off"` | `lan`: serve the single-player world this client opens. `dedicated`: the same, in a headless client started by `Launch host` |
| `host.network_from_properties` | `false` | The dedicated [LazuriaServer friends profile](native-plugins.md) uses automatic binding when `lazuria-network` is omitted or set to `auto`. Empty `server-ip` selects a single active Tailscale or Hamachi IPv4, otherwise loopback. Use `server-ip` to pin one detected address. Explicit `local`, `vpn` and `tls` modes remain available. Requires player authentication. Omit `player_tls` in this profile. |
| `host.protect_machine_contents` | `false` | On a dedicated host, refuse guest harvest of known lossy nonempty inventories. Other removal paths still require care. |
| `host.player_auth`, `host.open_registration`, `host.player_tls` | `false` | Dedicated [player accounts and optional TLS](player-auth.md). The private test ZIP enables the first two. |
| `host.allow_vanilla` (`host.allow-vanilla`) | `false` | dedicated only. Set `"auto"` to allow stock protocol 14 clients only with standard IDs and no content mods. Explicit `true` rejects incompatible hosts at startup and `false` always requires the Loader. See [profiles and plugins](server-plan.md). |
| `host.join` | `false` | this client may join a host (asks for the host side channel at login) |
| `host.join_tls` (`host.join-tls`) | `"auto"` | [Guest TLS](player-auth.md) for the game and plan query. Use `"required"` for all addresses or `"legacy"` for a trusted plaintext profile. |
| `host.discover` | `false` | listen for LAN announcements; logs each host and fills the multiplayer address field |
| `host.broadcast`, `host.motd` | `true`, `"A lazuria-loader world"` | LAN announcement, `[MOTD]motd[/MOTD][AD]port[/AD]` to UDP 4445 of 224.0.2.60, the LAN broadcast address and this machine, every 1.5 s |
| `host.packet` | `209` | packet id of the host side channel; must be free on every peer |
| `host.chunks_per_move` (`host.chunks-per-move`) | `1` | chunks' data sent to a guest on each of its moves (the official server sends one) |
| `host.name` | `"Host"` | dedicated host: the client player's name |
| `host.unload_chunks` | `true` | unload chunks single player would keep frozen (below) |
| `host.load_any_chunk` (`host.load-any-chunk`) | `false` | a dedicated host loads any chunk the game asks for, as single player, where it answers a chunk no guest holds with the empty chunk (rule `chunks.residency`); for a world-building run ([world kit](worldkit.md)), whose terrain decoration reads chunks around the one it decorates |
| `host.stats_every` | `1200` | ticks between load lines in the log; `0` for none. `tick` and `longest` are mean and maximum tick-thread CPU time. `cpu-p95` and `cpu-p99` use up to the last 4096 measured ticks of the window |
| `host.autosave_every` | `40` | ticks from one save to the next, whatever interval a mod writes into the world: what a player loses at most when the host is killed. Each save writes the players, the world's data and the chunks about the players together; the other changed chunks follow one by one in between |
| `host.spawn_protection` (`host.spawn-protection`) | `16` | dedicated host: spawn protection radius in blocks (below); `0` for none. Beta's `server.properties` has no key for it, so a dedicated host refuses `spawn-protection` there. A LAN host ignores it |
| `ids.extend`, `ids.extend_packet`, `ids.remap` | | wide block ids, below |
| `commands.guest_commands` (`commands.guests`) | `false` | LAN: guests may run op commands, mod commands and plugin commands |
| `commands.singleplayer` | `false` | the built-in commands in a single-player world that is not hosted |
| `host.show_riders` (`host.show-riders`) | `false` | other guests see who rides what (a player in a minecart, a mob on a mob). The official Beta server never tells them, so it is off, as there |
| `host.mirror_fields` (`host.mirror-fields`) | `true` | block entities' changing plain fields reach guests (below) |
| `host.whitelist_live` (`host.whitelist-live`) | `off` | `whitelist on` and `off` apply at once; the official server writes the setting and applies it at its next start |
| `host.mirror_skip` (`host.mirror-skip`) | `[]` | block entity classes (a name, or a prefix ending in `*`) whose fields are not mirrored |
| `host.guest_channels` (`host.guest-channels`) | `[]` | 1.2.5 mods' channels, and the class names of Beta mods' own packets, whose messages from a guest reach the mod's own code (below, "Custom payloads" in the [host contract](host-contract.md#custom-payloads)). The host runs mods' client builds, whose readers do what their server says; open a channel only for a mod whose one build answers a server and its clients, and only among guests you trust. The log names each channel that is left |
| `side_split.once` | `[]` | mod classes whose per-tick hook runs once, for the host's own player only |
| `side_split.replay` | `true` | a tick hook that mixes the local player's effects with world work is replayed for each guest with the world muted (below) |
| `rcon.enabled`, `rcon.port`, `rcon.password` | `false`, `25575`, `""` | dedicated host: the remote console (below); it does not start without a password |
| `host.online_mode`, `host.allow_flight` | `false`, `false` | LAN host only (a dedicated host reads `online-mode` and `allow-flight` from `server.properties`) |
| `[command_owners]` `<cmd> = "minecraft" \| "mod:<id>" \| "plugin:<id>"` | | pins the owner an unqualified command goes to |
| `[mods.prefer]` `<mod> = "classic" \| "stationapi" \| "fabric" \| "1.2.5"` | none: the copy the saved worlds hold, else the launch is refused | the copy that runs of a mod installed in several ecosystems; read by the resolver at launch. A guest needs none: it runs its host's copies (resolver/README.md, "The same mod") |
| `[recipes]` `first = ["<mod>", ...]` | ecosystem order | the mods whose recipe wins a clash with another ecosystem's: Fabric ids and mod classes (resolver/README.md, "Recipes") |

Proof hooks (`host.script`, `host.trace`, `host.trace-box`, `host.trace-every`, `host.ids`) and the render probe
(`host.render-probe=on`: a tesselator begun while drawing logs both callers, the first four times)
are system properties only.

## What a guest sees, and how

The wire formats, the rules each part follows and the guard that proves each are in the
[host contract](host-contract.md).

- **Login.** A guest asks for the host side channel in the login seed (`LoginFeatures`); a client
  that did not ask is refused by default. In the optional stock profile the connection instead
  uses the original packet set and skips the id tables. When the host keeps wide block ids
  (`ids.extend=on`), the guest must have asked for them too. The host's first side-channel packet
  carries its id tables (blocks, items, entities, block entities by class) and, when several mod
  ecosystems share the game, the resolver plan's lines and fingerprint (resolver/README.md); a guest whose
  tables or plan differ leaves, naming the first differences.
- **World.** Chunks, block changes (one block, a list under ten, else the changed box), wide ids
  before each, block entities as their own save data whenever it changes (behind the chunk data in
  the send queue), time, weather, world events, block events. A chunk is announced as it enters a
  guest's square; its data follows on a later tick, nearest first, once the announcement has left
  the send queue and while fewer than four packets wait in the chunk data queue, as the original
  server paces it. Sent together, the data could overtake its announcement and the guest would
  keep an empty chunk.
- **A guest's world is the host's.** On a joined client a block changes only from the host's
  packets, during the local player's own mining and use (the original client's prediction, undone 80
  ticks later unless the host confirms it, as the original undoes it) and during a block event the
  host sent (pistons move their blocks on every client). Every other change the client's own code
  makes is refused: single-player mods' block entities, neighbour updates and tick hooks run on the
  guest's copy too and would fight the host's world (a lamp unlit here and lit on the host, a machine
  state recomputed from neighbours). The guest logs how many it refused, once a minute. Items the
  guest's own code drops are removed the same way. An entity the guest's own code spawns is refused
  too: the host runs the same code and sends what it spawned, and a single-player mod's code spawns
  on any world (a doll's soldier at a use, a thrown egg's slime at its landing). Only entities the
  host's packets force in, and players, join the guest's world.
- **Block entity state.** Besides its save data, a block entity's plain fields (primitives and
  strings, not static or final) are compared every 10 ticks within 80 blocks of a guest, and those
  that changed on the host go to the guest, which redraws the block when a flag changed. Each block
  entity has its own tick of the ten, at most 200 ordinary ones are compared in a tick, and a crowded phase with mod blocks or the 1.2.5 bridge resumes at the first one left out on its next turn. The last values are
  kept as raw bits updated in place, so a steady world allocates nothing for it. A change that flips a
  state (a flag, or a number leaving or reaching zero) goes out on its tick with the save data, and
  that block entity is then compared every tick for 100 ticks, as is the block entity of a menu a
  guest has open. A guest whose block
  entity at a place is of another kind than the host's save data names (one its own code built while
  it showed another block there) replaces it with the host's. A single
  block a mod asks to redraw (it does so when a block entity's state changed and its block did not,
  a machine lit while running) is redrawn on guests too, after its new state.
- **Time.** The world time goes out every 20 ticks, as the official server sends it, and within 5
  ticks of a jump (a command, a mod or a night slept set it).
- **Sounds.** The host's positional sounds (a machine's loop, a block's click, an explosion) go to
  guests within the distance the sound engine hears them at, except those each client plays itself:
  during a guest's action (its client predicted it), during a block event, and in the random display
  ticks around the host's own player.
- **Movement.** A guest's moves are checked as the original server checks them, including its
  flying kick: with `allow-flight=false`, the 81st move in a row that leaves the player with only
  air in its box (grown by 0.0625, reaching 0.55 lower) kicks it ("Flying is not enabled on this
  server"); as on the official server, a long fall counts too. A mod's solid entity (a flying
  ship's deck) holds a guest up as a block does. Flight rings and jetpacks need
  `allow-flight=true`. Once the host
  places a guest (login, respawn, a correction, `tp`), its moves are ignored until its client echoes
  that place; at login and respawn the place goes out once the guest's own chunk has. A knockback
  reaches the guest once and is then spent, as the original server's player loses it to friction.
- **Entities.** The original tracker's ranges and intervals; base-game entities by the original
  spawn packets, any other registered entity by its save data on the side channel; then what the
  original tracker sends each update: a relative move and look (a teleport when a move leaves a
  byte or every 400 ticks), velocity for the kinds that carry it, synced data, riders, equipment,
  entity events. A guest builds other players with its own player class, so mods that cast any
  player to it keep working; they tick as the original client's network player does (the arm
  swing runs its 8 ticks and ends).
- **Spawn protection** (dedicated host): as the official server, a guest that is not an operator
  can't start digging or use a block (which includes placing against it) when the larger of its
  x and z distances from the spawn is at most `host.spawn_protection` (16, the official server's
  fixed radius). The guest gets the block back. The Nether is not protected, as on the official
  server. A bucket can't fill or empty there in any dimension, because the official server checks
  it against the spawn's coordinates in every world. Operators are exempt. A LAN host never
  protects its spawn.
- **Actions.** Each guest action runs the game's own single-player code (a survival interaction
  manager per guest) with the game's player context (`Minecraft.player`) pointed at that guest:
  mining (timed as the original server times it), using blocks and items, attacking, interacting,
  dropping. Range is checked first.
- **Menus.** Vanilla menus as the original server opens them. A menu a mod opens during a guest's
  action is kept off the host's screen, mirrored to the guest, and its window id sent on the side
  channel with what the action used (a block, the held item, an entity); a guest whose client did
  not open it (a mod that opens menus only outside network worlds) replays that action as in single
  player, and the mod's `instanceof` test of the network world answers no during it: each mod class
  (jar-mod, ModLoader, Forge 1.2.5 or Fabric) naming that class as it loads, in runtime names, gets
  the test. A guest declares which menu class it has open; clicks in a menu the host does not have
  open are refused and the guest resynchronised. While a guest has a menu open on a block, that
  block entity is sent every tick it changes, so a mod screen's progress moves as in single player.
- **Player ticks (side split).** A guest's own tick runs with the player context on that guest.
  A loader's in-game tick hook (`BaseMod.OnTickInGame`) runs once for the host's own player, then
  once per guest when the mod's tick code, followed through the mod's own calls, reads the local
  player, uses the world and the open screen at most to check they are there, and calls no LWJGL;
  the decision is logged per mod. A hook that runs once still runs its player-only calls for each
  guest: the calls it makes straight from its body, before any branch, to its own methods that the
  same rule finds player-only, that return nothing and take only the mod and the hook's
  `Minecraft` (logged as "runs once; per player: ..."). During a guest's pass, mod calls to `Keyboard.isKeyDown` and
  `Mouse.isButtonDown` answer "no": input stays on each player's own client.
- **Replay with the world muted** (`side_split.replay`). A hook that runs once, has no player-only
  calls to split out, reads the local player and uses the world (a fall out of a dimension, air on
  another planet, items given on arrival, all in one method with world work) runs once as always,
  then once per guest with the player context on that guest in a sandbox: the host's worlds keep
  nothing the replay writes (blocks, block entities, scheduled ticks, block events, spawns, removals,
  particles), except a spawn of the player's own entity (one that holds that player, rides it or
  carries it: a parachute, a mount) and the world work of a travel once the player left its world
  (the portal a teleporter builds); the world's random numbers are the guest's own; its sounds go to
  that guest only; the mod's own fields (instance fields, static fields of the mod's class and of
  its other classes the hook writes) are that guest's, kept from its last replay, and the host's are
  put back afterwards, so a flag or a timer the hook keeps for "the local player" is per player;
  what the replay does to the player and to the entities around it stays, except an inventory
  change in a replay whose world work was discarded, which is undone (fail closed: no item made or
  lost). A host that draws keeps its frame: colour and depth writes are off during a replay. A hook
  whose code writes instance fields of the mod's other classes that are not entities (its own
  simulation: villages, networks) is not replayed, since the replay would advance that state twice;
  the loader APIs mods use (ModLoader, ModLoaderMP, the player and dimension APIs) do not count. The
  log names each decision and the first such write. Stop following calls at the loader core.
  Sending a key through its event bus can reach the loader's own startup flags
  (`HookSurveyTests.testAnEventDispatchIsNotAnotherModsSimulation`).
  A replay that throws turns that mod's replay off and is logged. The player class's own
  living update (where mods' player bases keep a player's effects) runs for each guest the same way,
  with each replayed mod's fields set to that guest's and the client's place, motion and falls put
  back afterwards.
- **Per-mod patches** (`src/mods/patches/<mod>`). When a mod's hook mixes its player part into one
  method with world work and the replay cannot take it, a patch runs that part again for each guest. A guest's own tick fires
  `hosting.guest-tick` (the guest's player, the game) with the player context on that guest; a patch
  listens there. Each patch names the classes of the mod version it targets by SHA-256 and stays off
  for any other bytes (`mod-patch.version` in the report); a patch that throws is turned off and
  reported. A patch may also fix a mod version's own class when it shares the game with other
  ecosystems (RedPower 1.2.5's item number search, `src/mods/patches/redpower`; Mango Tweaks'
  crafting grid read, `src/mods/patches/mangotweaks`): it names the archive by its SHA-256,
  changes only the method it names, logs that it did, and leaves any other bytes and a
  single-ecosystem launch as they are. The core and the adapters name no mod.
  TF2's teleporter counts contacts and the return lock per traveller in that world. A respawn starts with no contacts even when it reuses the id (`testARespawnDoesNotInheritPadContacts`). Eleven display ticks without a contact rearm that traveller alone (`testTwoTravellersWaitAndRearmApart`).
  BuildCraft 3.1.5 chooses the player's blueprint index when an import starts. Clearing the input and finishing it later cannot switch the destination to a bystander (`testBlueprintGoesToTheDepositorAfterTheyLeave`). Only replace an index lookup taking one player reference and returning an object. A second version may need another argument that the deposit cannot supply (`testAnIndexWithAnotherArgumentIsLeftAlone`).
  MineColony's bank shows a guest what it gives: the host's word for those places goes to the store itself, and the save data leaves it (`testAGuestSeesWhatTheBankGives`; `guests125 --play=bank`).
  Classic BuildCraft's auto workbench and MineFactory's crafter have one grid for all who have them open. Each menu worked on a copy and wrote it back as it closed, so two players doubled its stacks (`testTwoMenusWorkOnOneMachinesStacks`; `guests125 --play=tables`).
  Wireless Redstone clockers switch in their block entity tick, on a host and in a player's own world; in a guest's game only the host's word switches them. A separate worker could race a removal or lose every clock to one list change. Five 10 ms samples now share one game tick, so the clock slows with the game (`testClockerRunsOnGameTicksWithoutStartingItsWorker`). A frequency button can run the update again. Each running clock pulses at most once in that tick, even after a long session (`testAButtonDoesNotPulseTheSameClockTwice`).
  Poison, personal item counters, plate launches and favourite recipes belong to one player body.
  Respawn reuses its network id. A note under that id could pass to the next life and then vanish
  when the old body is collected (`testRespawnDoesNotShareTheOldBodysNotes`).
  The Aether's poison duration and world follow the player struck by a dart or needle. The next replay and a cure use that player's effect even though the hit came during the world's tick (`testPoisonAndCureFollowTheTargetBetweenTicks`).
  More Creeps keeps the sky gem's remaining use and lift and the guinea pig radio's next order per player. Two stacks of the same kind in one player's hands still share the item's notes (`testGemsAndRadiosStartFreshForEachGuest`).
  Classic IC2's meter samples and mining laser mode belong to the user. A change of mode on one client still needs the corresponding key on the host (`testInterleavedMeterReadingsKeepTheirOwnMachineAndTime`).
  Classic Equivalent Exchange repairs dark matter armour during the equipment check that runs for each guest. Its tools, rings, controls and charge timers keep separate notes for each player. Keyboard and mouse input stays on the client (`testEquipmentPassIncludesRepairAndLeavesInputAlone`).
  A pedestal watch spares the player that activated it. A redstone pulse has no player to spare (`PedestalTests.testWatchExcludesActivatorOrNobody`).
  A wireless remote starts on the button's game thread and ends twenty game ticks later in the same world on the same frequency, even if the user closes the screen or retunes (`testTwoPulsesEndInTheWorldAndOnTheFrequencyThatStartedThem`).
  For a classic pack's weapons the stack carries the reload, lit fuse or thrown flail during play. The returning flail uses its own stack even when another guest is acting (`testWeaponsReloadOnTheirOwnStack`).
  A clay disruptor's cooldown belongs to the user. The hook with a screen effect runs per player, the earlier countdown runs once for all active timers (`testOneWorldHookCountsDownEachDisruptorOnce`).
  A stalker freezes or wakes the player it picked in its own world. The view effect and its countdown stay with that victim through the next guest tick (`testFreezeAndSleepFollowTheChosenVictim`).
  A pedestal's arrows take the same activator as its watch before entering the world. Their coordinate constructor would otherwise credit the local player (`testPedestalSuppliesItsOwnShooterBeforeSpawn`).
  Forestry 1.4.8.6 checks backpacks in resupply mode on each guest's tick. Its normal in-game hook checks only the local inventory (`testResupplyGetsOneTurnWithEachGuestsView`).
  Classic Equivalent Exchange projectiles and the later water essence exclude the firing player from their collision or fire burst, even when a bystander is closer (`testEssenceSpareDoesNotFollowTheNearestPlayer`).
  Nether Storage may skip repeated chunk saves in one tick. A dirty inventory or changed stack count must save again,
  as another guest or a machine in a solo world may have changed a second label since the first save
  (`testTwoInventoryEditsInOneTickOutliveTheNextChunkSave`). A world without a save directory must neither load nor
  write labels in the working directory (`testJoinedLabelsHaveNoLocalFile`).
  With the Single Player Commands player class, each command helper has its own waypoint table. World settings
  and waypoint files, including the two files used during a rename, follow the helper's player through
  `players.own-mod-files`. Global defaults stay shared (`testAnotherLoginLeavesTheFirstWaypointAlone`).
  What a guest keeps with its keep-items is in the guest's own file from its death on, and back in its inventory once,
  as it lives again: it may leave dead, or the host stop, in between (`players.kept-things`, `KeptBag`).
  With the payload channel active, Aether's Gain Lore key sends an empty `LazuriaLore` message. The host
  invokes its registered binding in the guest's turn so the guest's dimension chooses the book. A key sent
  successfully gives no local copy (`testALoreKeyUsesTheDimensionAtDelivery`). A mod handling
  a guest message sees the guest's current mod screen or no screen. An open screen on the LAN
  owner's client must not block another player's keys (`testAGuestKeyIgnoresTheOwnersScreen`).
  With that channel active, Portal Gun sends one control per swap, reset or two-button shot (`LazuriaPortal`).
  The host runs only the input part of the mod's tick, checking the guest's held gun and mode. Its own
  mouse and key history stay untouched (`testSwapAndShotAreOnePressAndNoSecondWorldTick`).
  A faith plate remembers the launched player. Once a guest has ticked, neither launch nor landing may rewrite the host's movement keys on that guest's behalf (`testGuestPlateCannotLockOrRestoreTheHostsKeys`).
  Crafting Table II remembers favourite recipes across table opens by the menu's player. A single craft or a batch by another guest cannot reorder them (`testRecipeHistoryFollowsThePlayerAcrossTableOpens`).
- **Dimensions.** One world per dimension, as the official server keeps them. A guest's portal or
  a mod's own dimension travel (both of which switch the whole single-player game to a new world)
  moves only that guest's player into the host's world of that dimension; the host ticks the other
  dimensions with the player context on a guest who is there, and drops a world nobody has been in
  for 30 s. When the LAN host's own player travels, the game moves to the host's world of that
  dimension (or to the one it built, which the host then keeps) and the world it left stays loaded
  and ticked for the guests in it; the home world is never dropped. A world with nobody in it is not
  ticked: single player drops the world its player leaves. Guests touch the blocks they stand in, as the official server's moves do (portals, webs,
  cactus, mods' blocks). `allow-nether=false` keeps guests out of the Nether.
- **Beds.** A guest's sleep and wake reach it and its watchers; the night passes when every player
  sleeps; a guest respawns in the home dimension at its own bed when the bed is still there.
- **Deaths.** A guest's death runs the player class's death code (mods' player bases) on the host,
  in that guest's player context, then leaves the official server's dead player. The guest's own
  client runs the same code for its own player on the tick the host's health kills it, as single
  player runs it at the killing hit, so a mod's part for "the local player's" screen (the Moon mod puts
  the moon back in the sky) happens where that player looks. The client keeps the inventory, place,
  motion and shape the host owns; items its death code drops are its own and leave its world.
- **Storage.** The world saves in the single-player format; guests' players go to
  `players/<name>.dat` with the world, as an original server keeps them. A guest's network world
  gets single-player storage of its own (`saves/lazuria-guest-<seed>`) for mods that keep per-world
  files.
- **Chunks** (`host.unload_chunks`, on by default). Single player never unloads a chunk in a
  session, and it random-ticks only chunks near a player. A chunk is unloaded (and saved, up to 100
  a tick) only when keeping it would change nothing single player could show: outside every
  player's view (the host's own player keeps its render distance) and, in the home world, outside
  the 128-block spawn area, holding no block entity, no entity and no scheduled tick. Single
  player's chunk cache loads any chunk asked for (the official server's answers an unloaded one with
  an empty chunk), so the world's cleanup of a block entity in an unloaded chunk would reload the
  chunk and delete the block entity it had just loaded; the host sweeps those first.

## Console and RCON

A dedicated host's console reads standard input. On a terminal it gets a `> ` prompt with line
editing, history (up and down) and tab completion (command names, then online players' names); log
lines print above the prompt. From a pipe or a panel it reads plain lines, as the official server
does.

The remote console is off by default (Beta has none). With `[rcon] enabled = true` and a
`password` in `lazuria.toml`, a dedicated host listens on `server-ip` at `rcon.port` (25575) for the
RCON protocol later servers use: type 3 logs in, type 2 runs a console command, and the reply is
every line the command logged or answered. Without a password it logs that RCON stays off.

A dedicated host may instead use [server-local accounts](player-auth.md) with `online-mode=false`.
In that profile, a network connection reaches the world only after registration or a successful
password check. Use the TLS listener for untrusted networks.

`online-mode=true` checks each name at `minecraft.net/game/checkserver.jsp`, as the official server
does (the handshake answers a random key; an outdated client is refused before any check; a check that
does not answer `YES` refuses the player with "Failed to verify username!", and a check that fails
adds its error, as in "Failed to verify username! [internal error java.lang.NullPointerException]").
That service no longer answers, so with online mode on every login fails; the host says so at start. A LAN host is offline unless `host.online_mode` is set.

## Who is online

Tab held shows who is online, in whatever world each is, and how many places the host has: on a guest's client with this
loader and on a LAN host's own. Where a pack has BetaTweaks, its "List Players" key counts.

## Commands

The built-in commands follow the official server's handler line for line (prefixes, messages,
quirks): `help`/`?`, `list`, `stop`, `save-all`, `save-off`, `save-on`, `op`, `deop`, `ban`,
`pardon`, `ban-ip`, `pardon-ip`, `kick`, `tp`, `give`, `time`, `say`, `tell`, `whitelist`, and for
players `/me`, `/kill`, `/tell`. They run from the dedicated host's console (standard input; a
dedicated host also writes `server.log`), from players' chat, and from the LAN host's own chat,
which also reaches every guest. Lists live in `ops.txt`, `white-list.txt`, `banned-players.txt`
and `banned-ips.txt`; `whitelist on|off` writes `white-list` back to `server.properties`, and as on the
official server the white list starts or stops being enforced at the next start (`host.whitelist_live`
applies it at once).

- **Owners.** Every command has an owner: `minecraft` (built in), `plugin:<id>` or `mod:<id>`.
  Mod commands are found from bytecode: the words the mods' chat handlers (from the local
  player's chat method) compare the line with; the owner id is the class that holds them. An
  unqualified name goes to the owner `[command_owners]` pins, else a mod, else a plugin, else the
  built-in; a name nobody declares goes to the mods' chat handlers when a mod reads chat. A guest's
  unqualified name goes to the pin, else a plugin, else the built-in, else a mod: a client on a
  server expects the official server's commands (a cheat menu's `/give <player> <id> <count>`).
  `/<owner>:<name>` always reaches that owner (`/minecraft:tp`). Collisions are logged at the
  first command; `/help <cmd>` names who answers it.
- **Who runs it.** A guest's mod command runs through the mods' own chat chain with the player
  context on that guest; the chat lines it prints go to that guest.
- **Permissions.** Single player and the LAN host's own player run everything; LAN guests run op,
  mod and plugin commands only with `commands.guest_commands`; a dedicated host uses `ops.txt`.

Dedicated [plugins](server-plan.md) can also register commands. Each named permission defaults to
operators. A personal override in `permissions.properties` comes first, followed by the optional
[role provider](native-plugins.md) and a wildcard player entry in the file.
A command without a node can be public or check its own subcommands. Console commands have administrative access.

In the managed host started by `server.jar`, `restart` from the console saves and starts another
game process. The guest must reconnect after Done. `java -jar server.jar --recover-once` also
allows one retry after an abnormal exit. This uses the last saved state.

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
sends a guest (`K GUEST CHUNK_X CHUNK_Z TIMES tick N`); `TIMES` above 1 is a chunk sent again. Only a trace keeps this history, so a long trip on a normal host leaves no count per chunk.
`host.ids` names a file the host writes its id tables to as it starts, as its guests get them: how
a test finds the number StationAPI gave a block.

## Mixed-mod acceptance

`java src/playtest/probes/accept/MixedHostAcceptance.java` (after `Build.java check`, about two minutes) runs a
dedicated host and two windowless guests, each with a Fabric mod, a ModLoader and ModLoaderMP mod and a
Forge 1.0.7 jar-mod built from the fixtures in `src/playtest/probes/accept`. A guest places the three mods'
blocks, fills a mod's box through its screen, uses a Forge item and picks a broken block's drop up; the
second guest joins afterwards, gets that state as chunk data and empties the box. It passes when each
guest's own trace shows the host's blocks, block entity save data and its own inventory, and the host's
log shows the mod's world-only tick hook ran once a world tick with both guests on. Its inputs are the
player's own: `LAZURIA_JAVA8` (a Java 8 home), `LAZURIA_HEADLESS_LWJGL` (a null-GL LWJGL class path) and
`LAZURIA_JARMODS` (a folder holding ModLoader B1.7.3, ModLoaderMp 1.7.3 Unofficial v2 and Forge 1.0.7, found
by SHA-256). Each run is in `target/loader/accept/run`.

`java src/playtest/probes/accept/StationHostAcceptance.java` runs the same scene with StationAPI and Stone Walls in
place of the Fabric mod, on the host and both guests, in the JVM that runs it (Java 17 or later; the host gets
1.5 GB, each guest 1 GB). The host writes its id tables (`host.ids`), and the scene gives Stone Walls' item by
the number StationAPI gave it. A guest places two walls, the box and the charger, uses the box and the wrench
and breaks one wall with a pickaxe; each guest must see the other wall, the box and the charger. Besides the
classic inputs it takes StationAPI's folder (`LAZURIA_STATIONAPI`, as the StationAPI audit) and completes the
null-GL LWJGL with the real LWJGL's missing GL calls as no-ops; each run is in
`target/loader/accept/station-run`.

## Known limits

- The dedicated host is a client with no window: it needs a null-GL LWJGL on the class path, ahead
  of the real LWJGL. `java build/Build.java check` builds it from Lazuria's stand-ins
  (`src/tools/nullgl`) and the pinned LWJGL: put `target/loader/dist/lazuria-loader-nullgl-0.1.0.jar`
  then `local/loader-deps/lwjgl-2.9.3.jar` first on the host's class path. The host starts no
  sound, whatever its `options.txt` says. A mod that replaces or patches LWJGL's
  `Display` cannot run on it: the pack leaves it out of the host and a player's windowed client keeps it
  (docs/resolver/start.md, "Mods that need a window").
- The side split is a static rule: player effects a hook makes inline, among its world work, or
  behind a branch or a game class, reach guests through the replay; a hook that also advances its
  mod's own simulation is not replayed, and its player effects stay the host's player's unless a
  per-mod patch covers them. `side_split.once` can only narrow it.
- Some mods lose what a machine holds as it is dug out, in single player too: the beekeeper's comb
  presser and incubator, JB's dynamo, BuildCraft 1.2.5's blueprint library and assembly table and Railcraft's tank and
  sheep detectors; Advanced Machines' three machines drop their first stack alone. The optional guest harvest guard covers these ten known inventory types.
- A replay mutes the host's worlds, not the mod's own files and collections: a hook that saves its
  per-world data to a file or fills a shared map during a replay does so for that guest.
- A dedicated host draws no world (its renderers would run on the null GL for every guest in view);
  the rest of each frame runs, since ModLoader calls its mods from there.
- Sounds played through the entity variant of `World.playSound` (steps, mob calls) stay where they
  are played: each client plays its own copy's.
