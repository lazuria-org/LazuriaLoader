---
title: Host several mod packs on one server
description: Run MangoPack, the Pitstop Pack and 1.2.5 mods from the Cross Era Pack in one world on a lazuli-loader host, choose which copy runs of a mod two packs share, and let friends join.
status: draft
---

# Host several mod packs on one server

At the end of this guide one world runs MangoPack's classic mods, the Pitstop Pack's StationAPI mods and 1.2.5
mods from the Cross Era Pack together, on a host your friends join. The host is Gold, a dedicated host: the game
with lazuli-loader and no window, serving its world ([Choose a server](choose-a-server.md#gold-mods-on-java)).

[Several mod ecosystems in one game](../concepts/mod-ecosystems.md) explains what the loader settles on its own and
why it asks you about shared mods.

## 1. Gather what you need

| What | Where it comes from |
| --- | --- |
| A Lazuli checkout with the loader built | the commands below |
| JDK 21 | some Pitstop Pack mods are built for Java 21 |
| Your MangoPack instance | its `.minecraft` folder, from your launcher |
| The Pitstop Pack | a checkout, with `python3 fetch.py` run in it |
| The Cross Era Pack | a checkout, with `tools/fetch.sh` run in it |
| Your Minecraft 1.2.5 client JAR | the official launcher keeps it at `versions/1.2.5/1.2.5.jar`; SHA-1 `4a2fac7504182a97dcbcd7560c6392d7c8139928` |
| A null-GL LWJGL 2 | the host is a game with no window; the Pitstop Pack README, section "Null-GL LWJGL", says what it must provide |

The commands below assume the three checkouts are in `~/Projects`; change the paths if yours are elsewhere.

Build the loader. `check` reads your official Beta 1.7.3 client and server JARs from `local/game` in the checkout:

```bash
cd ~/Projects/lazuli
java loader/build/Build.java fetch   # download the pinned libraries
java loader/build/Build.java check   # build and test the loader into target/loader/dist
```

Copy the 1.2.5 mods you want into one folder. Take client builds only: the 1.2.5 bridge does not run server
builds. This example takes EnderStorage, the CodeChickenCore it needs, and IC2:

```bash
cd ~/Projects/cross-era-pack
./launch.sh install ~/combo-125 codechickencore-client-0.5.3-1.2.5 enderstorage-client-1.1.5-1.2.5 ic2-client-1.103-1.2.5
```

`./launch.sh install` prints one line per mod it copies. Its ids are the first column of `mods.tsv`, and the
`deps` column names the mods each one needs.

## 2. Build the folder and check the plan

The Pitstop Pack's `host.sh` builds the host's game folder: your MangoPack instance first, then the Pitstop mods,
then the archives in `EXTRA_MODS`. Point it at your files:

```bash
export LAZULI=~/Projects/lazuli                    # the Lazuli checkout, loader built
export GAME_JAR=~/minecraft-b1.7.3-client.jar      # your Beta 1.7.3 client JAR
export HEADLESS_LWJGL=~/nullgl                     # the null-GL LWJGL class path
export JAVA=/path/to/jdk-21/bin/java               # Java 21
export WITH=/path/to/MangoPack/.minecraft          # your MangoPack instance's game folder
export EXTRA_MODS="$(echo ~/combo-125/*)"          # the 1.2.5 mods from step 1
export EXTRA="--add-opens java.base/java.lang.invoke=ALL-UNNAMED --add-opens java.base/java.util=ALL-UNNAMED"  # Java options for the combined pack
```

`EXTRA_MODS` splits on spaces, so the archive names in `~/combo-125` must not contain any.

Put your 1.2.5 client JAR where the 1.2.5 bridge looks for it, inside the host's game folder:

```bash
cd ~/Projects/pitstop-pack
mkdir -p run/combo/.minecraft/versions/1.2.5
cp ~/.minecraft/versions/1.2.5/1.2.5.jar run/combo/.minecraft/versions/1.2.5/
```

Build the folder and print the plan, without starting the game:

```bash
PLAN=1 ./host.sh run/combo
```

The plan is the loader's decision for this folder, one line per decision; the
[concept page](../concepts/mod-ecosystems.md#the-plan) explains it. It ends with the number of lines you must fix.
On a new folder with all three packs, each mod two packs share is refused until you choose its copy, and each
refusal is followed by the lines that settle it:

```text
refused mods.same-mod-unsettled ic2: one mod in bridge-1.2.5 and classic, and no saved world holds content of any copy; choose the copy in lazuria.toml: [mods.prefer] ic2 = "1.2.5" runs mods/industrialcraft-2-client_1.103.jar (bridge-1.2.5, mod class mod_IC2), leaves out jarmods/bc19bcdb-....jar ...; [mods.prefer] ic2 = "classic" runs jarmods/bc19bcdb-....jar (classic, mod class mod_IC2), leaves out mods/industrialcraft-2-client_1.103.jar
fix mods.same-mod-unsettled ic2: [mods.prefer] ic2 = "1.2.5"
fix mods.same-mod-unsettled ic2: [mods.prefer] ic2 = "classic"
12 unresolved
```

<!-- TODO(same-mod rule): the refused and fix lines above come from a run of the in-progress rule
     (~/.cache/allpacks-work/pf0). Align the code name, wording and "N unresolved" with the landed code. -->

The same plan is in `run/combo/.minecraft/resolver-report.txt`.

### Read the plan with Worldline's Doctor

The report is long: with MangoPack installed most of its lines are settled class conflicts between MangoPack's own
jar-mods. Worldline's Doctor reads the same plan and groups it into what refuses the launch, what a rule settled,
and how the packs share the game, with the lines to add under `Fix`. Run it from your Worldline checkout:

```bash
export LAZULI_RESOLVER=~/Projects/lazuli/target/loader/dist          # the folder with lazuli-loader-launch-*.jar
worldline doctor plan ~/Projects/pitstop-pack/run/combo/.minecraft   # exits 1 while the launch is refused
```

Run it again after each change; it exits 0 once the game would start. Worldline's Doctor guide covers its other
options.

## 3. Choose a copy for each shared mod

A mod installed in two packs runs once. No pack wins by default:

- **Your world already holds one copy.** If the worlds in `run/combo/.minecraft/saves` hold blocks, items or
  entities of exactly one copy, that copy runs and you add nothing.
- **New world, or no world holds either copy.** Add a line for each refused mod to
  `run/combo/.minecraft/lazuria.toml`.

Pick one of the `fix` lines of each refusal. This keeps the MangoPack copy of the twelve mods the three packs
share:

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
PLAN=1 ./host.sh run/combo
```

Each shared mod now has a line that names the copy kept, the copies left out, and what chose it, and the plan ends
with `0 unresolved`:

```text
conflict mods.same-mod ic2: one mod in classic and bridge-1.2.5: the classic copy runs -> kept jarmods/bc19bcdb-....jar; not loaded: mods/industrialcraft-2-client_1.103.jar (settled by [mods.prefer])
0 unresolved
```

A copy chosen by your world ends in `(settled by the world saves/world)` instead.

<!-- TODO(same-mod rule): confirm "(settled by [mods.prefer])" and "(settled by the world saves/<name>)"
     against the landed code. -->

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

The world is `run/combo/.minecraft/saves/world`. Once you play, it holds content of the copies you chose. A later
`[mods.prefer]` change to a copy the world does not hold refuses the launch, so the world keeps its blocks.

## 5. Set up your friends' games

A friend joins with lazuli-loader and the host's exact mods and settings. A friend does not choose copies: the
host sends its plan at login, and the friend's game plays it.

<!-- TODO(same-mod rule): confirm guests follow the host's [mods.prefer] with no lines of their own,
     and whether a guest's first join needs a restart. -->

> [!WARNING]
> No launcher profile ships for these three packs together yet. The Prism instance the lazuli-loader installer
> builds does not put the Pitstop Pack's libraries on the class path or pass the Java options below, so a friend's
> launcher needs those changes by hand. Try it with one friend before you invite more.

Build a copy of the host's game folder for your friends, without the world and the host's own files:

```bash
cd ~/Projects/pitstop-pack
rsync -a --exclude saves --exclude .lazuli --exclude .fabric --exclude logs --exclude '*.log' \
  --exclude lazuli-jarmods.jar --exclude server.properties --exclude lazuria.toml --exclude console.txt \
  --exclude 'resolver-*' --exclude mods/.pitstop-files run/combo/.minecraft/ friend/.minecraft/
printf '[host]\njoin = true\n\n[ids]\nextend = true\n' > friend/.minecraft/lazuria.toml
```

`friend/.minecraft` holds the mods, jar-mods, configuration files, Babric's mapping JAR and the 1.2.5 client JAR.
Each friend needs:

| What | Value |
| --- | --- |
| Game folder | the contents of `friend/.minecraft` |
| Java | 21, with at least 1 GB of memory |
| Class path additions | the JARs in the Pitstop Pack's `cache/libs`, except `intermediary-upstream-b1.7.3-v2.jar`, which stays in the game folder |
| Java options | the line below |

```text
--add-opens java.base/java.net=ALL-UNNAMED --add-opens java.base/java.lang=ALL-UNNAMED --add-opens java.base/java.lang.invoke=ALL-UNNAMED --add-opens java.base/java.util=ALL-UNNAMED --add-exports java.base/sun.net.www.protocol.http=ALL-UNNAMED
```

The friend connects from Multiplayer to the host's address and port. Send a new copy whenever you add, remove or
update a mod or change a configuration file: a friend whose files differ leaves at login and names the first
difference.

## If the launch is refused

A refusal of the plan stops the launch before the game loads, and the plan prints it as
`refused <code> <subject>: <reason>`. The last three below come from the game's start or from a friend's login.

### `refused mods.same-mod-unsettled <mod>`

No world holds content of exactly one copy, and `lazuria.toml` has no line for the mod. Add one of the refusal's
`fix` lines under `[mods.prefer]` ([step 3](#3-choose-a-copy-for-each-shared-mod)).

### `refused mods.same-mod-world saves/<world>: holds <mod>'s blocks, items or entities`

That world holds content of the copy your `[mods.prefer]` line leaves out; the refusal names the archive the
content comes from. Change the line to that archive's ecosystem, or move the world out of `saves/` if you want to
start a new one.

### `refused mods.prefer <mod>: [mods.prefer] names <ecosystem>, which has no copy of <mod>`

The line names a pack that does not carry this mod. Use an ecosystem the refusal lists after "its copies are in".

### `refused ids.classic-collision block <number>: claimed by <file> <file>`

Two classic mods ask for one block or item number (`item <number>` for an item). Change the number in one of the
named configuration files. When the refusal says `two classic mods registered it at the last launch`, move one of
them, then delete `resolver-classic-ids.txt`.

### `put Mojang's 1.2.5 client.jar at <path>`

A 1.2.5 mod uses something only Minecraft 1.2.5 has, and your 1.2.5 client JAR is missing or another file. Copy
the official 1.2.5 client JAR to the path named ([step 2](#2-build-the-folder-and-check-the-plan)).

### A friend sees `This server uses block ids above 255: join with the lazuli-loader and ids.extend=on`

The friend's `lazuria.toml` lacks `extend = true` under `[ids]`. Use the file from
[step 5](#5-set-up-your-friends-games).

### A friend leaves at login, naming a difference

The friend's mods, jar-mods or configuration files differ from the host's. Build `friend/.minecraft` again and
send the new copy.

For what 1.2.5 mods can and cannot do on Beta, see the
[1.2.5 bridge's known limits](../../loader/docs/BRIDGE_125.md#known-limits).
