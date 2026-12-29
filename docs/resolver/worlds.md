# Worlds

## Dimensions

A saved world names its dimension by a number. A classic pack's dimension API
(Shockah's `DimensionBase`, which its World copy asks for the provider) and
StationAPI's dimension registry both answer "which provider has number n".
The owner of each number decides:

| Number | Owner | Who opens it |
| --- | --- | --- |
| held by a StationAPI mod (a registry name outside `minecraft:`) | stationapi | StationAPI's provider |
| held by a classic `DimensionBase` other than the Overworld and the Nether | classic | the jar-mod World's own choice |
| the game's (0, -1; StationAPI's unused Skylands 1) | the World a jar-mod replaced | that World's own choice, as without StationAPI |

**A number both a StationAPI mod and a classic dimension claim is a named
conflict (`ids.conflict dimension <n>`), not one opened as the other.** The
record lists each mod dimension (`dimension <n> <name>`, classic ones as
`modloader:<class>`), so guests compare them with the other ids; a world
opening a contested number stops with the same conflict. The dimension lines
are recorded where the game's start ends (below), once StationAPI registered
its dimensions. The loader does not touch StationAPI's dimension registry
before: a registry loaded by then is frozen empty with the others, and
StationAPI could no longer register the game's dimensions.

In the World copy, the loader puts the game's choice back in front of the
copy's own (`DimensionChoice`): StationAPI's mixins find the game's test and
lookup there, and the provider they give stands only when `DimensionOwners`
says the number is a StationAPI mod's. The copy's read of the number goes
through a method of its own, so StationAPI's redirect of that read never feeds
`DimensionBase` its "registered" answer instead of the number.

Not built: StationAPI numbering its mods' dimensions around the classic ones
(today a shared number is the conflict above), and travel. A portal of one
API into the other's dimension, and the jar-mod's respawn in a StationAPI dimension,
still ask only their own API.

## Guest worlds

A StationAPI build already using the loader's intermediary names needs the same
guest chunks, registry numbers and block states as one remapped at launch. The
adapter looks for the registry interface itself, including inside a nested
module. A mod that only mentions the interface leaves those handlers off.

**A guest's world is StationAPI's, as on StationAPI's own server.** StationAPI
takes a server that does not greet it for one without StationAPI and gives its
client the game's chunks. Those hold no block state, and none of the mixins
StationAPI's mods put on StationAPI's chunk runs there: NyaLib and Catalyst tell
a new block entity its block from such a mixin, so RetroStorage's advanced
assembler opened with 27 slots on the host and 9 on the guest, whose game
stopped on the first slot it lacked. Once a guest took its host's StationAPI
numbering, the worlds of that connection get StationAPI's chunks
(`GuestWorlds`, rule `blocks.guest-chunks`). The host's chunk packets stay the
original ones; the guest writes their bytes into StationAPI's sections, each
wide id whole, with no block callback (`GuestChunks`).

**The states travel behind the block packets.** The original packets carry a
number and metadata per block. Behind each, the host sends the StationAPI block
states of its region that are not their block's default, and the guest writes
them (`GuestStates`, rule `blocks.states`,
[host-states.format](../../src/multiplayer/formats/host-states.format)).

A broken block's event is written with StationAPI's widths on both sides, 28
bits of number; the guest reads it so too, where it took the low 8 bits for a
host without StationAPI and played another block's particles and sound.

A mod that asks StationAPI for the server's mods reads an empty list on such a
connection (`GuestWorlds.hostMods`, rule `packets.host-mods`), where StationAPI
has null for a server that does not greet it. Release Tweaks asks at each use
of a block, whether to send a placement packet of its own, and ended the game
on the null. The host runs the client game and lacks the server half such a
packet goes to, so "none" is the answer that makes the mod send the game's own
packet. A server that is no loader host keeps StationAPI's answer.

## Block storage

**One block store per world: with StationAPI installed, its flattened chunks
hold every block id.** Classic wide ids (a classic pack's, up to 16 bits) are
reserved in StationAPI's numbering (above), so they live in the same store. A
jar-mod's own wide-id read of a chunk (`MangoBlockIds.blockId(chunk, index)`:
the chunk's byte plus the jar-mod's `upperBlocks` byte) is put back to the game's
read, `chunk.blocks[index] & 255`, where StationAPI's mixins redirect it to
its store (`ChunkReads`). The jar-mod's `upperBlocks` stays empty in such a world.

A jar-mod chunk generator may fill a new chunk's own arrays instead of the
array it made the chunk with (NetherCraft's Nether writes `chunk.blocks` and
the jar-mod's `chunk.upperBlocks`). StationAPI makes each new chunk a flattened one,
which has neither array. The generator's reads of them get the array it made
the chunk with, and a high byte array of the loader's; when the generator
returns the chunk, its blocks go into StationAPI's store, a wide id by its full
number (`ChunkWrites`). A chunk with its own arrays keeps them.

**Slot 0 of the game's block table holds StationAPI's air.** StationAPI's
flattened chunks look the air up there whenever a block is set to 0. A classic
mod's store of null there (Single Player Commands empties it as a player
starts) is taken out of the mod's code (`ClassicAir`).

**A classic mod's block read under a chunk stops as on Beta.** Beta's chunk
throws for a height under 0 (a negative index of its block array); StationAPI's
flattened chunk answers air. Millenaire scans a village's columns up to 127 with
a byte that wraps to -128: on Beta the exception ends the scan and the village
is given up, with air the scan never ended and a new world never opened. The
reads in classic mods' code check the height first (`ClassicDepth`);
StationAPI's own mods keep its answer.

Not built: carrying a classic world saved without StationAPI into
StationAPI's store. Its high bytes are under the jar-mod's own chunk tag, which
StationAPI's conversion does not read.

## Saved creatures

A More Creeps thief keeps a copy of just the stolen count. Sharing the
remainder with the player would let later edits change the loot. The copy
travels through the game's stack writer under `LazuriaStolen` and returns
through the thief's full stack drop, including damage and extra tags.
An older save without the key gives it nothing (`ThiefPatch`).

A swarm bee writes its speed, turn, angle, life, counter and two flags
when the game saves it. Reading from the fresh tag instead zeroed them
during play. The parent still reads and writes its own part. An old save
without life leaves the bee's initial values alone (`SwarmPatch`).

## Classic animals

**A classic mod's animal answers a player's click itself.** Better Than Modern
redirects the player's click on any animal to its feeding, which never asks the
animal's own answer. Its pack has the game's animals; a classic pack and the 1.2.5
mods bring animals a player rides, opens or feeds, and none of them answered:
the travelling trunk of Thaumcraft stayed shut. Where the clicked animal's
class, or a classic one it extends, has an answer of its own, the click goes to
it (`ClassicAnimals`, rule `entities.classic-animals`). An answer that ends in
the game animal's still reaches the feeding there. The game's animals and
StationAPI mods' stay Better Than Modern's, as in its own pack.
