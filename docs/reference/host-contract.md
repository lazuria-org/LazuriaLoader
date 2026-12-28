# Host contract

What the lazuria-loader host decides, what a guest may predict, and every byte and rule the host adds
to the Beta 1.7.3 protocol. Read it before you fix or extend the host or the guest side, and cite its
rule ids in every host fix commit ([Citing a rule](#citing-a-rule-in-a-fix)).

The host is the `hosting` adapter in `src/multiplayer` plus wide ids in `src/mods/wideids`.
[host.md](host.md) is the user guide (settings, commands, console). Where the two disagree, the code
and this contract win, and host.md is the bug.

## Authority

The host's world is the only world. A guest's client is a thin, untrusted view that predicts a few
things for responsiveness and gives way when the host answers.

| Area | The host decides | A guest may predict | A prediction ends when |
| --- | --- | --- | --- |
| Blocks | every block and its metadata | its own player's mining and use, and the blocks a block event moves (pistons) | the host's block packet arrives, or the original client's own reset 80 ticks later |
| Block entities | save data and plain fields | nothing; the guest's own block entity code still runs but its block changes are refused | the next save data or fields message |
| Items on the ground | every item entity | nothing; items the guest's own code drops are removed each tick | at once |
| Entities | spawn, position, motion, synced data, removal | interpolation between the host's updates; an entity its own code spawns is refused | each tracker update |
| Its own player | health, inventory, menus, placement | movement, within the original server's checks | a placement (login, respawn, correction, teleport) the guest must echo |
| Menus | contents and every click's result | the click's result | the host refuses the click and resends the menu |
| Sounds | positional sounds of world code that does not run on guests | sounds of its own actions, block events and random display ticks | not applicable |
| Mods that need a window | nothing: the host leaves them out (it has no window) | everything they do; they register no block, item, entity, recipe or packet (docs/resolver/start.md, "Mods that need a window") | not applicable |
| Mod state | mod fields, per guest during a replay | nothing | not applicable |

A guest's own code (single-player mods' block entities, neighbour updates, tick hooks) runs on its
copy too. Every block change it makes outside a prediction is refused (rule `guest.world-owned`).

## Channels

| Channel | Direction | Carries | Negotiated by |
| --- | --- | --- | --- |
| Vanilla packets, unchanged | both | everything the original server sends, in its order | nothing; always on |
| Login seed | guest to host | the features a guest asks for | itself ([Login negotiation](#login-negotiation)) |
| Packet 208 (`ids.extend.packet`) | host to guest | wide block ids | the `wide-ids` feature bit |
| Packet 209 (`host.packet`) | both | the host's sync messages | the `host-sync` feature bit |
| UDP 4445, group 224.0.2.60 | host to LAN | the LAN announcement | `host.broadcast`, `host.discover` |
| RCON, TCP 25575 | console client to dedicated host | console commands | `rcon.enabled` and a password |

No extension byte reaches a connection that did not ask for it. Packet ids 208 and 209 must be free
on every peer; a taken id fails at start (`wide-ids.packet-id`).

### The side frame

Packets 208 and 209 carry one frame each: an `int` length, then that many bytes of a deflated payload
whose first byte is the message kind. A length below 0 or above 2,097,152 ends the connection, as the
stream's own errors do. A payload is written whole into memory, then deflated in one pass at the fastest
level, and read back through a buffer: written field by field into the deflater, a chunk's wide ids cost
the sending thread one deflate call per field (29 ms for a chunk full of them, 2.4 ms now). Format: [side-frame.format](../../src/multiplayer/formats/side-frame.format). Code: `SideFrame` in
`src/core/java/lazuria/core/net`.

### Login negotiation

The original login request has a `long` seed the server ignores. A lazuria-loader client writes
`Lazuria` (`0x4C617A756C69`) into its high 48 bits and one bit per feature into the low 16: bit 0
`wide-ids`, bit 1 `host-sync`, bit 2 `plan-query`. A seed without the prefix asks for nothing. A
login asking for `plan-query` is a launch asking, before its game starts, which copy of each mod in
several ecosystems the host runs: the host answers, before any online check, with `lazuria-plan` and
its plan's `plan conflict mods.same-mod` lines as the disconnect reason, and plays nothing
(docs/resolver/same-mod.md, "The same mod"). Format:
[login-features.format](../../src/multiplayer/formats/login-features.format). Code: `LoginFeatures`.

The host refuses, with a message saying how to join:

- a guest that did not ask for `host-sync`;
- a guest that did not ask for `wide-ids` when the host keeps wide ids;
- an invalid name, a listed name or address, or a full server (the original server's own checks).

### Login order

After a login is accepted the host sends, in this order: the login packet, the spawn point, the wide
ids hello (when negotiated), the id tables hello, the world time and rain; the other players get the
join line; the guest's player joins the world, so the entities in its range spawn on its client and it
spawns on theirs; its square is announced by [chunk pacing](#chunk-pacing); then its place, the time
again and its inventory, as the official server sends them. The login, spawn point, time and rain are
those of the world the player was saved in (the home world when the host has no such world), as the
official server sends its player's world's (`LoginWorld`). A new player stands a player's eye height
above its spawn block and lands, as there. A respawn removes every entity from the guest's client
and unloads its square, then sends the respawn, the place, the time and rain, the new square, the
spawns and the inventory; the player keeps its entity id.

## Extensions

Every extension below is version 1. Each `.format` file in `src/multiplayer/formats` describes one, and
`WireFormatTests` (and `WideIdsTests` for wide ids) writes and reads every message against it in both
directions.

### Wide block ids

| | |
| --- | --- |
| Purpose | Block ids above 255, which the original protocol carries only as their low byte |
| Negotiation | `ids.extend=on` on both peers and the `wide-ids` login bit; the host refuses a guest without it |
| Format | [wide-ids.format](../../src/multiplayer/formats/wide-ids.format): kind 0 hello, kind 1 entries (`x`, `y`, `z`, `id`, `metadata`) |
| Ordering | An entries message goes right before the chunk, block or blocks packet it describes, in that packet's send queue (chunk data waits in the slower queue), so the next chunk, block or blocks packet a guest handles is that packet. A new connection's hello drops entries left from an earlier one |
| On the guest | A block or blocks packet writing a low byte takes the full id of the entry there whose low byte matches (`net.block-id`; a blocks packet's handler writes into the chunk itself, where `WideStorage` asks the same), so the low byte's block never runs its callbacks there. When that packet's handler returns, each entry applies where the world shows its low byte but not its full id, and the entries are gone: they belong to that one packet. An entry kept past it would answer a later packet there, and the low byte of an id such as 1024 is 0, the low byte of a removal. Entries still waiting when the next entries message comes apply then |
| Failure | A change to an id with no block is dropped and logged once per id. A malformed payload throws `wide-ids.payload` and ends the connection |
| Reproduces | The single-player world's block at that place; no frame ever shows the low byte's block |
| Evidence | Pack scenes `wide-ids`, `wide-low-byte-blockless`, `wide-chunks-walk`; `WideIdsTests` |

### ID tables

| | |
| --- | --- |
| Purpose | The original protocol carries only numbers, so a guest with other mods would silently show other blocks |
| Negotiation | The first host side channel message on every connection |
| Format | [host-hello.format](../../src/multiplayer/formats/host-hello.format): kind 0, `version`, then the tables as text |
| Failure | A guest whose blocks, items, entities or block entities differ leaves, naming the first 8 differences. Another version fails closed |

### Block entity save data

| | |
| --- | --- |
| Purpose | Block entities as their own save data, so mods' machines show their stored state |
| Format | [host-block-entity.format](../../src/multiplayer/formats/host-block-entity.format): kind 1, place, NBT |
| Which | Only the block entity its chunk holds at its place. A mod that swaps a machine's block sets its block entity again over the empty one the new block built, and the game leaves that empty one ticking in the world's list (single player too); its save data and fields are never sent, or an open menu would show the machine empty every other round |
| When | With its chunk's data; then whenever its save data changed: on the game's notice, on a block change there, every 10 ticks for every block entity, and every tick for the block entity of a menu a guest has open |
| Ordering | In the chunk data's (delayed) queue, behind the chunk and block changes it belongs to |
| On the guest | Read into the block entity there; with 1.2.5 mods installed a mod's block entity is built anew from it, but the one the guest's open menu shows (`guest.block-entity-rebuilt`). While a block or blocks packet applies, the new block's own empty block entity does not replace one of the same kind (`guest.block-entity-kept`): the original client would leave the old one ticking in the world's list, a ghost that drops and holds its contents. A block entity of another kind than the save data names is replaced. A block that creates its block entity only outside network worlds gets one built from the save data. Empty save data says the place has none any more (`guest.block-entity-gone`) |
| Failure | A save that throws leaves that block entity out of the sync ([mod faults](#mod-faults)) |
| Evidence | Pack scenes `engine-place`, `engine-stroke` |

### Block entity field mirror

| | |
| --- | --- |
| Purpose | State the save data leaves out (a machine's running flag, a counter its renderer reads) |
| Negotiation | `host.mirror_fields` (on by default); `host.mirror_skip` skips classes |
| Format | [host-fields.format](../../src/multiplayer/formats/host-fields.format): kind 6, place, class, then changed fields by index |
| Fields | Plain fields (primitives and strings, not static, not final) of the class and its superclasses below the game's block entity class, each class's fields sorted by name and type, at most 64. Both sides compute the same list |
| When | Each block entity within 80 blocks of a guest is compared on its own tick of 10, at most 200 a tick, against a snapshot kept while a guest has its chunk. A flip (a flag, or a number leaving or reaching zero) goes out on its tick, schedules the save data the same tick, and keeps that block entity compared every tick for 100 ticks. A menu's block entity is compared every tick. Right after each send of a chunk's data and save data, every field the host has changed since the mirror first saw that block entity follows, at its value then (`MovedFields`) |
| Who | A change goes only to a guest that has the chunk's data, never to one with only its announcement |
| Ordering | Delayed queue, before that tick's save data; after the save data when it follows chunk data |
| On the guest | Fields are set on its block entity when the class matches; a changed flag redraws the block. Another class there: the rest of the message is skipped |
| Evidence | Pack scene `engine-stroke`; IC2 `sound-missing` and generator rows (round 6) |
| Known gap | A field the host changed only before the mirror first saw its block entity (no guest had the chunk) is never sent: a running machine's flag set before anyone joined stays the guest's own until it changes again |

### Redraw requests

| | |
| --- | --- |
| Purpose | Mods ask the world to redraw a block after changing a block entity's state or a block's metadata quietly |
| Format | [host-redraw.format](../../src/multiplayer/formats/host-redraw.format): kind 5, place |
| When | A redraw of one or two blocks on the host becomes a block change for guests, and for a block with a block entity, a redraw after its new state. Larger regions are light updates the guest computes |
| Ordering | Delayed queue, after the block entity's save data |
| Evidence | Round 6 IC2 generator screenshot; no scene (gap) |

### Menu numbers

| | |
| --- | --- |
| Purpose | A menu's numbers (progress, stored energy) travel in the original packet as a short; a single-player mod's menu takes an int |
| Format | [host-menu-data.format](../../src/multiplayer/formats/host-menu-data.format): kind 9, window, number's id, value |
| When | In place of the original packet, for a value outside -32768 to 32767 |
| Ordering | The original packet's queue |
| Evidence | `WireFormatTests`; rendered mixed guest (IC2 BatBox, 40000) |

### Stack data

| | |
| --- | --- |
| Purpose | What a stack carries beyond its item, count and damage (a 1.2.5 tag: a bee's genes, a backpack's content), which the original slot and window packets do not hold |
| Format | [host-stack-data.format](../../src/multiplayer/formats/host-stack-data.format): kind 10, window, a list of slot and the stack's save data; window 0 is the player's own menu, window -1 the cursor, window -2 an item on the ground by its entity's number |
| When | Behind each slot, window or item spawn packet with such a stack; a slot whose stack changed only in that data is sent too |
| Not carried | StationAPI's own stack data, which StationAPI's packets carry; the data of an item in another player's hand, which no client shows |
| Ordering | The original packet's queue, right after it |
| Evidence | `WireFormatTests`; `guests125` compares each stack's data at each sample |

### Block states

| | |
| --- | --- |
| Purpose | StationAPI keeps a state per block beside its number and metadata (a pipe's connections, a machine's facing), which the original block packets do not carry |
| Format | [host-states.format](../../src/multiplayer/formats/host-states.format): kind 8, a list of place, block number and the state's place in that block's state list |
| When | Behind each chunk, block or blocks packet whose region holds a state that is not its block's default; the packet itself puts the default back |
| Ordering | The block packet's own queue, right after it |
| Evidence | `WireFormatTests`; rendered mixed guest (RetroStorage, pipes) |

### Positional sounds

| | |
| --- | --- |
| Purpose | Mods play machine loops and clicks only where the world is not multiplayer, so guests heard nothing |
| Format | [host-sound.format](../../src/multiplayer/formats/host-sound.format): kind 4, name, place in eighths of a block, volume, pitch |
| When | To each guest in that world within 16 blocks, or 16 times the volume when louder |
| Not sent | Sounds of a guest's own action, of a block event and of the random display ticks around the host's player: each client plays those itself. Sounds at an entity stay where they play |
| During a replay | A guest's replay sends its sounds to that guest only |
| Evidence | IC2 `sound-missing machineMaceratorLoop` and `generatorGeneratorLoop` gone (round 5); no scene (gap) |

### Custom payloads

| | |
| --- | --- |
| Purpose | 1.2.5 mods (`bridge-1.2.5`) talk over 1.2.5's custom payload packet (250), which Beta's protocol does not have |
| Negotiation | The resolver's agreement: with 1.2.5 mods it names each 1.2.5 archive by its SHA-256 (`plan bridge-1.2.5 <hash>`), so a guest has the same 1.2.5 mod set as its host or leaves (`ids.same-plan`). Without 1.2.5 mods the agreement has no such line and the message is never written; one that arrives anyway ends the connection |
| Format | [host-payload.format](../../src/multiplayer/formats/host-payload.format): kind 7, either way, channel (1 to 16 characters) and data (at most 32767 bytes) |
| Host to guest | A block entity's 1.2.5 description (Forge's `getDescriptionPacket`) when it is a custom payload, right behind each send of its save data, in the delayed queue; and what a mod's block entity or player does at a moment (`hosting.payload-near`: IC2's machine starts or is cut off, a cable burns), at once, to each guest that sees the block |
| Guest to host | What a 1.2.5 mod's client code sends (`NetClientHandler.addToSendQueue`, `ModLoader.sendPacket`) |
| Connections | When a guest logs in, and on the guest when it joins the host's tables, the bridge tells Forge's connection handlers (and on the guest ModLoader's `serverConnect`); when it leaves, `onDisconnect` (and `serverDisconnect`) |
| On the guest | The channel's ModLoader mod (`receiveCustomPacket`), then the Forge handlers registered on its connection |
| On the host | The Forge handlers registered on that guest's connection, as that guest's action; a handler that throws fails only that payload ([mod faults](#mod-faults)) |
| Code | `Payloads` (host and guest), `api/Channels` in the 1.2.5 bridge (docs/reference/bridge-125.md) |
| Evidence | `MixedHostAcceptance.java bridge125-host`; `testGuestsShareThe125ModSet` |

### StationAPI and Glass Networking messages

| | |
| --- | --- |
| Purpose | StationAPI mods talk over StationAPI's messages (`MessagePacket`) and Glass Networking's (`GlassPacket`), which their libraries register as packets of their own. Single player runs their client side, where a message to a player or to the server is handled on the spot; StationAPI's server sends a message to a player on its connection and handles a player's message with that player |
| Negotiation | None of the host's: the packets are the libraries' own, on the game's connection, as between StationAPI's client and server; a guest has the same StationAPI mods as its host (`ids.same-plan`) |
| Host to guest | A mod's `sendTo(player, message)` (both libraries) for a guest's player goes on that guest's connection; StationAPI's `sendToAllTracking(entity, message)` on each guest watching the entity, the entity too when it is a guest's player. A message to the host's own player (a LAN host) is handled on the spot, as in single player |
| Guest to host | A guest's message is handled on the host as single player handles its own (no network handler), as that guest's action: the game's player is the guest's. A handler that throws fails only that message ([mod faults](#mod-faults)) |
| On the guest | The libraries' own client handling, as from StationAPI's server |
| Not carried | StationAPI's own messages (its namespace, and its menu message, whose client side carries the inventory object and no window id): the host's menu rules carry those menus. `dispatchLocallyAndSendTo` sends to the guest but does not also run the message on the host (StationAPI's client side has no separate local run); gap |
| Code | `ModMessages` (the libraries' `sendTo`, `sendToAllTracking` and the messages' `apply` start with the host's route), `MessageRoute` |
| Evidence | `testAModMessageToAGuestGoesToTheHostsRoute`; mixed host probe (Good Flags' paint screen opens on the guest) |

### Entities

| | |
| --- | --- |
| Purpose | Base-game entities by the original spawn packets; any other registered entity by its save data |
| Format | [host-spawn.format](../../src/multiplayer/formats/host-spawn.format): kind 2, network id, NBT |
| Then | What the original tracker sends: moves, looks, teleports, velocity, synced data, riders, equipment, events, at its ranges and intervals (`TrackedEntity`) |
| Failure | Spawn data that throws leaves that entity out ([mod faults](#mod-faults)) |
| Evidence | Scenes `swing-tracker`, `projectiles`, `entities-vanish`, `camera-others` |

Known behaviour, kept on purpose: a player placed far off (a teleport, a mod's travel) is not shown to the guests near
its new place until it has moved 4 blocks more. The official tracker works a player's watchers out by the last place it
sent, before it sends the new one, and again only once the player moved that far, so Beta's own server hides it too. The
player itself sees everyone at once. The play `guests125 --play=far` notes it (`does not see ... until it walks`).

### Menus

| | |
| --- | --- |
| Purpose | A menu a mod opens during a guest's action is shown on that guest with the host's window id |
| Format | [host-menu.format](../../src/multiplayer/formats/host-menu.format): kind 3 menu (window id, class, what the action used), kind 16 declare (guest to host: the class its client has open) |
| On the guest | When its client did not open the same class, it replays the action that opened it as single player would |
| On the host | A click in a menu the host does not have open for that guest is refused and the guest resynchronised; refusals are kept per menu, as the official server keeps them per container |
| Evidence | Gap: `fossils-menu-cadence` has no fix yet |

### Mod screens

| | |
| --- | --- |
| Purpose | A 1.2.5 mod's screen is part of its machine: its buttons, text fields and closing code change the block entity. Run on the guest alone they changed the guest's copy |
| Format | [host-screen.format](../../src/multiplayer/formats/host-screen.format): kind 17, the screen's class, the input and the screen's size |
| On the host | The screen the guest's action built is kept, and takes each click, key and the closing as that guest's action, before the packets they lead to. A click of a slot stays the original packet's |
| Once | The replay is the act. A mod's message (a payload, a packet of its own) the guest's screen sends during an input is marked with the input's number, and dropped when the host's screen took that input without an error; one sent at any other time, or during an input the host could not replay, acts ([`ScreenActs`](../../src/multiplayer/java/lazuria/multiplayer/rules/ScreenActs.java)) |
| Drawing | Before each input the host draws its copy once with the guest's mouse, into nothing (`menus.host-screen-drawn`): a screen may choose as it draws what the next click works on |
| Keys and wheel | The guest tells of the shift, control and alt keys it holds as they change, and of each turn of the wheel its screen reads; a mod's question about them, in what that guest does, is answered with the guest's (`guest.held-keys`) |
| Not carried | The escape key; the guest's other held keys. Another ecosystem's screens: their mods bring their own messages |
| End | The guest closes it, opens another, dies or leaves: its closing code runs once and the host lets it go. Two guests at one machine have a screen each |
| Failure | A screen's own error fails that input alone, logged once; the next input is given as before |
| Evidence | `WireFormatTests`; `guests125` (`lp.supplier-provider`, `--play=screens`) |

### Chunk pacing

No wire format: vanilla packets in the original server's order. A login announces the guest's square
in the official spiral from its chunk (the truncated coordinate shifted, `(int) x >> 4`); a move of 8
blocks or more from where the square was laid out announces the cells that entered it and unloads
the cells that left, cell by cell along x. Each announced chunk is loaded and waits in one queue in
announcement order; each of the guest's moves, once its client echoed its place, sends the first
one's data (`host.chunks_per_move`, 1 as the official server) while fewer than 4 packets wait in the
chunk data queue. The data so goes at least one move after its announcement, which travels in the
faster queue. The packets waiting are the official server's queue in step with its ticks, not the
socket's: the writer woken in a tick runs once the tick is over and sends one packet of each queue
per call until neither sends, the delayed one (chunk data, block changes, signs, maps) after its
warm-up of 49 calls. So the block changes a guest's own place queued before its move count, and
whatever the host's writer thread drained meanwhile does not. At the end of each tick the host
wakes each guest's writer, so what the tick queued goes out before the next. Code: `ChunkPacing`,
`SendQueues`. Evidence: lockstep `players-actions`;
`testALoginAnnouncesTheSquareInTheOfficialSpiral`, `testEachMoveSendsTheFirstWaitingChunk`,
`testChunkDataKeepsFewerThanFourPacketsWaiting`, `testTheChunksInFlightAreTheOfficialQueueAtTheTicksEnd`;
lockstep `mp-blocks-fire-redstone-tail4` (tick 94), `mp-redstone-pistons` (tick 347).

### Muted replay

No wire format. A tick hook that runs once, reads the local player and uses the world is run again
for each guest with the player context on that guest and the host's worlds muted: world writes are
dropped (except the player's own entities and a travel's world work), random numbers are the guest's,
sounds go to that guest, and the mod's fields are that guest's. An inventory change in a replay whose
world work was dropped is undone. Failure: a replay that throws turns that mod's replay off and is
logged. Code: `GuestReplay`, `PlayerTicks`, `HookSurvey`. Evidence:
`testAHookMixingPlayerAndWorldIsReplayedForEachGuest`, `testReplaysCanBeTurnedOff`.

### Spawn protection

A dedicated host refuses a dig start or a block use by a non-operator when the larger of its x and z
distances to the spawn is at most `host.spawn_protection` (16, the official server's fixed radius),
in the overworld only; a bucket is refused there in every dimension. The guest gets the block back. A
LAN host protects nothing. Code: `SpawnProtection`. Evidence: `testSpawnProtectionMatchesTheOfficialServer`,
`testOnlyADedicatedHostProtectsItsSpawn`.

### Mod faults

A guest's death runs the player class's death code, where mods hook in; one that throws stops at the
death, is logged once per origin, and the game's part of the death it skipped is completed: the items
still held are dropped and watchers see the death (`DeathFaults`). A joined client runs its own
player's death code once, on the tick the host's health takes it from alive to dead, and keeps the
inventory, place, motion and shape the host owns (`GuestDeath`).

Mod code the host calls where single player would not (a block entity's save code every few ticks,
an entity's spawn data) runs through `ModFaults`: one that throws fails only its own call. Its first
failure is tried again at the next tick, unlogged (a block entity saved in the tick it was placed, before
the world ticked it: a BuildCraft engine makes its engine there, and the sync sends it a tick later); a
failure after that is logged once and tried again after 100 ticks. Evidence: scene `engine-place`;
`testAThrowingBlockEntitySaveFailsOnlyItsOwnCall`, `testASaveBeforeTheFirstTickIsTriedAtTheNextTick`.

### LAN announcement

Every 1.5 s, `[MOTD]text[/MOTD][AD]port[/AD]` in UTF-8 over UDP to port 4445 of 224.0.2.60, of the
LAN broadcast address and of this machine. A joining client with `host.discover` logs each host and
fills the address field. Format: [lan-announce.format](../../src/multiplayer/formats/lan-announce.format).

## Rules

Each rule has one implementing place, registered in `docs/architecture/responsibilities.toml`
and enforced by the gate stage `java loader responsibilities`. A guard is the test or twin scene that
fails when the rule breaks; "gap" means none exists yet. The same stage holds the number of rules
with a gap to <!-- lazuria:value host_fixes.guard_gaps -->10<!-- /lazuria:value --> (`guard_gaps` in `docs/architecture/discipline.toml`): the
number only falls, so a new rule comes with its guard.

| Rule | The host or guest must | Implemented in | Guard |
| --- | --- | --- | --- |
| `login.features` | ask for and grant features only through the login seed bits | `LoginFeatures` | `testLoginFeaturesMatchTheirFormat` |
| `login.refusal` | refuse a guest without `host-sync`, or without `wide-ids` when the host keeps wide ids | `Logins.refusal` | gap |
| `login.order` | send the login and respawn packets in the [login order](#login-order), of the player's own world | `Logins` | `testALoginIsServedFromThePlayersOwnWorld`; lockstep `players-actions` (ticks 3 and 153) |
| `login.wait` | drop a connection still logging in on the tick after its 600 ticks, reading none of its packets on that tick, with `Took too long to log in`, as the official login handler | `LoginWait` | `HostTests.testALoginWaitIsDroppedAndLoggedAsTheOfficialServer`; the official server and the host host probed alike (both drop a silent handshake after 30.1 s) |
| `login.log` | log a connection that ends before its login as the official login handler: `Disconnecting <id>: <reason>` for each refusal or drop the host makes, `<id> lost connection` for an end of its own (end of stream, read timeout), where `<id>` is the socket's address (`/127.0.0.1:50123`), and after the login packet its name and that address (`bob [/127.0.0.1:50123]`), as in the `logged in` line; a launch's plan query is answered with no line | `LoginWait` | `HostTests.testALoginWaitIsDroppedAndLoggedAsTheOfficialServer`; the official server and the host host print the same three lines for a dropped socket, an outdated login and a silent handshake |
| `login.name-check` | with `online-mode` on, check a login as the official login handler and verifier: the protocol version first (an outdated login is refused with no check), then the first line of `checkserver.jsp`'s answer, admitting `YES`, refusing any other line with `Failed to verify username!`, and a failed check, an answer with no line included, with `Failed to verify username! [internal error <error>]` (`java.lang.NullPointerException` for no line) | `NameCheck` | `HostTests.testANameCheckEndsAsTheOfficialVerifier`; the official server and the host host probed alike (protocol 13 and 15 refused as outdated with no check, 14 refused with the internal error) |
| `logout.on-kick` | log a kicked guest out at once (its file saved, its player out of the world, the others told it left), as the official server does when it kicks, with no console line (`guests.quit-line`) | `Guest.kick` | lockstep `mp-console-admin-tail` (tick 46) |
| `ids.same-tables` | leave a host whose id tables differ, and show the first difference once the tick's packets are handled: the login packet behind the host's tables is read in the same tick and opens the terrain screen, where the guest waited for good with no reason shown | `Registry`, `GuestSync.hello`, `HostPlans.left` | rendered mixed guest with a mod fewer than its host |
| `ids.same-plan` | leave a host whose resolver plan differs, when several ecosystems share the game or 1.2.5 mods are installed (docs/resolver/README.md); the plan's lines ride with the id tables | `Resolve.agreement` | `testGuestsShareThePlanWithoutFileNames`, `testGuestsShareThe125ModSet` |
| `ids.dimension-owner` | open a saved dimension with its owner's provider when StationAPI and a jar-mod World both choose one: StationAPI's for a number a StationAPI mod registered, the jar-mod World's own choice for every other; refuse a number both claim (`ids.conflict dimension <n>`), and record each mod dimension with the ids guests compare (docs/resolver/worlds.md, "Dimensions") | `DimensionOwners` | `testAWorldsOwnDimensionChoiceGetsTheGamesInFront`; `StationApiAudit` with a classic pack's jar-mods (World passes) |
| `ids.one-block-store` | keep one block store per world: with StationAPI installed a jar-mod's own wide block id read of a chunk goes back to the game's read, which StationAPI answers from its flattened chunks (docs/resolver/worlds.md, "Block storage") | `ChunkReads` | `testAWideBlockIdReadGoesBackToTheGamesRead`; `StationApiAudit` with a classic pack's jar-mods (World passes) |
| `textures.owner` | draw the terrain and item textures in StationAPI's atlas when ModLoader and StationAPI share the game: a classic texture binder names the atlas sprite of its index and measures that sprite where it measured the terrain image; a binder whose index has no sprite is named and not added (docs/resolver/screen.md, "Textures") | `ClassicTextures` | `testAClassicTextureBinderNamesItsAtlasSpriteAndMeasuresIt`; mixed host with classic and StationAPI mods |
| `textures.classic-sprites` | when ModLoader and StationAPI share the game, give each of StationAPI's atlases, before its mods add sprites, a sprite at each place of the game's sheet the game leaves free and, where ModLoader's index tables are longer than the game's 256 (InfSprites), one per classic index up to the highest ModLoader handed out, so the sprite's number is the classic index (docs/resolver/screen.md, "Textures") | `ClassicSprites` | `OwnerTests.testClassicIndicesEndPastTheHighestHandedOut`; mixed host and guest (no binder left undrawn) |
| `textures.classic-cells` | give each of those sprites a place and a picture of its own in StationAPI's atlas, the sheet's own for a free place of the game's sheets: StationAPI draws all sprites it has no source for at one place, where each NetherCraft item showed the icon drawn last (docs/resolver/screen.md, "Textures") | `ClassicCells` | `OwnerTests.testStationApiPlacesASpriteForEachClassicIndex`; rendered mixed client (NetherCraft's items in the item list) |
| `textures.atlas-renderers` | when ModLoader and StationAPI share the game, leave the game's renderers in place: InfSprites' subclasses of them lose their copies of the game's methods, which hid the mixins of StationAPI and its mods, and are not put in the game's places; a mod that asks InfSprites for a further sheet's tessellator or image gets the game's and the sprites of that sheet (docs/resolver/screen.md, "Textures") | `AtlasRenderers` | `SheetTests.testInfSpritesCopiesOfTheGameLeave` and `testInfSpritesSheetsAreTheAtlas`; rendered mixed client (inventory opened after a join) |
| `textures.own-image` | when ModLoader and StationAPI share the game, draw a texture binder whose class binds an image of its own into that image, not over the atlas sprite of the same number (docs/resolver/screen.md, "Textures") | `OwnImages` | `SheetTests.testABinderOfItsOwnImageKeepsIt`; rendered mixed client (stone, dirt and gravel beside Forestry's liquids) |
| `textures.own-sheet` | when ModLoader and StationAPI share the game, draw a block or item under the texture file its mod binds or names (Forge 1.0.6 and 1.2.5) at its index in that file; StationAPI's handlers place an index in the atlas only while the atlas is bound (docs/resolver/screen.md, "Textures") | `OwnSheets` | `SheetTests.testAStationHandlerGivesTheGamesCoordinateBack`; rendered mixed client (IC2, BuildCraft, Forestry) |
| `textures.sheet-places` | when ModLoader and StationAPI share the game, move a classic mod's own quad on the terrain or item sheet to the atlas sprite of the index its coordinates name; a quad over several sprites stays (docs/resolver/screen.md, "Textures") | `SheetQuad` | `SheetTests.testAQuadOfOneSpriteMovesToItsAtlasSprite`; rendered mixed client (RedPower covers) |
| `payloads.carry` | carry 1.2.5 custom payloads only when the plan names the same 1.2.5 mod set on both sides, and end a connection that gets one otherwise | `Payloads` | `testGuestsShareThe125ModSet`; `MixedHostAcceptance.java bridge125-host` |
| `net.mod-messages` | carry StationAPI's and Glass Networking's messages as StationAPI's server: a mod's message to a guest's player (or to the watchers of an entity) goes on the guests' connections, and a guest's message runs on the host as single player runs its own, with the guest as the game's player | `MessageRoute` | `testAModMessageToAGuestGoesToTheHostsRoute`; mixed host probe |
| `start.end` | end the game's start where it opens its title screen when ModLoader and StationAPI share the game: StationAPI's start's end callbacks (the game's dimensions, its init-finished event, its registry check) run before the title screen opens (an opening a mod wrapped included), then the mod dimensions are recorded (docs/resolver/start.md, "The start's end") | `StartEnd` | `testTheStartsEndWorkRunsBeforeTheTitleScreenOpens`; mixed host with classic and StationAPI mods (BetaTweaks' title screen) |
| `blocks.generator-arrays` | put the blocks a jar-mod generator writes into a new chunk's own arrays into StationAPI's store when StationAPI's flattened chunk has none, a wide id by its full number (docs/resolver/worlds.md, "Block storage") | `ChunkWrites` | `testAGeneratorsChunkArraysGoToTheStationStore`; mixed host (NetherCraft's Nether) |
| `blocks.air-slot` | keep StationAPI's air in slot 0 of the block table when ModLoader and StationAPI share the game: a classic mod's store of null there is taken out (docs/resolver/worlds.md, "Block storage") | `ClassicAir` | `testAClassicModLeavesStationsAirInTheBlockTable`; mixed host (Single Player Commands) |
| `resources.jar-mod-files` | read a file of the game a jar-mod replaced (a texture, the language file) from the jar-mod, as the merged JAR holds its copy alone: a classic pack's field of view option showed its key | `JarModResources` | `testAFileAJarModReplacedIsItsCopy`; rendered classic client (options screen) |
| `classes.merged-code-source` | answer a classic mod in `mods/` that asks for the archive of the game's or a jar-mod's class with one archive, as the merged JAR gives: BlockHelper tells mods apart by it and named each jar-mod's block after one of them | `JarModSource` | `testAModFindsTheJarModsInTheGame`; rendered mixed client (block tooltip) |
| `blocks.guest-chunks` | give a guest that took its host's StationAPI numbering StationAPI's own chunks, filled from the original chunk packets with full ids, and read a broken block's event in StationAPI's widths (docs/resolver/worlds.md, "Guest worlds") | `GuestWorlds`, `GuestChunks` | `GuestWorldTests`; rendered mixed guest (RetroStorage's advanced assembler, 81 slots on both sides) |
| `blocks.states` | send a guest, behind each chunk, block or blocks packet, the StationAPI block states of its region that are not their block's default (docs/resolver/worlds.md, "Guest worlds") | `GuestStates`, `BlockStates` | `WireFormatTests`; rendered mixed guest |
| `blocks.classic-depth` | stop a classic mod's chunk block read under height 0 with Beta's exception when ModLoader and StationAPI share the game, where StationAPI's flattened chunk answers air (docs/resolver/worlds.md, "Block storage") | `ClassicDepth` | `testAClassicReadUnderTheChunkStopsAsOnBeta`; new single-player mixed world (Millenaire's village scan) |
| `classes.replaced-wideners` | give a game class a jar-mod replaced the Fabric mods' access wideners Knot gave the game's class (docs/resolver/classes.md, "Class ownership") | `ReplaceFirst` | mixed host (Glass Networking's `Minecraft.INSTANCE`) |
| `classes.replaced-fabric-start` | start Fabric's client mods where the game's constructor ends when a jar-mod replaced the game class Fabric wrote its start into and several ecosystems share the game (docs/resolver/classes.md, "Class ownership") | `FabricStart` | mixed guests joining the mixed host |
| `classes.jar-mod-code` | with several ecosystems, apply a Fabric mod's injections into a game class a jar-mod replaced as optional, and name each required one that injected nothing: the copy's code stands (docs/resolver/classes.md, "Class ownership") | `JarModInjections` | mixed host (Translated Legacy's pause menu, Better Than Wolves' cake) |
| `classes.jar-mod-super` | in a game class a jar-mod replaced, a mixin's override of a method the game's class lacks and the copy adds calls the copy's where it calls `super`, logged, instead of taking its place (docs/resolver/classes.md, "Class ownership") | `JarModSuper` | `testAMixinsOverrideCallsTheMethodAJarModAdded`; rendered mixed runs |
| `classes.mixin-abstract` | with several ecosystems, an abstract method a mixin adds to a game class answers an empty list, set or map, zero or null in a subclass that does not have it, logged: another ecosystem's subclasses never heard of it (docs/resolver/classes.md, "Class ownership") | `MixinAbstracts` | `testAnAbstractMethodAMixinAddedAnswersNothing`; rendered mixed runs |
| `classes.mixin-state-first` | with several ecosystems, in a game class a jar-mod replaced, run a Fabric mod's constructor-tail handler that only puts new objects in its mixin's own fields right after the super constructor, logged, so the jar-mod's constructor body finds the mod's state made (docs/resolver/classes.md, "Class ownership") | `MixinStateFirst` | mixed host with Good Clumps (its item tracker before a classic pack's World makes its spawn area) |
| `classes.achievements-owner` | with several ecosystems, keep StationAPI's achievements screen mixin out of a jar-mod's achievements screen that keeps its own page list (Shockah's), logged: the copy owns the screen (docs/resolver/classes.md, "Class ownership") | `AchievementsOwner` | mixed guest opening the achievements screen (open 400 ticks) |
| `classes.achievements-pages` | with several ecosystems, when a jar-mod's achievements screen keeps its own page list, make each StationAPI achievement page but the game's own a page of that list, with its title and achievements, the first time the screen is made, and draw its background's blocks from StationAPI's atlas (docs/resolver/classes.md, "Class ownership") | `AchievementPages` | `OwnerTests.testAnAchievementsScreenWithItsOwnPagesJoinsStationApisPages` and `SheetTests.testTheAchievementsBackgroundDrawsFromTheAtlas`; mixed guest opening the achievements screen (five StationAPI pages joined) |
| `screens.new-world-buttons` | when ModLoader and StationAPI share the game, on the screen that makes a world move a button that covers an earlier one to a free place in a row of the screen's buttons, half as wide if need be; without one it stays (docs/resolver/screen.md, "Screens") | `CoveredButtons` | `OwnerTests.testAButtonOverCreateNewWorldMovesToAFreePlace`; rendered mixed client (a world made at 854 by 480) |
| `screens.halved-button` | when ModLoader and StationAPI share the game, give a half button of the pause menu that a mod cut in two its width back, and the button put beside it a row under the last one (docs/resolver/screen.md, "Screens") | `CoveredButtons` | `OwnerTests.testAHalfButtonCutInTwoIsWholeAgain`; rendered mixed client (paused in a world of one's own) |
| `screens.creative-inventory` | when ModLoader and StationAPI share the game, keep the game's inventory screen open while BHCreative's creative list is in it, and let a ModLoader mod's tick (Aether's) put its own in its place otherwise (docs/resolver/screen.md, "Screens") | `CreativeInventory` | `OwnerTests.testAethersInventoryWaitsForTheCreativeList`; rendered mixed client (a creative world) |
| `resources.missing-sounds` | when ModLoader and StationAPI share the game, take no sound, record or music whose file is not there, which the game's sound library would read for ever (docs/resolver/screen.md, "Sounds") | `MissingSounds` | `OwnerTests.testASoundWithoutItsFileIsNotTaken`; rendered mixed client with sound on |
| `classes.agent-after-mixins` | with several ecosystems, skip a JarModAgent transform whose target a mixin took, logged, instead of ending the process (docs/resolver/classes.md, "Class ownership") | `AgentLibrary` | mixed host (FrontViewMod against UniTweaks) |
| `classes.redirect-owner` | give a call that mixins of two mods redirect to the redirect Mixin applies first: apply the later one as optional and name it when it redirected nothing, instead of ending the game's start (docs/resolver/classes.md, "Class ownership") | `RedirectOwners` | StationAPI pack host and guest (Animated Menu against Accessory API, MinecraftCapes against Customizable Player Models) |
| `classes.overwrite-owner` | give a method a mod's mixin overwrites to that mixin: leave out, named, another mixin's injection into it that Mixin refuses for its priority, instead of ending the game's start (docs/resolver/classes.md, "Class ownership") | `OverwriteOwners` | StationAPI pack host (Midas Touch against New Frontier Craft's ice block) |
| `mods.same-mod` | run one copy of a mod installed in several ecosystems, known by its `mod_` class, Fabric id or name, or a curated rename, each match logged with its evidence: the copy `[mods.prefer]`, the saved worlds or a joining client's host settles, never a default; leave the other copies, and the archives that only extend them, out of discovery, Fabric's folder and Beta ModLoader's `mods/` listing, each a named conflict of the plan with how it was settled (docs/resolver/same-mod.md, "The same mod") | `ResolveMods` | `SameModTests.testThePlayerChoosesTheCopy`, `testAModThatRequiresABlockedCopyLeavesWithIt`; mixed host with `[mods.prefer]` (a classic pack's IC2, BuildCraft, RedPower, Iron Chests, Aether kept) |
| `mods.same-id` | run one of two archives of one ecosystem that carry the same Fabric id (two mods Fabric would run one of): the copy `[mods.prefer]` names by its version or a joining client's host runs, never a default; refuse the launch with one fix line per copy otherwise, and leave the other copy out as `mods.same-mod` does (docs/resolver/same-mod.md, "The same mod") | `ResolveSameId` | StationAPI pack host and guest (ModMenu Beta 1.8.5-beta.11 kept by `[mods.prefer]`, Mod Menu Babric 1.1.1 out; the guest asks the host) |
| `mods.same-mod-entrypoints` | before Fabric hands out entrypoints, leave out, named, each entrypoint whose class extends or implements a class only the archives the plan does not load define: it was written for the copy left out, and the copy that runs would stop the start loading it (docs/resolver/same-mod.md, "The same mod") | `ForeignEntrypoints` | StationAPI pack host and guest (BetterF3's, 3D Dropped Item's and Rei's Minimap's Mod Menu Babric screens) |
| `mods.classic-container` | when ModLoader and StationAPI share the game, give Fabric a mod of the id `modloader`, the namespace the classic mods' blocks and items have in StationAPI's registries: AlwaysMoreItems left each of them out of its item list and wrote an error for each frame of a tooltip (docs/resolver/ids.md, "Ids") | `ClassicContainer` | rendered mixed client (the item list shows the IC2 and Aether items; without the rule 1910 items are left out, each with an error in the log) |
| `mods.same-mod-references` | leave out, with a blocked copy, each classic or 1.2.5 archive whose code its start reaches names a class only the blocked archives of its ecosystem define out of any guard (a kept jar-mod's copy of the class listed before the blocked one with under half its members, a stub the blocked copy replaced, does not count); keep, with an evidence line naming the guard, an archive whose references sit under a check that the class is there (`isModLoaded`, a flag or helper from it, a compat patcher's answering method) or inside a catch of a linkage error (docs/resolver/same-mod.md, "The same mod") | `ResolveRefs` | `SameModRefsTests.testAModThatReadsABlockedCopyLeavesWithIt`; mixed host with `ic2 = "1.2.5"` and `buildcraft = "1.2.5"` (Equivalent Exchange and the IC2 add-ons left out; hosts) |
| `mods.same-mod-dependents-world` | refuse a choice that leaves out, with a copy, an archive whose content a saved world holds, naming the world's evidence and the line that keeps it; mark such a choice of an unsettled mod refused (docs/resolver/same-mod.md, "The same mod") | `ResolveDependents` | `SameModRefsTests.testAWorldHoldingTheLeavingModRefusesTheChoice`; a copy of a live classic world (dry run: `ic2 = "1.2.5"` refused naming Equivalent Exchange's blocks) |
| `mods.same-mod-unsettled` | refuse, before any game class loads, a launch with a mod in several ecosystems that no `[mods.prefer]`, world or host settled, one finding per mod naming each copy (archives, ecosystem, evidence), what choosing it leaves out and the `lazuria.toml` line that chooses it, also as the JSON plan's `fixes` and `choices` (docs/resolver/same-mod.md, "The same mod") | `ResolveChoices` | `SameModTests.testNoCopyOfAModWinsByDefault`; fresh mixed host without `[mods.prefer]` (twelve findings) |
| `mods.same-mod-world` | write the copy of each shared mod into a world's own folder (`data/lazuria-copies.txt`) as it is opened, and judge a world that has the file by it alone; settle a mod's copy by the other worlds under `saves/` when they hold content of exactly one copy (names, numbers no other mod asks for, ids, the launch that saved them), logging the evidence; refuse a `[mods.prefer]` choice when a world holds another copy's content, and worlds holding content of two copies, naming both (docs/resolver/same-mod.md, "The same mod") | `ResolveSettle` | `SameModWorldTests.testAStationWorldSettlesTheCopyItHolds`, `testAClassicWorldSettlesByNumbersAndIds`, `testALaunchRecordSettlesTheWorldsSavedAfterIt`; the mixed host restarted without `[mods.prefer]`, the classic world copy with the duplicates added (dry run: twelve mods settled to classic) |
| `mods.copy-files` | keep each copy of a mod installed in several ecosystems in its own files, as if it were alone: a 1.2.5 copy's game folder (`getMinecraftDir`, `mcDataDir`) is `era125/` in the game folder, the others keep the paths they name; a mod in one ecosystem keeps its paths; the plan's report and JSON (`same_mod.files`) name each copy's folder (docs/resolver/same-mod.md, "The same mod") | `ResolveFolders` | `SameModTests.testEachCopyKeepsItsFilesAsAlone`, `Era125FolderTests.testACopysGameFolderIsItsOwn`; mixed host with `buildcraft = "1.2.5"` beside a classic pack's BuildCraft (integ.mp-chain, scene=chain) |
| `mods.same-mod-host` | on a joining client, keep the copies the host's plan lines name in `resolver-host-plan.txt` at each login, and leave asking for a restart when this client runs others (docs/resolver/same-mod.md, "The same mod") | `HostPlans` | `SameModTests.testAJoiningClientFollowsItsHost`; mixed guests joining a mixed host with no `[mods.prefer]` |
| `login.plan-query` | answer a login asking for `plan-query` with the plan's same-mod lines as the disconnect reason, before any online check, and play nothing: a joining client's launch reads its host's copies there (docs/resolver/same-mod.md, "The same mod") | `Logins` | `SameModWorldTests.testAJoiningClientAsksItsHostBeforeLaunch`, `testLoginFeaturesMatchTheirFormat`; mixed guests launching against a mixed host with no `[mods.prefer]` |
| `packets.side-split` | on a host and on a client that joins hosts, leave out of a packet class, named, the handlers of a mod's mixin limited to one side that only read or only write the packet's stream: both ends run the client's handlers, so a one-sided field stalls the login (docs/resolver/README.md, "Host and guest") | `PacketSides` | StationAPI pack host and guest (Hardcore Mod, Frame Animation) |
| `entities.classic-animals` | where Better Than Modern's feeding takes the player's click on an animal, a classic mod's animal with an answer of its own answers it (docs/resolver/worlds.md, "Classic animals") | `ClassicAnimals` | `GuestWorldTests.testAClassicAnimalAnswersAPlayersClick`; rendered mixed guest (Thaumcraft's travelling trunk opens) |
| `packets.host-mods` | answer a guest's mod that asks StationAPI for the server's mods with none on a joined host, where StationAPI has null for a server that does not greet it: the host runs the client game, without the server half a mod's own packet goes to, so the mod sends the game's (docs/resolver/worlds.md, "Guest worlds") | `GuestWorlds.hostMods` | `GuestWorldTests.testAJoinedHostsModsReadAsNone`; rendered mixed guest (each right click on a block ended its game in Release Tweaks) |
| `packets.client-half` | leave a guest's packet, named once, when its mod's client half fails to take the guest for the local player (a cast to a client class in the packet's own class): its server half needs classes the client game lacks; another error still ends the guest (`guests.packet-error`) | `ClientHalves` | mixed host and a guest beside an SDK car |
| `mods.blocked-listing` | leave the archives the plan does not load, and each archive the 1.2.5 bridge claims (which it starts from its translated copy), and each jar-mod in `mods/` (whose mod class ModLoader finds in the game), out of Beta ModLoader's own listing of `mods/`, filtering the listing after ModLoader reads it so a mod's redirect of that read (ModLoaderFix's sorted listing) still applies; change nothing when no set has an archive (docs/resolver/same-mod.md, "The same mod") | `BlockedMods` | mixed host (BuildCraft 1.2.5's silicon in `mods/`, never asked for; EnderStorage 1.2.5 started by the bridge alone, block 1179); mixed host with `buildcraft = "1.2.5"` (no BuildCraft `mod_` class loaded by Beta ModLoader, ModLoaderFix's `sortMods` redirect applied); a classic pack alone (no `blocked-mods` transform: LegacyFix's `mod_LegacyFix` names `getVersion` but no adapter claims it as 1.2.5) |
| `recipes.plan` | with ModLoader and StationAPI installed, give a crafting grid the plan's recipe: of the recipes it matches, a mod's whose ecosystem (or `[recipes] first`) ranks below another matching mod's leaves, the first left in the list wins; undo a mod's removal of a higher-ranked ecosystem's recipe; name each conflict and send the plan's fingerprint with the host's plan lines (docs/resolver/recipes.md, "Recipes") | `RecipePlan` | `RecipePlanTests`; mixed host (`resolver-recipes.txt`: Paxels against a classic pack's paxels, New Frontier Craft's wool slabs against Ziplines') |
| `recipes.smelting` | with ModLoader and StationAPI installed, give a furnace and Forge 1.2.5's `getSmeltingResult` the plan's result from the game's table by id, StationAPI's keys by stack and tag and Forge 1.2.5's recipes by metadata: of the recipes the stack matches, a mod's whose ecosystem ranks below another matching mod's leaves, the first left in each ecosystem's own lookup order wins; keep in the table only what the plan keeps (a store by id or stack that a higher-ranked ecosystem's mod overrules for the same item is not kept), and name each conflict (docs/resolver/recipes.md, "Recipes") | `SmeltingPlan` | `RecipePlanTests.testSmeltingPlanAcrossTables` (the game's item stacks: StationAPI's stack over the game's id, a classic id over StationAPI's stack and Forge's metadata, Forge's metadata over the game's id); mixed guest smelting coal ore by StationAPI's stack recipe and an iron ingot by classic IC2's id recipe in the plan's furnace |
| `recipes.classic-smelting` | with ModLoader and StationAPI installed, give a classic mod that reads the smelting table the recipes under item ids, StationAPI's keys by stack under their item's id and those by tag left out: How Many Items' recipe screen took each key for a number and stopped the game (docs/resolver/recipes.md, "Recipes") | `ClassicSmelting` | `testAClassicModWalksTheSmeltingTableById`; rendered mixed client (R over an item) |
| `recipes.readers` | with ModLoader and StationAPI installed, give a mod reading the crafting manager's list (a recipe viewer, Crafting Table II, an auto-crafting table) the list in the plan's order: a recipe the plan overrules on its own example grid and chooses on none left out, a recipe it chooses moved before one listed ahead of it, so each grid's first match is the plan's choice; writes go to the game's list; name each grid still different (docs/resolver/recipes.md, "Recipes") | `RecipeReaders` | `RecipePlanTests.testReadersFindThePlansRecipeFirst`; mixed host (63 of 63 grids, 38 recipes left out) and a guest walking the list for four sugar in its grid finds Mo' Creatures' sugar lump (4032), the recipe it crafts |
| `resolve.launch-findings` | with several ecosystems, write each finding the running game makes (`ids.conflict`, `ids.unreserved`, `textures.owner`, `textures.classic-sprites`, `classes.achievements-pages`) to the log and to `resolver-findings.txt`, which the launch starts under its plan's fingerprint, before the game stops on a conflict; the dry run's `last_launch.findings` shows it (docs/resolver/README.md, "Schema") | `LaunchFindings` | `ResolveTests.testOwnersBeforeTheGameAndFindingsOfTheLastLaunch`; mixed host (`ids.unreserved` 1179 and the classic sprites, under the launch's plan) |
| `resolve.owners-before-game` | with ModLoader and StationAPI installed, put in the plan before any game class loads who draws the terrain and item textures (`rule textures`), the recipe plan's order (`rule recipes`) and, when a jar-mod's achievements screen keeps its own pages, that arrangement with the StationAPI mods whose pages join it (`classes.achievements-owner`), shared with guests like the plan's other lines (docs/resolver/README.md, "Schema") | `ResolveOwners` | `ResolveTests.testOwnersBeforeTheGameAndFindingsOfTheLastLaunch`; dry run of the full mix |
| `classes.era125-namespace` | move a 1.2.5 archive's classes under `era125/` when a classic mod of another mod (a jar-mod, a Beta ModLoader mod) has one of its class names, with each 1.2.5 archive sharing a package with it; the 1.2.5 archives' references and the strings that spell a moved class follow, and host and guest move the same classes (docs/resolver/classes.md, "Class ownership") | `Namespace125` | `testMovesA125ArchiveWhoseClassesAClassicModHas`; mixed guest placing a 1.2.5 BuildCraft block beside a classic pack's BuildCraft |
| `classes.era125-asked` | with several ecosystems, find a moved 1.2.5 class by the name its mod builds while it runs, and let a moved mod class say the name the mods' own constants now spell when asked its simple name (docs/resolver/classes.md, "Class ownership") | `MovedNames` | `testAMovedClassIsFoundByTheNameAModBuilds`; mixed host (IC2's BuildCraft part, Railcraft's energy carts and loaders) |
| `ids.classic-files` | reserve the numbers a classic mod's own property files claim (`*BlockID`, `*ItemID` beside the game and in its folder under `mods/`) when several ecosystems share the game (docs/resolver/ids.md, "Classic id sources") | `ResolveClaims` | `testClassicIdsInAModsOwnPropertyFilesAreReserved`; mixed host's first launch (MineColony 850-858) |
| `ids.classic-current` | name, of two classic entries on one number, the one the game's table holds (docs/resolver/ids.md, "Ids") | `ClassicEntries` | mixed host (BuildCraft's engines, named for Always More Items) |
| `blocks.classic-items` | give a classic block on another block's number that number's block item in StationAPI's block-to-item map (docs/resolver/ids.md, "Ids") | `ClassicBlockItems` | mixed host (BetaTweaks' tall grass, Misc Tweaks' colour) |
| `start.registries-open` | start the 1.2.5 bridge's mods where ModLoader starts when StationAPI shares the game, while StationAPI's registries still take entries, not at the game's start's end after their freeze (docs/resolver/ids.md, "Ids") | `ModLoaderEarly`, `Bridge125Adapter` | mixed host with Iron Chests and EnderStorage |
| `start.text-renderer` | make the game's text renderer, as the game makes it, before ModLoader starts early (docs/resolver/start.md, "The start's end") | `ModLoaderEarly` | mixed host (`mod_Nether`'s button, measured by Translated Legacy) |
| `start.mods-renderer` | after the game makes its game renderer, set the one ModLoader and its mods left when ModLoader started early, where ModLoader alone starts after the game made its own: only ModLoader's was set again, and OverrideAPI's buttons on other screens never came (docs/resolver/start.md, "The start's end") | `ModLoaderEarly` | `testTheRendererAModLeftIsTheOneSetAgain`; rendered mixed client (options screen's Credits button) |
| `reflect.thread-target` | on a Java without `Thread.target`, answer a jar-mod's lookup of it with a stand-in that reads the thread's task, and add the stand-ins to the field lists of `Thread` and `Field` (docs/resolver/start.md, "Java version") | `ThreadTargets` | `testTheGameThreadsTargetIsFoundThroughTheLookup`; mixed host on Java 21 (OverrideAPI) |
| `reflect.agent-mods` | when the game runs in names other than the official ones, read a JarModAgent mod's own reflection on the game in official names, as a jar-mod's is read (docs/resolver/classes.md, "Class ownership") | `JarModAgentAdapter` | mixed guest (FrontViewMod's game lookup through `Thread.target`) |
| `ids.station-classic-stats` | leave StationAPI's stats named `modloader:` out of the synced lines: their names carry numbers each process gives its StationAPI items apart (docs/resolver/ids.md, "StationAPI numbering") | `StationSync` | mixed guest join |
| `models.one-counter` | number a 1.2.5 mod's block render types from the player's Beta ModLoader's counter when it is in the game, so a 1.2.5 type never names a classic mod's (docs/resolver/ids.md, "Ids") | `Models` | mixed guest placing an ender chest (a classic pack's zipline drew it before) |
| `ids.station-around-reserved` | number StationAPI's own blocks and items around the numbers the plan reserves when StationAPI shares the game with another ecosystem, a block around the reserved item numbers too, as its block item takes its number, and around 1.2.5's discs Beta lacks when the 1.2.5 bridge is installed (docs/resolver/ids.md, "Classic id sources") | `StationReserved` | mixed host (RedPower 1.2.5's item defaults beside StationAPI's fluids; Thaumcraft 1.2.5's discs beside Better Than Modern's items) |
| `ids.era125-choice` | with several ecosystems, give a 1.2.5 configuration's new block or item number one no ecosystem holds: its block and item slots empty, not reserved by the plan, not handed out before; the asked number when it is so, else the highest such number, a block's below 4096 (a 1.2.5 mod keeps a block id in 12 bits), which the configuration saves and the next plan reserves (docs/resolver/ids.md, "Ids") | `Ids` | `testANewNumberAvoidsTheNumbersOthersHold`; mixed host on its first launch (BuildCraft 1.2.5's items off StationAPI's) |
| `ids.era125-neighbours` | with several ecosystems, keep a new 1.2.5 block asked next to the one asked just before (still oil, then moving oil) its neighbour when the asked numbers are taken, moving the earlier one while it is not made yet (docs/resolver/ids.md, "Ids") | `Configuration` | `testANewNumberAvoidsTheNumbersOthersHold` |
| `ids.era125-own-file` | with several ecosystems, choose the number a 1.2.5 mod's own file format gives a new block or item as a Forge configuration's is chosen: Equivalent Exchange's `mod_EE.props` asked for 175 to 179, and its blocks took the place of the Aether's logs, planks, leaves and saplings | `OwnFileAsks`, `OwnFiles` | `testAModsOwnFileAsksForAFreeNumber`; `guests125` free play (`ids.replaced`) |
| `ids.era125-search` | with several ecosystems, let a 1.2.5 mod's own search for a free block number (a loop over the block table bounded by 255) search the wide table, where a number whose item slot is held or that the bridge handed out reads as taken; a read of the table at another local than the loop's (the mod's configured number) keeps the game's table (docs/resolver/ids.md, "Ids") | `BlockSearches` | `testASearchForAFreeBlockReadsTheWideTable`; mixed host (CodeChickenCore's ender chest); mixed guest with RedPower 1.2.5 |
| `ids.era125-fixed` | with several ecosystems, give a 1.2.5 item whose code asks a fixed number another ecosystem's item or another mod's block holds, or one promised to a 1.2.5 block still to be built, the number `config/bridge-1.2.5.cfg` gave it, else the highest free one, saved there for the next plan (docs/resolver/ids.md, "Ids") | `FixedIds` | `testAFixedItemAskAsksTheBridgeFirst`; mixed host (BuildCraft 1.2.5's gates and pipe wires) |
| `ids.era125-vanilla` | with several ecosystems, give a 1.2.5 game block or item the bridge builds (`Block.VINE`, `Item.BLAZE_ROD`) over another ecosystem's block or item a number no ecosystem holds, the one `config/bridge-1.2.5.cfg` gave it before or the highest free one, saved there, and give the other its number back (docs/resolver/ids.md, "Ids") | `Displaced` | `testA125GameBlockBuiltOverAnotherModsBlockMoves`; mixed host with Thaumcraft, Forestry and Railcraft (IC2's machines, RedPower's lamps) |
| `ids.host-numbered-stacks` | on a guest, keep the numbers of the item stacks in packets read from the host but not handled yet when it takes the host's StationAPI numbering: they are the host's already, and the renumbering would move them as the guest's own (docs/resolver/ids.md, "Ids") | `EarlyStacks` | mixed guest rejoin with Microblocks items in its inventory (the same items on each join and after a host restart) |
| `ids.renumbered-agreement` | on a guest that took the host's StationAPI numbering, compare its renumbered block and item entries with the host's, not the numbers its own start gave them (docs/resolver/ids.md, "StationAPI numbering") | `StationIds` | mixed guest join (New Frontier Craft's and BuildCraft's fluids, registered in another order) |
| `side-frame.bounds` | end a connection on a frame outside 0 to 2 MiB | `SideFrame` | `testSideFrameMatchesItsFormat` |
| `side-frame.one-pass` | deflate a side frame's payload whole, in one pass at the fastest level, and inflate it through a buffer | `SideFrame` | `testASideFrameIsDeflatedAtTheFastestLevelAndReadsBack` |
| `host-wire.codec` | write and read every host message in one place | `HostWire` | `testHostWriterMatchesItsFormats`, `testHostReaderMatchesItsFormats` |
| `wide-ids.precede` | send a packet's wide ids right before it, in its queue | `WideWire.precede` | scene `wide-ids`; `testWideIdsMatchTheirFormat`; `StationHostAcceptance` |
| `wide-ids.arrival` | give a block or blocks packet's low byte the full id of its own packet's entry there | `WideWire.arrived` | scenes `wide-low-byte-blockless`, `rp-wireless-receiver`; `testABlockPacketsLowByteTakesItsWaitingFullId` |
| `wide-ids.pending` | apply a packet's entries when its handler returns, where the world shows their low byte, and keep none past that packet | `WideWire.applyPending` | scene `wide-ids`; `StationHostAcceptance`; `testAnEntryAnswersOnlyThePacketItCameAheadOf` |
| `wide-ids.stale-high-byte` | clear a stale high byte raw, without block callbacks | `WideRegions.clearStale` | scene `wide-chunks-walk`; `testAStaleForeignHighByteClearsRawWithNoCallbacks` |
| `wide-ids.height` | read a height outside the chunk as air through the wide getter, as StationAPI's flattened chunks answer it, and as metadata 0 and the light type's default level (sky 15, block 0) through the game's metadata and light getters | `WideTransforms.airOutsideHeight` | headless StationAPI pack guest with NyaLib (its fluid check reads y -1) and with NatosAtlas (its map reads metadata and light at y -1) |
| `wide-ids.one-byte-places` | keep a block's whole id where the game counts or carries a block by one byte outside the chunks: fire's chances for each block, the number of a broken block's event (its sound and particles, from a guest, the host or a 1.2.5 mod), a map's tally, which counts a wide id as the first block of the same map colour, and the tests of an item's number under 256 that draw a block's item as a block and burn wood in a furnace | `WideNumbers.brokenBlock` | `testABrokenBlocksNumberKeepsAWideId`, `testTheClientCountsAndShowsWideIds`, `testAPacksOwnWideBreakEventReadsBack`; a host with the 1.2.5 mods alone (IndustrialCraft's scaffold burns) |
| `wide-ids.replaced` | answer that a block changed when air takes a wide block's place through the setter that looks at no metadata, so a mined block drops and its neighbours and guests are told; the same wide block set again keeps its metadata and block entity | `WideStorage.setPlain` | `forestry.candle` (oracle case) |
| `wide-ids.raw-reads` | give the game the full id where it reads a chunk's bytes for a block itself: the world's random tick, which ran the code of the block of the low byte (leaves withered an IndustrialCraft water mill away), and the chunk's height maps, which took its opacity | `WideStorage.at` | `testTheGamesOwnReadsOfAChunkTakeTheHighByte` |
| `chunks.pacing` | announce, unload and send chunks by the official [chunk pacing](#chunk-pacing); the chunks in flight count only official packets in the delayed queue, not the host's side channel, as the official writer leaves it at the end of each tick | `ChunkPacing`, `SendQueues` | scene `chunks-walk`; lockstep `players-actions` |
| `chunks.keep-player` | put a guest's player into the chunk it stands in as soon as its square moved off the chunk that lists it: a chunk let go by a far placement (a teleport, a mod's travel) unloads before the world ticks the player, and took the player out of the world with it, so its slots and menus stood still and no one saw it until it joined again | `ChunkView.keepPlayer` | `guests125` (the return from afar of `railcraft.cart.work`, then the slots of the next case) |
| `chunks.unload` | unload only chunks single player could not show | `ChunkUnloader` | scenes `unload-return`, `unload-wireless` |
| `block-entities.save-data` | send a block entity's save data when it changed, behind its chunk, only for the one its chunk holds at its place | `WorldChanges.syncIfChanged` | scenes `engine-place`, `fossils-menu-cadence`; `MixedHostAcceptance` |
| `block-entities.description` | send a block entity's own packet as the official server: a sign's lines after the tick's block changes of its chunk (its cell's for a single change, none for a list, every block entity in the box for ten or more), and after its chunk's data; a guest's written sign goes out that way, not on its own; a line longer than the packet's 15 characters (a mod's generated sign) goes out cut to 15, as the client refuses a longer one | `Descriptions` | lockstep `mp-blocks-fire-tail` (tick 48: `sign x=-28 y=65 z=-24`) |
| `block-entities.fields` | mirror changed plain fields, a flip on its tick, of placed block entities only, to guests with the chunk's data, and send the changed ones again after each chunk data | `BlockEntityFields` | scene `engine-stroke`, `fossils-menu-cadence`; `testAFieldChangeIsNeverLostBeforeItsChunkData` |
| `block-entities.redraw` | pass on a single-block redraw after the new state | `WorldChanges.notifyRegionChanged` | gap |
| `sounds.positional` | send world sounds only to guests in hearing range, never the ones they play | `HostSounds` | gap |
| `entities.spawn-data` | spawn entities the protocol cannot by their save data, a mod's subclass of a game kind (a thrown item that is a dropped item to the game) among them | `SpawnPackets` | gap |
| `entities.save-unchanged` | the save that builds a mod entity's spawn data runs for the host alone, where single player would not save it: whatever the mod's save code changes in the entity's own fields is put back. Thaumcraft's singularity reads its fuse from the tag it writes (its read and write are swapped): saved for a guest's spawn it burst at once at its thrower | `SpawnPackets` | `testTheHostsSaveForASpawnLeavesTheEntityAsItWas`; mixed host probe (the singularity flies off as in single player) |
| `guest.world-owned` | refuse a joined client's own block changes outside a prediction | `GuestWorld.refuse` | gap |
| `guest.block-entity-kept` | keep the block entity a host block packet finds there when the new block builds one of the same kind (a machine's on/off swap); retire one of another kind | `KeptBlockEntity` | scene `btw-millstone-cranked` (Moments ladder); `testAJoinedClientKeepsTheBlockEntityTheHostKeptThroughASwap` |
| `guest.block-entity-gone` | tell guests, with empty save data, of a block entity they were sent that its chunk no longer holds once a block of the chunk changed, and take it out of the guest's world: the original client runs no block's removal in a network world, so a mined machine's block entity went on ticking there with its content (1.2.5's client takes it out as the block changes) | `WorldChanges.gone` | `guests125` (`forestry.carpenter.crates`, then `railcraft.cart.work` in the same place) |
| `guest.block-entity-retired` | let the removal code of a block entity the host's data replaces or takes out fail alone, logged once per class: the host can replace one before its first tick on the guest, which single player never does, and a Logistics pipe's then stopped the guest's game (no router to give up yet) | `GuestWorld.retired` | `guests125` (`lp.supplier-provider`) |
| `guest.block-entity-rebuilt` | with 1.2.5 mods installed, build a mod's block entity anew from the host's save data, as a chunk load builds it, but the one the guest's open menu or screen works on, by a slot or a field; with none, or for that one, read the data into the one there, where a part its mod makes anew as it reads (BuildCraft's pipe) keeps the world the part before it had | `GuestWorld.rebuilds`, `ShownEntity`, `StandingData` | `testAPartMadeAnewKeepsItsWorld`; `bridge125-host scene=chain` (BuildCraft pipes into a Forestry fermenter) |
| `guest.held-keys` | answer a mod that asks the keyboard for a shift, control or alt key, or the mouse for its wheel, in what a guest does with that guest's own: a Logistics Pipes chassis is turned with shift held, its order screen's count and page with the wheel, and the host answered for its own keyboard and mouse | `GuestInput`, `HeldKeys`, `HostScreens` | `testAHeldKeyIsAskedOfTheGuest`; `guests125` (`lp.chassis.turn`, `lp.request.wheel`) |
| `guest.items-owned` | remove items a joined client's own code drops | `GuestSync.tick` | scene `pipe-items` |
| `guest.entities-owned` | refuse an entity a joined client's own code spawns (a use, an entity's tick): the host runs the same code and sends what it spawned, so a single-player mod's code that spawns on any world showed the guest each entity twice; an entity a host packet is putting in, or one the world retries, and a player, pass | `GuestWorld.refuseSpawn` | coverage Moments `cover-eqex-mango-fix-2`, `cover-claysoldiermodv3-b173-0`, `cover-more-creeps-and-weirdos-mang-1`, `cover-aether-1-7-3-v1-02-3`, `cover-nethercraftv1-9b-2` (the guest sees as many new entities as single player) |
| `guest.left-asleep` | wake a guest that left while it lay in a bed as its file is read, telling no watcher: it is in no world yet, and the error of looking for one refused that guest at every join from then on | `GuestBody.wake` | `guests125 --play=bed` |
| `guest.nothing-saved` | tell no 1.2.5 mod's save handler of a guest's world, which Beta tells to save as the guest leaves and which has no folder: Ender Storage found no file once the guest had used its chest, and the guest could neither leave nor join again | `ForgeEvents.worldSaved` | `testAGuestsWorldSavesNothing` |
| `guest.dead-stays` | let a joined client whose player is dead tell the host every 200 ticks that it is there: it sends no moves once the body is gone, and a minute at the death screen ended the connection for silence | `GuestDeath.stay` | `guests125 --play=death` |
| `guest.own-death` | run a joined client's own player's death code (where mods' player bases hook in) once, on the tick the host's health takes it from alive to dead, as single player runs it at the killing hit; keep the inventory, place, motion and shape the host owns, and show no chat line it says: the host's run says it to the guest (a second "died" line from Good Death Messages) | `GuestDeath` | `testAJoinedClientRunsItsOwnDeathOnceWhenTheHostKillsIt`; headless classic guest `/kill` (Moon Dimension's death hook runs on the guest's client) |
| `time.sync` | send the time at the start of every 20th tick (before the world's tick) and at a login, a respawn and a dimension change, of the player's world | `Guest.sendTime` | `testTimeGoesOutEvery20Ticks`; lockstep `players-actions` (tick 20) |
| `motion.checks` | take a riding guest's move (rider input, y and stance -999) before any check of a place, then the stance, then the place's bounds, in the official server's order | `MoveChecks` | `testARidingMoveIsTakenBeforeTheStanceCheck`; Moment `ride-cart` |
| `health.carried` | send and save a player's health as the protocol's and the player file's short, clamped to its range, so a dead player (a hit past the range: PlayerHelper's `/kill`) stays dead on its client and in its file | `PlayerHealth` | `testADeadPlayersHealthStaysDeadOnTheWireAndInItsFile`; scene `death-kill` |
| `death.completed` | complete a guest's death when a mod's death hook throws: the exception stops at the death, is logged once per origin, and the held items are dropped and the death shown; the dead player drops only its items, as the official server's (no apple for "Notch") | `DeathFaults` | `testAThrowingDeathHookStillCompletesTheDeath`; scenes `death-mob`, `death-kill` |
| `respawn.entity-id` | give a respawned player the entity id it had, as the official server does and the guest's client assumes, and drop the old player's view without the new one's | `Logins` | scene `respawn-knockback` |
| `spawn.protection` | protect a dedicated host's spawn as the official server | `SpawnProtection` | `testSpawnProtectionMatchesTheOfficialServer` |
| `faults.isolated` | fail only the throwing mod call, tried again at the next tick, then after 100 ticks | `ModFaults` | scene `engine-place` |
| `side-split.muted-replay` | replay a mixed tick hook per guest with the world muted | `GuestReplay` | `testAHookMixingPlayerAndWorldIsReplayedForEachGuest` |
| `lan.announce` | announce in the format later games' LAN lists read | `HostWire.announcement` | `testLanAnnouncementMatchesItsFormat` |
| `dedicated.server-tick` | load and tick a dedicated host's world as the official server: its start region (taken at the head of the client's own terrain warm-up, so a mod that replaces the world's opening, BetterScreenshots, still gets it), no world tick at the host's start, then each tick what mods start with it (`hosting.tick-start`), the world's tick, its lighting (none between ticks) and its entities, and none of the client's own work (texture animation, particles, display ticks) | `DedicatedHost` | lockstep `arrow-explosion`; mixed host probe (625 start chunks with StationAPI's BetterScreenshots, was 289) |
| `dedicated.no-own-player` | keep a dedicated host's own player out of the world: out of its lists and chunks before every tick, and again after a save that lent it the players' first slot; it hands back the entity id it took, so ids number entities as the official server's do | `DedicatedHost.withdraw` | lockstep `arrow-explosion` (world `entities`, `rng`) |
| `dedicated.mob-settings` | play at the official server's difficulty (easy with `spawn-monsters` on, else peaceful); with `spawn-animals` off, kill an animal or water mob at its own update in the world's entity loop (one spawned in the loop dies that tick), a loaded one too, as the official server does; monsters die by themselves on peaceful | `DedicatedHost.cull` | lockstep `mp-blocks-fire-tail` (tick 22) |
| `dedicated.no-sound` | start no sound system on a dedicated host, whatever its options ask for: it has no audio device, and one in a folder with no `options.txt` stopped as its world opened | `SilentSound` | play `free`, whose hosts start with sound on |
| `dedicated.rest` | rest a dedicated host between ticks until the next is due: the game's frame loop drew nothing without a pause, and one processor core was busy with no one playing | `SilentSound.restUntilTick` | the `tick=` of the host's own load line: 49 ms with no guest before, the tick's own work since |
| `dedicated.solid-leaves` | keep a dedicated host's leaves solid, as the official server's: its graphics are fast, so the client's fancy setting does not make them see-through and stop weather snow settling on trees | `DedicatedHost` | lockstep `mp-nether-weather-cave-tail` (tick 28: snow at (-105, 66, -109) on leaves) |
| `players.pvp` | with `pvp` off run a guest's hit on a player as the official server (its damage statistic, its item's wear), and have a guest refuse a player's hit and an arrow a player shot; the player answers PvP from the server's setting, as the official player, so a hit between players calls the wolves of both with it on | `GuestBody` | lockstep `mp-player-sleep-world-tail` (tick 14: `statistic id=2020 amount=2`) |
| `players.use-entity` | take a guest's attack or use of an entity only when its player can see the entity (a clear line from its eyes) and stands within 6 blocks, as the official server | `GuestActions` | lockstep `mp-mobs-wolves-tail` (tick 51: saddle on a pig out of sight) |
| `players.use-block` | take a guest's use of a block as the official server: not while a place sent to it waits for its echo, and only within 8 blocks of its feet; the block and its neighbour go back either way | `GuestActions` | lockstep `mp-player-sleep-world-tail` (tick 54: the bed refused after a correction) |
| `players.swing` | swing a guest's arm as the official player: only when it is not swinging yet (a swing lasts eight of its own ticks), then show it to its watchers, for the guest's own swing and for one the game or a mod makes on the host (a fishing rod's cast) | `GuestBody` | lockstep `mp-fishing-boats-proj-tail` (tick 35: `animation id=18 anim=1`) |
| `dimensions.portal-order` | travel a guest through a portal as the official player: its trip comes at the end of its own tick, after its chunk; then the respawn, the old square unloaded chunk by chunk, the new square announced, the place, the time and the inventory | `Realms.moved`, `Guest.afterMoveTick` | lockstep `mp-nether-edges` (tick 120: packet 1 -> 885) |
| `dimensions.portal-menu` | close the menu a guest has open on each tick its player stands in a portal (with `allow-nether` on), after its chunk and before its trip, as the official player | `GuestBody` | lockstep `mp-blocks-fire-redstone-tail4` (tick 88: `close-window window=1`), `mp-nether-weather-cave-tail` (tick 40) |
| `dimensions.tick-order` | tick the host's other worlds (the Nether) before the guests' packets, as the official server ticks every world before its network work, so a guest arriving in a world does not get changes made before it came; mods hear of each such tick (`hosting.world-tick`) | `Host` | lockstep `mp-world-sleep-fish-tail2` (tick 263: no nether `multi-block` for the arriving guest) |
| `dimensions.nether-start` | open a dedicated host's Nether (with `allow-nether` on) with its overworld, prepare its start region as the official server (a 196-block radius around its spawn) and tick it every tick, with nobody in it too; it is never closed | `Realms` | lockstep `mp-nether-weather-cave-tail` PASS; `mp-nether-edges` (the Nether's generator matches the official one through tick 120) |
| `dimensions.lighting` | light a dedicated host's other worlds as the official server lights each of its worlds: after the world's tick, before its entities, and each start-region chunk of the Nether before the next; the changes the lighting marks reach the guests watching them | `Realms` | lockstep `mp-nether-edges` (tick 121: the Nether's light changes) |
| `weather.changes` | tell every guest, in any world, when a world's rain starts or stops in its tick, as the official server's weather tick does (a guest's client does not run the weather of a multiplayer world) | `Weather` | lockstep `mp-boats-fishing-sleep` (tick 81: `game-state reason=2`) |
| `entities.teleport-snap` | when the tracker sends an entity's teleport (a move too far for a byte, or 400 ticks since the last one), set the entity's own place to the 1/32 place it sent, as the official tracker does to its fields; a mod's entity keeps its place, as the official tracker has none of them and its machine reads it: a BuildCraft pump's tube went a step too low once its entity had stood 400 ticks | `TrackedEntity` | lockstep `mp-rare-wolf-creeper` (tick 408: `move id=52`, no look) |
| `entities.sleeper-spawn` | show a sleeping player to a new watcher as the official tracker: after its spawn and equipment, its sleep at its own block | `EntityViews` | lockstep `mp-player-sleep-world-tail` (tick 140: `sleep id=17` after the spawn) |
| `players.dead-motion` | run a dead guest's living update as the official dead player's: its motion still takes its physics (friction and gravity) with each move, with no pickups, so the velocity its watchers get after a deadly hit is the official one | `GuestPlayer` | lockstep `mp-difficulty-easy` (tick 224: `velocity id=13 x=-3150 y=-627`) |
| `players.move-tick` | run a guest's own tick (its living update: pickups, portals, the blocks it stands in) only when one of its moves arrives, as the official server's player ticks only in its move handler; the world's tick runs only its menus and equipment. A frozen client sends no move, so its player picks nothing up while it is frozen; the moves after it resumes take what the player reaches, and their collects queue behind the packets the host sent during the freeze, so the client sees those pickups together once it has read the backlog (a freeze of 30 s ends the connection, as the official server's read timeout does) | `GuestPlayer` | gap |
| `items.pickup-once` | send a pickup's collect once and in the official player's order: inside a guest's muted living replay, the player's touch of each entity around it (an item, an arrow, a slime) is the world's own work, kept in its loop's order, and the touch after the replay then does not run; a pickup elsewhere in the replay that the replay discards (an arrow) sends none, and a hit there from an entity is not taken | `GuestReplay` | lockstep `mp-piston-moving-window` (tick 68: one `collect item=18 collector=5`), `mp-fishing-boats-proj-tail` (tick 171: arrow 93 before item 95) |
| `players.sleep-move` | take a sleeping guest's move as the official server: its own tick, then it stays where it lies with its own look (the packet's place and look are not taken), then it is updated in its world; its chunk square does not follow it while it sleeps | `GuestMotion` | lockstep `players-actions` (tick 162: `move id=5 dy=0`) |
| `vehicles.rider-tick` | tick a vehicle a guest rides as the official server: not in the world's tick, but in that guest's riding move, after the guest's own tick, then place the rider (once before the guest's tick and once after the vehicle's), then update the rider in its world (its riding tick turns it with the vehicle) | `HostAdapter` | lockstep `mp-minecart-collisions` (28 -> 408), `mp-rare-boat-steer` (34 -> 62) |
| `items.maps` | send each map a guest carries as the official player's tick does: after its living update and before its chunks, one update per map while at most two chunks wait, its markers when they changed (every fifth try) else its next dirty column | `GuestMaps` | lockstep `mp-pvp-wolves-handoff` (map packets as the official, tick 29) |
| `guests.quit` | take a guest's quit or its connection's error as the official server: the packets already read that tick still run, then every player, the leaving one too, reads that it left, its player leaves the world, then it is off the players a broadcast reaches; the world's next tick and the trackers still write to it until its connection closes in the next tick's network work, and when the world drops its player it stops watching before its watchers lose it; a player that leaves dead or riding a live vehicle is never dropped by the official world, so it keeps watching what it watched (its packets go nowhere) and its own packets are no longer taken | `Logins` | lockstep `mp-rare-boat-steer` PASS (tick 62: `chat text=§ebob_left_the_game.` before the dismount) |
| `guests.quit-line` | log a playing guest that leaves as the official server: `<name> lost connection: <reason>` for a quit or a lost connection, with the connection's reason, and no line for a kick (from the console, a second login of its name, a packet error, a move check) | `QuitLine` | `HostTests.testAKickedPlayerLeavesWithNoConsoleLine`; the official server and the host host probed alike (a console kick, a second login and a quit) |
| `guests.login-first` | tick the connections still logging in before the players' connections, as the official server, so a join reaches every player before what the players' own packets send that tick | `Host` | lockstep `mp-console-admin-tail` (tick 82: `chat text=§estranger_joined_the_game.` before a chunk) |
| `guests.built-before-read` | read nothing from a guest's connection until the connection is built, mods' code at the end of its constructor included: the official server builds it as it accepts, before the guest's first packet arrives, and the host builds it on its game thread a tick later, so a mod that replaces the connection's queues there (Mini Multiplayer Patches) would drop the waiting handshake and the login would stall with neither side sending | `HeldSocket` | `HostTests.testAGuestsFirstPacketWaitsUntilItsConnectionIsBuilt`; StationAPI pack host and guest joins |
| `guests.packet-error` | end a guest whose packet's handling failed as the official network loop ends it: the line `Failed to handle packet: <error>` at `WARNING` and the kick `Internal server error` (a player's line before the kick, a waiting login's after it), never stopping another guest's handling | `Guest` | `HostTests.testAClickPastTheMenusSlotsFailsBeforeTheMenuRuns` (the click it serves); gap for the loop itself |
| `host.count-snapshot` | walk copies of the world's player, block entity and entity lists in the host's own item count around a guest's click (a check the official server does not make): a mod's inventory read there may add to a list, and the count never ends a guest; the block entity sync, its descriptions and field checks, and the trackers' first fill read copies too; each stack counted once by identity (a multiblock's blocks, a Railcraft coke oven's 26, show their master's one inventory) | `ListSnapshot` | `HostTests.testTheHostsItemCountWalksACopyOfTheWorldsLists`; mixed host bots (a pit-building bot kicked with `Internal server error`, `ConcurrentModificationException` in `Conservation.totals`) |
| `dig.client-break` | as the official server: drop a dig start or finish out of reach without an answer, and send the block back to a client that broke it on its own (status 3) when it is within 16 blocks | `GuestActions` | lockstep `mp-console-admin-tail` (tick 170: `block x=-188 y=74 z=21 id=18`) |
| `dig.fire-fizz` | put out a fire a guest's dig start hits as the official server's start does, with no player, so its fizz reaches every player near it, the digger too | `GuestActions` | lockstep `mp-world-sleep-fish-tail2` (tick 72: `world-event event=1004` to client 1) |
| `dig.late-break` | keep a dig finished too early as the official player's dig manager: the first one and its start tick only, kept across later digs, with the dig's place kept after a finish (a second finish there counts), and checked in the world's tick at the start of the host's tick, so the block breaks on the official tick | `GuestActions` | lockstep `mp-blocks-tail3` (tick 329: no gravel harvest) |
| `dig.era125-speed` | reckon a guest's dig of a 1.2.5 mod's block by Forge's tools, levels and the mod's own answers, as that guest's client does (site `hosting.mining-speed`); any other block as the official server | `GuestActions`, `Digs` | `testAGuestsMiningAsksForgesTools`; `guests125 rp.play.digging` |
| `signs.edit-once` | let a sign be edited once, as the official server: editable when placed, not when read from a save; a later edit is refused and logged | `Signs` | lockstep `mp-console-admin-tail` (tick 174: the second edit sends nothing) |
| `dedicated.stop` | stop a dedicated host as the official server: no kick, the tick the stop came in ends, then the players and the worlds are saved and the process exits | `Host` | lockstep `mp-console-admin-tail` (tick 186: no `disconnect` after `stop`) |
| `world.explosion` | break an explosion's blocks as the official server (a dedicated host draws no particles) and send it to each guest within 64 blocks, its cells in the order of the explosion's own set, with no host sound | `HostExplosions` | lockstep `arrow-explosion`, `mp-mobs-wolves-tail` (tick 212: cell order) |
| `commands.queue` | run an operator guest's command with the console's at the end of the tick, after the trackers, as the official server queues it | `HostConsole.later` | lockstep `players-actions` (tick 8) |
| `blocks.changes` | batch a tick's block changes per chunk as the official player manager: its first ten distinct blocks and the box of every change, sent as one block, a list, or the box as chunk data with its height rounded out to even rows; a game block's redraw is no change; a chunk the host loads for a guest's square keeps its load's changes in its data, not as changes; a change is kept only while a guest watches its chunk, and when the last watcher lets the chunk go its changes not yet sent go with it, as the official chunk watcher | `ChangedBlocks` | lockstep `players-actions` (ticks 4 and 9) |
| `blocks.event-after` | send a block event (a piston, a note block) to guests once the block's own work ran, as the official server | `WorldChanges` | lockstep `mp-blocks-redstone-tail2` (tick 271) |
| `entities.tracking` | track an entity from the moment it joins the world, in the official tracker's hash order: its watchers at once and when it or a guest moved 4 blocks, by the last place sent (its 1/32 units divided by 32 as integers, toward zero) and a range of at most the view distance less one chunk; synced data by the game's own change flags; a player's equipment from its world tick, by stack identity | `EntityViews` | lockstep `players-actions` (ticks 3, 4 and 153) |
| `health.sync` | send a guest's health when it changed, after its move's tick and chunk data | `Guest.afterMoveTick` | lockstep `players-actions` (tick 5) |
| `mods.local-player` | answer a mod entity's read of the game's own player, outside a guest's action, with the real player nearest that entity, as single player has only that one | `ModLocalPlayer`, `NearestPlayer` | `testAModEntitysReadOfTheGamesPlayerAsksForTheNearest`; coverage More Creeps Moment 1 |
| `mods.player-eye-y` | answer a mod's read of a guest player's y at its eyes, its eye offset (`yOffset`) as 1.62, its height on a mount as 1.12 and its eye height as 0.12, as single player's player keeps them, so `y - offset` is its feet and `y + eye height` its view, and let the game's methods that answer a mod from them (its position, a ray it casts, a distance) find it so (`ModPlayerSight`); the game's own code reads the official server's feet, no offset and eyes 1.62 above the feet. A mod class is found as it loads, in runtime names, by the class or member names it reads (a living entity's or a player's y too; a jar-mod's or a 1.2.5 mod's archive keeps names of its own): jar-mods, ModLoader, Forge 1.2.5 and Fabric mods alike, as for `mods.local-player` and the replay's network world test | `ModPlayerY`, `NetworkWorldTest.register` | `testAModsReadOfAGuestsYIsAtItsEyes`, `testAModReadsAGuestsEyeHeightAsSinglePlayers`, `testAModAsksTheGameOfAGuestAsOfSinglePlayers`, `testAModsNetworkWorldTestIsFoundInTheClassAsItLoads`; coverage Moments cover-portal-gun-0, cover-nethercraftv1-9b-2 (slime egg) |
| `guest.mod-place` | tell a guest its place, once, when a mod's code on the host took its player a block or more from where its own moves and the host's placements had it (a setter, or a write of its fields; in the world's tick, a use, a key, or its own tick), and count its moves again from the echo; less than a block stays the client's word, so a mod's push each tick is no placement each tick. A player that rides or sleeps is not looked at. Without it the host's player stood at the far teleporter and the client at the near one | `GuestMotion.movedByMod`, `KnownPlace` | `testAGuestAModMovedIsToldItsPlaceOnce`; guests125 `ic2.teleporter` |
| `players.own-mod-files` | give each guest its own copy of a file a mod's player base (PlayerAPI) keeps in the world's folder for "the player": `player-mods/<name>/<file>`. Single player has one player, so the Aether keeps the worn accessories in `aether.dat` and MangoTweaks the crafting grid in `mangotweaks.dat`; on a host each player's save wrote over the one before, and a guest came back without its accessories or with another guest's. The host's own player and single player keep the world's file. A guest with no file of its own starts without one. As a guest leaves, the mods' save code runs once more after the host takes its player out of the world, which makes the Aether write an empty file; a respawn before the dead body went runs the mods' code for a removed player first, as single player does | `PlayerOwnFiles`, `PlayerFiles.own`, `PlayerFiles.left`, `Logins.respawn` | `testAPlayerBasesFileInTheWorldIsEachGuestsOwn`; rendered mixed runs |
| `entities.tracker-pass` | run the tracker's tick over a copy of the tracked entities, in the set's order: an entity that joins while the pass runs (a mod's code run by a spawn or a move) is tracked from its join and updated from the next tick, and the pass never fails | `EntityViews` | mixed host bots, six on the hub (the host crashed with `ConcurrentModificationException` in `EntityViews.tick`); gap for a unit test |
| `entities.tick-thread` | track an entity a mod adds to the world, or takes out, from a thread of its own on the next tick, on the tick's thread, logging the first of each class with the thread's name; read the world's entity list over two copies (rule `host.count-snapshot`), so another thread's change mid-read neither fails the tick nor drops a live entity | `TickThread` | two long mixed runs (the host stopped at world time 20175: `ConcurrentModificationException` reading `world.entities` in `EntityViews.tick`); gap for a unit test |
| `entities.riders` | tell no guest who rides what, as the official tracker never does; a guest that mounts learns its own ride alone. `host.show_riders` turns the Beta fix on | `EntityViews`, `GuestPlayer.startRiding` | lockstep `mp-minecarts-rails`, `mp-mobs-wolves-tail`, `mp-vehicles-mobs-tail2`, `mp-nether-edges` |
| `menus.close-invalid` | close a window the guest can no longer use (its block or minecart gone, out of reach) in the guest's own tick, after the world's, by that window's id | `GuestBody.closeInvalidMenu` | lockstep `mp-vehicles-mobs-tail2` (tick 77) |
| `commands.guest-original` | send a guest's unqualified command to the `[command_owners]` pin, else a plugin, else the official server's built-in, else a mod; the host's own player keeps single player's mod first | `CommandRoutes.winner` | `testAGuestGetsThePluginThenTheBuiltInBeforeAMod` |
| `commands.kept-out` | answer `give` for a number the loader keeps out of the game (a block or item of 1.2.5's own) as for one that is no item | `ConsoleCommands` | play `free`, whose guests must never hold one |
| `commands.mod-move` | when a mod's command run for a guest (single player's teleport command, PlayerHelper's `tele`) moved the guest's player, tell the guest its place as the official server's teleport does; its moves count again from the echo. Without it the guest's next move came from its old place and was kicked for moving too quickly | `HostCommands.player` | mixed host probe (`moved too quickly` kicks after `/playerhelper:tele`); gap for a unit test |
| `client.game-dir` | make the launcher's `--gameDir` the folder a client's game and mods use (`Minecraft.getWorkingDirectory`), not the OS default (`%APPDATA%/.minecraft` on Windows) nor the working directory (Fabric's game directory once the game starts); read at boot | `HostAdapter` | owner's MultiMC guest on Windows (IDResolver read another install's ids); lockstep (host started outside its game folder) |
| `keep-alive.quiet` | send a keep-alive only to a guest that got no packet for 20 ticks | `Guest` | lockstep `players-actions` (tick 20) |
| `guest.server-player` | give a guest's player the official server's player's body: its y is its feet (it keeps none of the client's eye offset), its eyes 1.62 above them, its motion and its ground its own physics' between moves (the next move's checks read them: no sneak edge on a player that is falling); it has no push out of a block it stands in (the client player's own); it has no step height (its own physics and a move check climb nothing by themselves) | `GuestPlayer` | lockstep `players-actions` (ticks 3 and 76), `mp-blocks-fire-redstone-tail4` (tick 6) |
| `players.step-kept` | keep a guest's step on a block inside its muted living replay as the world's own work: the block's step (farmland it tramples, the crops that break on it) draws the world's random and keeps its writes and drops, as the official server's player's update does | `GuestReplay` | lockstep `mp-blocks-fire-redstone-tail4` (tick 125: two trample draws) |
| `stats.sync` | send each statistic a guest's player gains that its client does not count itself, in steps of at most 100 | `GuestBody.stat` | lockstep `players-actions` (tick 76) |
| `chat.translated` | translate a message the game addresses to a guest's player, as the official server does | `GuestPlayer.addMessage` | lockstep `mp-blocks-redstone-tail2` |
| `files.one-folder` | keep a dedicated host's lists and `server.log` in the folder of the `server.properties` it reads | `HostSettings` | lockstep (every case: `ops.txt` beside `server.properties`) |
| `console.startup` | print the official server's startup lines a server panel waits for (`Starting minecraft server version Beta 1.7.3`, `Done (`) | `HostNet` | protocol smokes through `gold-server` |
| `whitelist.at-start` | enforce the white list the host started with; `whitelist on` and `off` write the setting for the next start, unless `host.whitelist_live` | `AccessLists.whitelist` | lockstep `mp-console-admin-tail` |
| `motion.wrong` | check a guest's move from its last place after its tick, as the official server: over 10 blocks kicks (`You moved too quickly :( (Hacking?)`); a move that ends over a quarter block sideways off the place sent, or inside a block, from a free place, sends it back; each placement resets the player's step offset, as the official placement does, so a step onto a slab does not lift the check of the place sent | `GuestMotion.refused` | lockstep `mp-blocks-tail3` (tick 14), `players-actions` (tick 209) |
| `chunks.kept-by-mod` | on a dedicated host, ask a 1.2.5 mod's chunk load handlers before a chunk the last guest left unloads, keep it while one says so, asked again every 100 ticks, and let them add loaded chunks to those the world ticks at random: Railcraft's world anchor kept nothing, and the machines beside it stood still once everyone had left | `KeptChunks` | `guests125 --play=anchor` |
| `chunks.residency` | keep a dedicated host's chunks as the official server: a chunk a square takes in is loaded; one the last square lets go is unloaded (outside 128 blocks of the spawn), up to 100 a tick; one nobody loaded reads as the empty chunk, and the host's own loads hold only for the thread that makes them (a mod's own thread reads the empty chunk even then) | `ChunkResidency` | lockstep `mp-chunk-reload` |
| `mods.hidden-stacks` | compare each stack How Many Items makes for its item list with the hidden stacks of its item and damage only: walking the whole list held a three-pack guest's first screen for over half a minute, and its host dropped it | `HiddenStacks` | `testHowManyItemsComparesAStackWithHiddenOnesOfItsKind` |
| `chunks.edge-ticks` | hold a mod block's random tick on a dedicated host while a chunk within 8 blocks of it is not loaded, as the game holds its scheduled ticks: the mod may use the neighbour it just set, which the empty chunk lost (Better Than Wolves' cement stopped the world); the game's own blocks tick there as on the official server | `EdgeTicks` | `testAModBlocksRandomTickAsksForTheChunksAroundIt` |
| `dedicated.closed-world` | stop a dedicated host (exit code 3) whose world closed under it: a mod that takes a crash back to the title left a host with no world, deaf to `stop` | `DedicatedHost` | `MixedHostAcceptance.java closed-world` |
| `start.before-title` | open a dedicated host's world only once the game's start has ended, with the 1.2.5 mods' blocks in: beside a mod that runs the game inside the title screen (BetaTweaks), the bridge ends the start before that screen opens (docs/resolver/start.md, "The start's end") | `StartSite`, `DedicatedHost.begun` | full silver host (Thaumcraft's first tick; it stopped there) |
| `menus.open-order` | open a menu as the official server: its whole window and the cursor, then each stack it holds once more as single slots, then a furnace's three bars; a window sent again (a refused click) leaves the record of single slots as it was, so the next pass echoes what changed | `GuestMenus.listen`, `GuestMenus.openFurnace` | lockstep `mp-blocks-containers-world` (tick 56) |
| `menus.wide-data` | send a menu's number a short does not hold on the side channel, whole: a single-player mod gives its menu an int (IC2's BatBox showed -25536 for 40000) | `MenuData` | `WireFormatTests`; rendered mixed guest (BatBox) |
| `menus.host-screen` | keep the screen a guest's action opens when a 1.2.5 mod's, give it the guest's clicks and keys, and run its closing code as the guest's menu closes: a Logistics supplier pipe waits while its screen is open and waited for good; drop the message the guest's screen sends for an act the host's did | `HostScreens` | `testAScreensMessageIsDroppedOnlyForAnInputTheHostReplayed`; `guests125` (`lp.supplier-provider`, `--play=screens`) |
| `menus.host-screen-drawn` | before each input given to the host's copy of a guest's 1.2.5 screen, and before its closing code, draw that copy once with the guest's mouse, masked on a host with a window: Logistics Pipes' order screen picks its item, and BuildCraft's assembly table its recipes, only as they draw, so a guest's order and choice were lost | `HostScreens` | `guests125` (`lp.request.order`, `bc.assembly.screen`) |
| `menus.stack-data` | send what a stack carries beyond item, count and damage behind each slot or window packet that holds it, and a slot whose stack changed only in that: a guest's bees had no genes, its backpack opened empty; what the guest's own act changed in that alone goes out too, without the stack: single player's client is the only one that writes what lies in Forestry's beealyzer into it | `StackData` | `WireFormatTests`; `guests125` (`forestry.apiary.offspring`) |
| `menus.update-isolated` | let a mod menu's own part of the look for changes fail alone, logged once: single player never takes that look at a machine, and five of ThaumCraft's machines fail in it, which put each guest that opened one out of the world. The game's own part for the slots follows it, which others leave out: a slot emptied in the tick it was filled went on showing its stack | `MenuUpdates` | `guests125 --play=screens` |
| `menus.close-isolated` | close a guest's menu, and its screen on the guest, whatever the mod's closing code does: the error is logged once, what the cursor holds falls to the ground, also where the mod's code leaves it, and the guest plays on. A guest that died with Forestry's letter open was put out of the world, and the menu, closed once more as it left, stopped the host | `MenuUpdates.close`, `HostScreens.removed` | `guests125 --play=death` |
| `menus.screen-alone` | tell a guest of a 1.2.5 mod's screen without a menu that its action opened on the host, so its client runs the action again as single player does, unless it has the screen open: ThaumCraft's generator opened for the host alone | `HostScreens.tellAlone` | `guests125 --play=screens` |
| `menus.block-gone` | close a mod's menu once its block's block entity is another or none, and take no click in it before: in single player nobody digs a machine out under its own screen, and many 1.2.5 menus always answer that they may stay, so one guest's open menu went on giving what another's digging had dropped | `MenuBlock` | `guests125 --play=machines` |
| `menus.pending-first` | with 1.2.5 mods installed, send what changed in a guest's menu since the last look before its use or click runs, whose own changes are not echoed (`menus.use-echo`): an item picked up or a machine's product in the tick of a click never showed, on the official server too | `GuestMenus.tellPending` | `guests125 --play=machines` |
| `menus.crossed-move` | with 1.2.5 mods installed, answer a stack moved with shift with the whole menu when the host told of a slot in the same tick, or within ten ticks of one the move changed: the message arrived after the move the guest had shown already, and the stack was there on the host and not on the guest's screen | `SlotsInFlight` | `testAMoveThatCrossesASlotsMessageIsFoundOut`; `guests125` free play |
| `menus.use-echo` | after a guest's use (an item, a block) or an accepted click, echo none of the slot or cursor changes its client predicted; after a use, send the held stack only when it is not the one the client said it held | `GuestActions.use` | lockstep `players-actions` (ticks 96 and 110) |
| `menus.mod-screen` | take the menu a mod's own container screen holds (a screen that is not a menu screen, keeping its menu in a field and making it the player's as it opens, as Forestry's machines do) as the guest's menu when the screen opens during the guest's action | `GuestMenus.captured` | `MixedHostAcceptance bridge125-host <Forestry> scene=forestry` |
| `menus.forge-open` | carry a Forge 1.2.5 menu (a mod's `openGui(mod, id, world, x, y, z)` on the host) to the guest as 1.2.5's server carries it: the mod, the menu id and the place in the menu message, with which the guest's own handler builds the screen before any replay of the guest's action; a replay cannot pass a mod's check of what only the host knows (Railcraft's coke oven asks for its multiblock's master) | `ForgeMenus` | mixed host probe (the guest opens `GuiCokeOven` as single player does) |
| `menus.screen-slots` | build each vanilla menu a guest opens (chest, crafting table, furnace, dispenser) through its menu screen, as the guest's client builds it when the open arrives, so slots a mod adds while a menu screen is built (Tam's Backpacks' 18 backpack slots) are on both sides | `GuestMenus` | mixed guest clicking each of its furnace's 57 slots, then smelting |
| `menus.click-range` | fail a click with button 0 or 1 at a slot index its menu lacks (other than -999, outside the window) as a packet error (`guests.packet-error`) before the game's menu code runs, as the official menu fails reading its slot list there | `ClickRange` | `HostTests.testAClickPastTheMenusSlotsFailsBeforeTheMenuRuns` |
| `dig.harvest-echo` | send a guest the block it dug out as soon as its dig breaks it (a dig start only when it breaks at once; a click that only changes the block, a redstone ore lighting, goes out with the tick's changes), then once more when the finished dig left a block that is not air (ice left water), and its break effect only to the others nearby | `GuestActions` | lockstep `players-actions` (tick 103) |
| `time.command` | set or add the time in every world with its scheduled ticks moved by the same jump, as the official server's time command | `ConsoleCommands` | lockstep `players-actions` (tick 150) |

Scenes are Worldline twin scenes, listed in Worldline's `docs/reference/twin-sessions.md`
(Regression index).

## Citing a rule in a fix

A `fix` commit that touches the host (`src/multiplayer`, `src/mods/wideids`,
`src/core/java/lazuria/core/net`, or a `host`, `guest` or `wideids` scope) names the rule it
restores and the guard that proves it, as trailers in the body:

```text
fix(host): send a block entity's state flip on its tick

Restores: block-entities.fields
Guard: twin:engine-stroke
```

`Restores:` is a rule id from the table above, or `twin:<scene>` for a parity row the table does not
have yet. `Guard:` names the test or scene. The `commit-msg` hook and the gate refuse a host fix
without both (`[host_fixes]` in `docs/architecture/discipline.toml`). A fix whose rule is missing here
adds the row in the same commit.
