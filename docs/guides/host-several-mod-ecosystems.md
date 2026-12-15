---
title: Host several mod packs on one server
description: Run MangoPack, the Pitstop Pack and 1.2.5 mods from the Cross Era Pack in one world on a lazuli-loader host, choose which copy runs of a mod two packs share, and give friends an instance that joins it.
status: draft
---

# Host several mod packs on one server

At the end of this guide one world runs MangoPack's classic mods, the Pitstop Pack's StationAPI mods and 1.2.5
mods from the Cross Era Pack together, and your friends join it from MultiMC or Prism. The host is Gold, a
dedicated host: the game with lazuli-loader and no window, serving its world
([Choose a server](choose-a-server.md#gold-mods-on-java)).

[Several mod ecosystems in one game](../concepts/mod-ecosystems.md) explains what the loader settles on its own and
why it asks you about shared mods.

## 1. Gather what you need

| What | Where it comes from |
| --- | --- |
| A Lazuli checkout | the loader is built from it below |
| Your Beta 1.7.3 client and server JARs | from the official launcher, saved in the checkout as `local/game/minecraft-b1.7.3-client.jar` and `local/game/minecraft-b1.7.3-server.jar` |
| A JDK 17 or later | `host.sh` stops on an older Java; your friends' instances use Java 21 |
| Your MangoPack instance | its `.minecraft` folder, from your launcher |
| The Pitstop Pack | a checkout, with `python3 fetch.py` run in it |
| The Cross Era Pack | a checkout, with `tools/fetch.sh` run in it |
| Your Minecraft 1.2.5 client JAR | the official launcher keeps it at `versions/1.2.5/1.2.5.jar`; SHA-1 `4a2fac7504182a97dcbcd7560c6392d7c8139928` |

The commands below assume the three checkouts are in `~/Projects`; change the paths if yours are elsewhere.

Build the loader. `check` also builds the null-GL LWJGL, the stand-in graphics library a game with no window runs
on, and the installer that packs your friends' instance:

```bash
cd ~/Projects/lazuli
java loader/build/Build.java fetch   # download the pinned libraries
java loader/build/Build.java check   # build and test the loader into target/loader/dist
```

Copy the 1.2.5 mods you want into one folder. Take client builds only: the 1.2.5 bridge does not run server
builds. This example takes EnderStorage with the CodeChickenCore it needs, IC2, and RedPower's core and lighting:

```bash
cd ~/Projects/cross-era-pack
./launch.sh install ~/combo-125 codechickencore-client-0.5.3-1.2.5 enderstorage-client-1.1.5-1.2.5 \
  ic2-client-1.103-1.2.5 redpower-core-client-2.0pr5b2-1.2.5 redpower-lighting-client-2.0pr5b2-1.2.5
for f in ~/combo-125/*\ *; do mv "$f" "${f// /-}"; done   # remove spaces from file names
```

`./launch.sh install` prints one line per mod it copies. Its ids are the first column of `mods.tsv`, and the
`deps` column names the mods each one needs. The host script splits its list of extra mods on spaces, so the last
line renames `EnderStorage-Client 1.1.5.zip` to `EnderStorage-Client-1.1.5.zip`.

## 2. Build the host's folder and check the plan

The Pitstop Pack's `host.sh` builds the host's game folder: your MangoPack instance first, then the Pitstop mods,
then the archives in `EXTRA_MODS`. Point it at your files:

```bash
export LAZULI=~/Projects/lazuli                    # the Lazuli checkout, loader built
export JAVA=/path/to/jdk/bin/java                  # Java 17 or later
export WITH=/path/to/MangoPack/.minecraft          # your MangoPack instance's game folder
export EXTRA_MODS="$(echo ~/combo-125/*)"          # the 1.2.5 mods from step 1
export EXTRA="--add-opens java.base/java.lang.invoke=ALL-UNNAMED --add-opens java.base/java.util=ALL-UNNAMED"  # Java options the combined pack needs
```

`host.sh` reads your Beta 1.7.3 client JAR from `local/game` in the Lazuli checkout and runs on the null-GL LWJGL
the build made. It keeps sound and music at 0, because the host has no audio device.

Put your 1.2.5 client JAR where the 1.2.5 bridge looks for it, inside the host's game folder:

```bash
cd ~/Projects/pitstop-pack
mkdir -p run/combo/.minecraft/versions/1.2.5
cp ~/.minecraft/versions/1.2.5/1.2.5.jar run/combo/.minecraft/versions/1.2.5/
```

Build the folder and write the plan, without starting the game:

```bash
PLAN=1 ./host.sh run/combo > run/combo/plan.txt   # build the folder and write the plan
tail -n 1 run/combo/plan.txt                      # the number of lines you must fix
grep -E '^(refused|fix) ' run/combo/plan.txt      # what refuses the launch, and the lines that settle it
```

The plan is the loader's decision for this folder, one line per decision; the
[concept page](../concepts/mod-ecosystems.md#the-plan) explains it. The terminal also shows the loader's notes on each
mod it found in two packs. On a new folder with all three packs, each mod two packs share is refused until you
choose its copy, and each refusal is followed by the lines that settle it. For IC2 (the refusal is shortened here):

```text
refused mods.same-mod-unsettled ic2: one mod in bridge-1.2.5 and classic, and no saved world holds content of any copy; choose the copy in lazuria.toml: [mods.prefer] ic2 = "1.2.5" runs mods/industrialcraft-2-client_1.103.jar (bridge-1.2.5, mod class mod_IC2), leaves out jarmods/bc19bcdb-....jar ...
fix mods.same-mod-unsettled ic2: [mods.prefer] ic2 = "1.2.5"
fix mods.same-mod-unsettled ic2: [mods.prefer] ic2 = "classic"
```

With the mods from step 1 the last line of the plan is `12 unresolved`: twelve mods are in two packs.

### Read the plan as JSON

Tools read the same plan as JSON. `resolve --dry-run` writes nothing into the game folder and exits 1 while the
launch is refused:

```bash
java -cp ~/Projects/lazuli/target/loader/dist/lazuli-loader-launch-0.1.0.jar lazuli.loader.launch.Launch \
  resolve --dry-run --json --gameDir run/combo/.minecraft > run/combo/plan.json
```

The `refusals` list holds each refusal with its `fixes`. The
[resolver's design](../../loader/docs/RESOLVER.md#schema-lazuliresolvev1) documents the format.

## 3. Choose a copy for each shared mod

A mod installed in two packs runs once, and no pack wins by default:

- **Your world already holds one copy.** If the worlds in `run/combo/.minecraft/saves` hold blocks, items or
  entities of exactly one copy, that copy runs and you add nothing.
- **New world, or no world holds either copy.** Add a line for each refused mod to
  `run/combo/.minecraft/lazuria.toml`.

Pick one of the `fix` lines of each refusal. This keeps the MangoPack copy of the twelve shared mods:

```toml title="run/combo/.minecraft/lazuria.toml"
[mods.prefer]
aether = "classic"
battletowers = "classic"
better-than-wolves = "classic"
buildcraft = "classic"
coral-reef = "classic"
elementalcreepers = "classic"
ic2 = "classic"
iron-chests = "classic"
mineshaft = "classic"
mocreatures = "classic"
netherstorage = "classic"
redpower = "classic"
```

`host.sh` wrote the file on the first run with a `[host]` and an `[ids]` table; add `[mods.prefer]` below them.
The value is the pack's ecosystem: `"classic"` for MangoPack, `"stationapi"` for the Pitstop Pack, `"1.2.5"` for
the Cross Era Pack. The [`lazuria.toml` reference](../reference/lazuria-toml.md#modsprefer) lists the values and
the refusals.

Check again:

```bash
PLAN=1 ./host.sh run/combo > run/combo/plan.txt
grep 'mods.same-mod ic2' run/combo/plan.txt
tail -n 1 run/combo/plan.txt
```

Each shared mod now has a line that names the copy kept, the copies left out and what chose it, and the plan ends
with `0 unresolved`:

```text
conflict mods.same-mod ic2: one mod in classic and bridge-1.2.5: the classic copy runs -> kept jarmods/bc19bcdb-eff3-48a1-86ef-d7cebc12d8bd.jar; not loaded: mods/industrialcraft-2-client_1.103.jar (settled by [mods.prefer])
0 unresolved
```

The copies left out do not load, and neither do mods that only extend them: with the classic Aether kept, the
Pitstop Pack's Aether Expansion stays out too. Their recipes never exist. When recipes of several packs match one
crafting grid, MangoPack's win, then the Pitstop Pack's, then the 1.2.5 mods'; `[recipes] first` in
[`lazuria.toml`](../reference/lazuria-toml.md#recipes-first) puts mods ahead.

## 4. Start the host

In the same shell, with the variables from step 2 set:

```bash
./host.sh run/combo
```

The host listens on `server-port` in `run/combo/.minecraft/server.properties` (25565 on a new folder); give a port
as a second argument to change it, as in `./host.sh run/combo 25601`. The host is up when the log prints a line
like this one, from a host started on port 25601:

```text
[host] Done: hosting dedicated on 0.0.0.0:25601
```

The host reads console commands from `run/combo/console.txt`:

```bash
echo "list" >> run/combo/console.txt   # who is online
echo "stop" >> run/combo/console.txt   # save the world and stop
```

The world is `run/combo/.minecraft/saves/world`. Once it is saved it holds content of the copies you chose, and it
settles them on its own: without the `[mods.prefer]` lines the plan prints
`(settled by the world saves/world)` instead. A `[mods.prefer]` line that names a copy the world does not hold
refuses the launch, so the world keeps its blocks.

## 5. Give your friends an instance

`friend.sh` packs the host's game folder, without the world and the host's own files, as an instance for MultiMC
or Prism. Give it the address your friends type in Multiplayer, with the port the host listens on:

```bash
cd ~/Projects/pitstop-pack
./friend.sh run/combo your-address:25565   # writes run/combo/friend.zip
```

The instance carries the mods, jar-mods, configuration files, the Pitstop Pack's libraries, the Java options and
LWJGL. It holds no Mojang JAR. Send `friend.zip` to each friend, who then:

1. Imports it in MultiMC or Prism (Add Instance, Import) and signs in, so the launcher downloads Beta 1.7.3.
2. Picks Java 21 (Prism picks or downloads it; in MultiMC, Edit, Settings, Java).
3. Copies their own Minecraft 1.2.5 client JAR to `.minecraft/versions/1.2.5/1.2.5.jar` inside the instance,
   when the pack has 1.2.5 mods.
4. Launches the instance while your host is running, and joins your address from Multiplayer.

A friend writes no `[mods.prefer]` and needs no restart to join. Before the friend's game starts, it asks the host at the
address you gave `friend.sh` which copy of each shared mod to run, and keeps the answer in
`resolver-host-plan.txt`. The friend's log then shows one line per shared mod:

```text
[lazuli-loader] mods.same-mod ic2: the classic copy, settled by the host (resolver-host-plan.txt)
```

Build and send a new `friend.zip` whenever you add, remove or update a mod or change a configuration file: a
friend whose files differ leaves at login and names the first difference.

## If the launch is refused

A refusal stops the launch before the game loads, and the plan prints it as `refused <code> <subject>: <reason>`. The
last two entries below come from a friend's game at login.

### `refused mods.same-mod-unsettled <mod>`

No world holds content of exactly one copy, and `lazuria.toml` has no line for the mod. On the host, add one of
the refusal's `fix` lines under `[mods.prefer]` ([step 3](#3-choose-a-copy-for-each-shared-mod)). In a friend's
game it means the host did not answer before the game started: start the host, check the address, and launch the
instance again.

### `refused mods.same-mod-world <mod>: saves/<world> holds <mod>'s <copy> copy's content`

That world holds content of the copy your `[mods.prefer]` line leaves out. The live MangoPack world with IC2's
1.2.5 copy chosen is refused like this:

```text
refused mods.same-mod-world ic2: saves/world holds ic2's classic copy's content (block 113 (claimed), block 114 (claimed), block 115 (claimed), block 118 (claimed), ...), which [mods.prefer] ic2 = "1.2.5" does not load; keep that copy with [mods.prefer] ic2 = "classic"
fix mods.same-mod-world ic2: [mods.prefer] ic2 = "classic"
1 unresolved
```

Use the `fix` line, remove the `[mods.prefer]` line and let the world settle it, or move the world out of `saves/`
to start a new one.

When your worlds hold content of two copies of one mod, the refusal reads `the saved worlds hold content of
<copy> and <copy> copies of <mod>` and names each world. Keep only worlds of one copy under `saves/`.

### `refused mods.prefer <mod>: [mods.prefer] names <ecosystem>, which has no copy of <mod>`

The line names a pack that does not carry this mod. Use an ecosystem the refusal lists after "its copies are in".

### `refused mods.same-mod-needs <mod>`

The copy you kept needs another mod whose copy in the same ecosystem is left out: IC2's 1.2.5 copy needs
BuildCraft's 1.2.5 copy. Choose the same ecosystem for both mods.

### `refused ids.classic-collision block <number>: claimed by <file> <file>`

Two classic mods ask for one block or item number (`item <number>` for an item). Change the number in one of the
named configuration files. When the refusal says `two classic mods registered it at the last launch`, move one of
them, then delete `resolver-classic-ids.txt`.

### `put Mojang's 1.2.5 client.jar at <path>`

A 1.2.5 mod uses something only Minecraft 1.2.5 has, and the 1.2.5 client JAR is missing or another file. Copy
the official 1.2.5 client JAR to the path named: on the host, [step 2](#2-build-the-hosts-folder-and-check-the-plan);
for a friend, step 3 of [step 5](#5-give-your-friends-an-instance).

### A friend sees `This host's mods differ from yours: <difference>`

The friend's mods, jar-mods or configuration files differ from the host's. Build `friend.zip` again and send it.

### A friend sees `This host runs <mod>'s <copy> copy: restart the game to follow it`

You changed a copy after the friend's last launch. The friend's game has already saved the host's new choice, so
the friend restarts the game and joins again.

For what 1.2.5 mods can and cannot do on Beta, see the
[1.2.5 bridge's known limits](../../loader/docs/BRIDGE_125.md#known-limits).
