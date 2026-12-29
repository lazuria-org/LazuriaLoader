---
title: Host a modded world
description: Run mods of one ecosystem or several in one world on a lazuria-loader host, choose which copy runs of a mod you have twice, and give friends an instance that joins it.
status: draft
---

# Host a modded world

At the end of this guide one world runs your mods, from one ecosystem or several, and your friends join it from
MultiMC or Prism. The host is a dedicated one: the game with Lazuria Loader and no window, serving its world.

[Several mod ecosystems in one game](../concepts/mod-ecosystems.md) explains what the loader settles on its own and
why it asks you about a mod you have twice.

## 1. Make the host's folder

You need a JDK 21 and a checkout with the loader built: `./lazuria fetch`, then `./lazuria check`
([README](../../README.md#build-and-test)). Then make a game folder and put your mods in it:

| Path in the folder | What goes there |
| --- | --- |
| `mods/` | `lazuria-loader-b1.7.3-client-0.1.0.jar` from `target/loader/dist`, and every mod: ModLoader, Forge and other jar-mods, ModLoader mods, StationAPI and its mods, 1.2.5 mods |
| `jarmods.list` | only to order the jar-mods yourself: one path a line, a later one over an earlier |
| `config/` and other mod files | as each mod asks |
| `versions/1.2.5/1.2.5.jar` | with 1.2.5 mods, Minecraft 1.2.5's client JAR; found where a launcher keeps it, or fetched once from Mojang, when it is not here |
| `server.properties` | `server-port`, `level-name`, `view-distance` and the other settings of the official server |

Take client builds of the 1.2.5 mods: the bridge does not run server builds. Copy a world to `saves/<level-name>` to
go on with it.

## 2. Check the plan

The plan is the loader's decision for this folder, one line for each; the
[concept page](../concepts/mod-ecosystems.md#the-plan) explains it. Make it without starting the game:

```bash
LOADER=~/Projects/LazuriaLoader HOST=~/my-host
java -Dlazuria.game.jar=$LOADER/local/game/minecraft-b1.7.3-client.jar \
  -cp $LOADER/target/loader/dist/lazuria-loader-launch-0.1.0.jar lazuria.launch.Launch \
  resolve --dry-run --gameDir $HOST > plan.txt
tail -n 1 plan.txt                   # how many lines you must fix
grep -E '^(refused|fix) ' plan.txt   # what refuses the launch, and the lines that settle it
```

It exits 1 while something is refused. With `--json` it prints the same plan for tools, in the
[resolver's format](../resolver/README.md#schema-lazuriaresolvev1).

## 3. Choose a copy of each shared mod

A mod you have in two ecosystems runs once, and none wins by default:

- **Your world already holds one copy.** If the worlds in `saves` hold blocks, items or entities of exactly one copy,
  that copy runs and you add nothing.
- **New world, or no world holds either copy.** The launch is refused, and the plan prints the lines that settle it:

```text
fix mods.same-mod-unsettled ic2: [mods.prefer] ic2 = "1.2.5"
fix mods.same-mod-unsettled ic2: [mods.prefer] ic2 = "classic"
```

Put one of them in the folder's `lazuria.toml`:

```toml title="lazuria.toml"
[mods.prefer]
ic2 = "classic"
```

The [`lazuria.toml` reference](../reference/lazuria-toml.md#modsprefer) lists the values. Make the plan again until
it ends with `0 unresolved`. Mods that only extend a copy left out do not load either. When recipes of several mods
match one crafting grid, classic mods win, then StationAPI's, then the 1.2.5 ones; `[recipes] first` in
[`lazuria.toml`](../reference/lazuria-toml.md#recipes-first) puts mods ahead.

Two jar-mods that change the same class are ordered by what their files show. When they do not show it, the plan asks
in the same way, with a line for each answer ([how it decides](../resolver/jar-mods.md)):

```text
fix mods.jar-mod-order mods/Arrows.zip mods/Wolves.zip: [mods.over] "Wolves.zip" = "Arrows.zip"
fix mods.jar-mod-order mods/Arrows.zip mods/Wolves.zip: [mods.over] "Arrows.zip" = "Wolves.zip"
```

## 4. Start the host

```bash
DEPS=$LOADER/local/loader-deps DIST=$LOADER/target/loader/dist
FABRIC=$(ls $DEPS/fabric-loader-*.jar $DEPS/asm*.jar $DEPS/sponge-mixin-*.jar \
  $DEPS/calamus-intermediary-gen2-b1.7.3-v2.jar | tr '\n' ':')
cd $HOST
java -Xmx2g -Djava.awt.headless=true -Dfabric.gameVersion=b1.7.3 \
  -cp "$DIST/lazuria-loader-nullgl-0.1.0.jar:$DEPS/lwjgl-2.9.3.jar:$DIST/lazuria-loader-launch-0.1.0.jar:$FABRIC$LOADER/local/game/minecraft-b1.7.3-client.jar" \
  lazuria.launch.Launch host --gameDir $HOST
```

Libraries your mods need, as StationAPI's, go on the class path too. With mods of several ecosystems, add the Java
options an instance for them has:

```text
--add-opens java.base/java.net=ALL-UNNAMED --add-opens java.base/java.lang=ALL-UNNAMED
--add-opens java.base/java.lang.invoke=ALL-UNNAMED --add-opens java.base/java.util=ALL-UNNAMED
--add-exports java.base/sun.net.www.protocol.http=ALL-UNNAMED
--add-exports java.base/sun.net.www.protocol.https=ALL-UNNAMED
```

The host is up when it prints a line like this one:

```text
[host] Done: hosting dedicated on 0.0.0.0:25565
```

Type its commands in the same terminal: `list` says who is online, and `stop` saves the world and ends the host. Once
the world is saved it holds content of the copies you chose and settles them on its own. A `[mods.prefer]` line that
names a copy the world does not hold refuses the launch, so the world keeps its blocks.

Nobody checks names: the service Beta asked is gone, so anyone who knows your address and has your mods can join under any
name, a friend's or an operator's. A white list and a ban go by the name too. On a host open to strangers, leave `ops.txt`
empty, give commands from the terminal, and let only your friends reach the port (a private network, or a firewall that
knows their addresses).

## 5. Give your friends an instance

Copy the host's folder without its world, `server.properties`, `lazuria.toml`, `ops.txt`, `versions/`, `.lazuria/`,
`.fabric/`, logs, the `resolver-*` files and the loader's own JAR. In the copy, write `options.txt` with your address,
an underscore in place of the colon: `lastServer:your-address_25565`. If your `lazuria.toml` has a `[mods.over]` table,
write a `lazuria.toml` with that table alone in the copy. Then pack it:

```bash
java -jar $DIST/lazuria-loader-installer-0.1.0.jar prism --out friend.zip \
  --pack <the copy> --libs <folder of extra JARs> --name "My world"
```

It holds no Mojang JAR. Send `friend.zip` to each friend, who then:

1. Imports it in MultiMC or Prism (Add Instance, Import) and signs in, so the launcher downloads Beta 1.7.3.
2. Picks Java 21 (Prism picks or downloads it; in MultiMC, Edit, Settings, Java).
3. Launches the instance while your host is running, and joins your address from Multiplayer.

A friend chooses no copy: before their game starts it asks the host which copy of each shared mod to run, and keeps
the answer in `resolver-host-plan.txt`. Pack and send a new `friend.zip` whenever you add, remove or update a mod or
change a configuration file: a friend whose files differ leaves at login and names the first difference.

## If the launch is refused

A refusal stops the launch before the game loads, and the plan prints it as `refused <code> <subject>: <reason>`. The
last two entries below come from a friend's game at login.

### `refused mods.same-mod-unsettled <mod>`

No world holds content of exactly one copy, and `lazuria.toml` has no line for the mod. On the host, add one of
the refusal's `fix` lines under `[mods.prefer]` ([step 3](#3-choose-a-copy-of-each-shared-mod)). In a friend's
game it means the host did not answer before the game started: start the host, check the address, and launch the
instance again.

### `refused mods.same-mod-world <mod>: saves/<world> holds <mod>'s <copy> copy's content`

That world holds content of the copy your `[mods.prefer]` line leaves out. A world that holds the classic IC2, with
its 1.2.5 copy chosen, is refused like this:

```text
refused mods.same-mod-world ic2: saves/world holds ic2's classic copy's content (block 113 (claimed), block 114 (claimed), block 115 (claimed), block 118 (claimed), ...), which [mods.prefer] ic2 = "1.2.5" does not load; keep that copy with [mods.prefer] ic2 = "classic"
fix mods.same-mod-world ic2: [mods.prefer] ic2 = "classic"
1 unresolved
```

Those lines are in `resolver-report.txt`. The game says it once for all the mods, with one button that keeps the copies
the world was made with; a host prints the same words and the lines for `lazuria.toml`, and stops:

```text
This world was made with the Beta versions of: BuildCraft, IC2. Their 1.2.5 versions cannot read what is built in it. Keep the Beta versions for this world, or go back and choose another world or pack. To keep them, lazuria.toml: [mods.prefer] buildcraft = "classic" ic2 = "classic"
```

Use the `fix` line, remove the `[mods.prefer]` line and let the world settle it, or move the world out of `saves/`
to start a new one.

When your worlds hold content of two copies of one mod, the refusal reads `the saved worlds hold content of
<copy> and <copy> copies of <mod>` and names each world. Keep only worlds of one copy under `saves/`.

### `refused mods.prefer <mod>: [mods.prefer] names <ecosystem>, which has no copy of <mod>`

The line names an ecosystem with no copy of this mod. Use an ecosystem the refusal lists after "its copies are in".

### `refused mods.same-mod-needs <mod>`

The copy you kept needs another mod whose copy in the same ecosystem is left out: IC2's 1.2.5 copy needs
BuildCraft's 1.2.5 copy. Choose the same ecosystem for both mods.

### `refused ids.classic-collision block <number>: claimed by <file> <file>`

Two classic mods ask for one block or item number (`item <number>` for an item). Change the number in one of the
named configuration files. When the refusal says `two classic mods registered it at the last launch`, move one of
them, then delete `resolver-classic-ids.txt`.

### `put Mojang's 1.2.5 client.jar at <path>`

A 1.2.5 mod uses something only Minecraft 1.2.5 has, and the loader neither found the 1.2.5 client JAR where launchers
keep it nor could fetch it from Mojang (the machine is offline, or `fetch_jar` is off). Copy the official 1.2.5 client
JAR to the path named.

### A friend sees `This host's mods differ from yours: <difference>`

The friend's mods, jar-mods or configuration files differ from the host's. Pack `friend.zip` again and send it.

### A friend sees `This host runs <mod>'s <copy> copy: restart the game to follow it`

You changed a copy after the friend's last launch. The friend's game has already saved the host's new choice, so
the friend restarts the game and joins again.

### A 1.2.5 mod's button does nothing for your friends

The host's log may say `what guests send on channel <name> is left`: the loader does not know what a guest may ask of
that mod, and a guest whose client lies could make items through it. If you trust everyone who joins, open the channel with
[`guest_channels`](../reference/lazuria-toml.md#host-guest_channels). On a host open to strangers, leave it closed.

For what 1.2.5 mods can and cannot do on Beta, see the
[1.2.5 bridge's known limits](../reference/bridge-125.md#known-limits).
