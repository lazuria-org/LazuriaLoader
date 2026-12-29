# The resolver

One host can carry mods from three ecosystems at once: classic jar-mods and
ModLoader, ModLoaderMP and Forge mods, StationAPI mods and 1.2.5 mods through
`bridge-1.2.5`. Each ecosystem assumes it owns the game: its own block and item ids, its own copy of a game
class, its own answer to "how hard is this block". The resolver is the step
that settles those claims before the game starts, and says how it settled each.

This page is the design and its state. Rules a change must keep are in bold.

## What it decides

The resolver runs at launch, before Fabric starts and
before the first game class loads. It reads every installed archive and
produces one plan. It answers eight questions:

| Table | Question it answers | Today |
| --- | --- | --- |
| The same mod | Which copy runs when one mod is installed in two ecosystems: the one the player, the world or the host settles | `ResolveMods`, `ResolveSettle`, `[mods.prefer]` |
| Recipes | Which recipe a crafting grid, a furnace or a mod reading the recipe list gives when mods of several ecosystems claim it | `RecipePlan`, `RecipeReaders`, `SmeltingPlan`, `[recipes]` |
| Ids | Which numeric block, item and entity id each mod gets, across ecosystems | ranges, and a record checked at registration |
| Class ownership | Who changes each game class, and in which order | fixed order, below |
| Rule authority | Who decides a contested rule for a block (hardness, harvest) | `StationBlocks` |
| Dimensions and block storage | Who opens a saved dimension; which store holds block ids | `DimensionOwners`, `ChunkReads` |
| Textures | Who draws into the terrain and item textures | `ClassicTextures` |
| The start's end | Where the game's start ends when a title screen runs the game | `StartEnd` |

**A launch with one ecosystem gets the identity plan unless it leaves a duplicate out.**
Two archives with the same Fabric id still need a choice by version. The launch gives Fabric
a folder holding only the chosen copies, even when no class needs remapping. The choice
travels in the host agreement. No id ranges are planned for one ecosystem.

## The choices screen

Some choices are the player's: which copy of a mod runs, which of two jar-mods has a class. `Answers` asks them before
any game class loads, on a screen drawn with the dirt, the letters and the buttons of the player's own game JAR
(`GameScreen`, `GameLook`). `QuestionList` has a row for each question: a line that says what the mods share, and a card
for each answer with the mod's picture, its name and one line that tells it from the other. Nothing is said twice, and the
rows and the buttons keep to one column. The list scrolls, and the game starts once each row has its answer. The answers go to `lazuria.toml` and the plan is made again,
since an answer can raise another question.

A world made with other copies of its mods than `[mods.prefer]` names is one question on a page of its own (`OldWorld`,
`GamePage`): the mods by name, what their other versions cannot do, and one button that keeps every copy the world was
made with, with the mods that stay off for it. The plan's refusals, one for each mod and archive with its evidence, stay in `resolver-report.txt`. Where no
one can answer, the same words stop the launch, once.

**Nothing is asked where no one can answer**: on a server, a dedicated host or a machine with no screen, and with
`-Dlazuria.launch.ask=off`. There, and when the player closes the screen, the refusal stops the launch as before.

A refused launch writes its reasons to the launch log and exits with status 1 before
Fabric starts. A client also shows the first reason in the game window when a screen
is available. Long file names wrap. The Beta server refuses a 1.2.5 mod here too.
Use the client-based host for those mods. A failure after Fabric starts belongs to
Fabric or the game.

## Rule authority

When two owners both answer a rule, one answer wins per block. Today the
mining rules follow `StationBlocks`: StationAPI decides for blocks its mods
define, Forge for every other block. The resolver's table generalises this to
other contested rules and reports each choice.

## The plan and the report

Each launch writes two files into the game folder before Fabric starts:
`resolver-plan.json` for tools and `resolver-report.txt` for people. To get
them without starting the game:

```sh
java -cp lazuria-loader-launch-0.1.0.jar lazuria.launch.Launch resolve --dry-run [--json] --gameDir <dir> [--server]
```

It prints the report, or with `--json` the JSON plan, and exits 1 when
anything is refused. `--dry-run` leaves the game folder alone. It reads any saved host
choices in `resolver-host-plan.txt` and makes no connection. A launch or a
regular `resolve` can ask the host for missing choices and save its reply.
Regular `resolve` also writes both plan files. Its log lines (the same-mod
evidence) go to stderr, so `--json`'s stdout is the JSON alone. Worldline's
Doctor and Playtest read the JSON; **tools call this entry instead of
computing a plan of their own.**

The report, one decision per line:

```
lazuria.resolve.v1 resolved 64268e43...
ecosystem classic jarmods/forge.zip jarmods/mlmp.zip jarmods/modloader.zip
ecosystem stationapi mods/StationAPI-2.0.0-alpha.6.5.jar mods/stonewall-1.3.0.jar
conflict class MLProp: replaced by several jar-mods -> the last in jarmods.list wins: jarmods/modloader.zip
rule mining: StationAPI for the blocks its mods define, Forge for the others
0 unresolved
```

A conflict the resolver cannot settle is a named refusal, not a crash halfway
through the game's start. **The count of unresolved lines is the scoreboard:
the goal is 0 with all three packs installed.**

## Schema `lazuria.resolve.v1`

| Key | Value |
| --- | --- |
| `schema` | `"lazuria.resolve.v1"` |
| `identity` | `true` for at most one ecosystem with no copy left out |
| `ecosystems` | ecosystem (`classic`, `stationapi`, `bridge-1.2.5`, `fabric`) to its archives, relative to the game folder |
| `ids` | `planned` (true when id ranges are planned) and `entries`: `kind`, `id` (a range), `owner` (space-separated ecosystems), `status` (`asked`, `planned`, `recorded`) |
| `classes` | per class a jar-mod holds: `class` (official name) and `order`, the steps that change it, first to last |
| `rules` | `rule` and `authority`, who decides it: `mining` (StationAPI and Forge), and with ModLoader and StationAPI `textures` (StationAPI's atlas, the classic binders drawn into their indices' sprites) and `recipes` (the recipe plan's order) |
| `conflicts` | `kind`, `subject`, `claims`, `reason`, `resolution`, and `category`: `arrangement` for a fixed arrangement between ecosystems (`class *`, `registry`, `ids`), `clash` for one between mods; classic id findings have `kind` `ids.claim` and `subject` `<kind> <number>`; `classes.achievements-owner` (an arrangement) names the jar-mod's achievements screen that keeps its pages and, in `resolution`, the StationAPI mods whose pages join it, read from their classes. A `mods.same-mod` row of a copy also has `copy` (the ecosystem that runs, empty for none), `settled_by`, `kept` and `not_loaded`; one of an archive left out with a copy has `blocked_by`, the blocked archives it requires or extends |
| `refusals` | `code`, `subject`, `reason`, `claims` (the archives or mods involved, space-separated; empty when none), `fixes` (each set of `lazuria.toml` lines that settles it, as the file holds them, `"[mods.prefer]\nic2 = \"1.2.5\""`; empty when no line can) and `fix` when exactly one does. A classic id collision has `code` `ids.classic-collision`; `mods.same-mod-unsettled` also has `choices`, one per copy: `copy`, `fix`, `runs`, `evidence`, `not_loaded`, `also_not_loaded` (the archives that extend the copies left out) and `refused` when that choice is refused itself; `mods.same-mod-needs` also has `blocked_by` |
| `same_mod` | when a mod has copies in several ecosystems: `blocked`, each archive not loaded to its mod; `evidence`, one line per match; `settled`, per mod its `copy`, `by` (`[mods.prefer]`, `the world <worlds>`, the host) and the world `evidence`; `files`, per mod each copy's `archive`, `copy` (its family) and `folder`, where it keeps its files (`.` the game folder, `era125` a 1.2.5 copy's own; rule `mods.copy-files`) |
| `names` | a readable name per archive: a jar-mod's comment line above it in `jarmods.list` (MultiMC's component name), a Fabric mod's `name`, a `mod_` class, else the file name |
| `last_launch` | in the written file and `--json` only, when a launch with several ecosystems left records: `plan` (the fingerprint `resolver-launch.txt` names) and `current` (it is this plan's); `recipes` (`resolver-recipes.txt`: `plan`, `current`, `lines`); `ids_record` (`resolver-ids.txt`: `plan`, `current`, `entries`, `dimensions`); `findings` (`resolver-findings.txt`: `plan`, `current`, `lines`, the findings the running game made: `ids.conflict`, `ids.unreserved`, `textures.owner`, `textures.classic-sprites`, `classes.achievements-pages`) |

Recipes, the id record, the dimensions and the findings of the running game
are only known once the game runs: the dry run shows what the last launch
left, each marked `current` when it was made under the dry run's plan. **No
finding is the log's alone** (rule `resolve.launch-findings`): a launch writes
the plan's fingerprint to `resolver-launch.txt` as it starts, starts
`resolver-findings.txt` under it and heads `resolver-recipes.txt` with it
(`# plan <fingerprint>`); each finding the game makes goes to the log and to
`resolver-findings.txt` (`LaunchFindings`, and the 1.2.5 bridge's own id
conflict), before the game stops on it when it is a conflict. What is known
before a game class loads is the plan's own (rule `resolve.owners-before-game`,
`ResolveOwners`): the `textures` and `recipes` rules and the achievements
screen's arrangement with the StationAPI pages that join it.

The plan's fingerprint is the SHA-256 of the JSON without `last_launch`. The
launch puts it in the system property `lazuria.resolve.fingerprint`.

## Host and guest

When the plan is not the identity, the host's first side-channel packet
carries the plan's decisions next to its id tables: `plan fingerprint <hash>`,
then one line each for the ecosystems, conflicts, id ranges, rules and
refusals, without file names (two machines name the same archive differently)
and without the classic id reservations and `ids.claim` findings, which each
machine reads from its own files. A guest whose
lines differ leaves, naming the first difference (`ids.same-plan` in
host-contract.md). **A guest plays the host's plan or leaves; it never plays
one of its own.** An identity plan adds no lines, so a single-ecosystem login
is unchanged, except with 1.2.5 mods: then the lines also name each 1.2.5
archive by its SHA-256 (`plan bridge-1.2.5 <hash>`), alone or beside other
ecosystems, so host and guest share the 1.2.5 mod set the host's custom
payload channel exists for (host-contract.md, "Custom payloads").

**A host and its guests speak the original packet format.** On the host
wire both ends run the client's handlers of a packet: a host runs the client
game, so Fabric keeps a mod's handlers limited to the client
(`@Environment(CLIENT)`) and leaves out those limited to the server, as on a
guest. A packet mixin whose client handlers on the packet's stream both write
and read speaks one format at both ends (Glass Networking's handshake flag).
One whose client handlers only read the stream, or only write it, pairs with
the server's half the host does not run: Hardcore Mod's client reads a login
flag only its server writes, and Frame Animation's client marks its login for
a server check, so a host would wait for a byte no guest sends, or send its
guests the mark. On a host (`host.mode` other than `off`) and on a client that
joins hosts (`host.join`), those one-sided handlers are left out of the packet
class, named (`packets.side-split: <class>: <mixin>.<handler> (<config>) reads
the packet for one side only; left out on the host wire`; `PacketSides`,
host-contract.md); the mods' other handlers apply. The server halves (Hardcore
Mod's flag, Frame Animation's check) do not run on a host: they need the
server's classes, which the client game does not have. A launch that neither
hosts nor joins is unchanged, and a client that joins hosts speaks the host
wire to any server.

## The rules, by subject

| Subject | File |
| --- | --- |
| Jar-mods in `mods/` and their order | [jar-mods.md](jar-mods.md) |
| One mod in several ecosystems | [same-mod.md](same-mod.md) |
| Recipes | [recipes.md](recipes.md) |
| Block and item numbers | [ids.md](ids.md) |
| Worlds | [worlds.md](worlds.md) |
| Pictures, screens and sounds | [screen.md](screen.md) |
| Who owns a changed class | [classes.md](classes.md) |
| Starting the game | [start.md](start.md) |
