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

See [dedicated plugins and claims](../reference/server-plan.md) for the optional server extensions,
the local stock profile and their compatibility limits.

## The short way: one file

The installer writes a host as one jar, with your pack in it:

```sh
java -jar lazuria-loader-installer-0.1.0.jar host --out server.jar --pack my-pack --name "Our world"
java -jar server.jar
```

`my-pack` is the prepared folder of [step 5](#5-give-your-friends-an-instance), so host and friends have the same files.
The first start makes the folder `server` beside the jar, unpacks the mods into it, downloads the libraries, takes
Minecraft Beta 1.7.3 from your launcher or from Mojang, and creates missing player lists. A new
`server.properties` starts with `server-ip=127.0.0.1` and `online-mode=false`. Read
[Let friends in](#let-friends-in) before you open the port. Type `stop` to save and end. The next start goes on with the
same world.

- It needs Java 21, and looks for one your launcher has when it is started with an older one. A pack whose mods are as
  old as the game runs on Java 8 as well: write it with `--java 8`, and the friends' instance too.
- Files that only the host gets go into a folder of their own, given with `--server-files FOLDER`. A `before-start.txt` in
  it names programs to run in the host's folder before each start: a jar and what it is given, a line each.
- `prism --java-args "OPTIONS"` gives the friends' instance the pack's own options for Java.
- `--dir FOLDER` picks another folder, `--heap 3g` gives it more memory than 2 GB.
- The screen shows what an owner needs: the official server's lines, players, warnings and errors. All that the mods
  print goes to `console.log` in the server's folder, the start before it to `console-before.log`. `--raw` puts
  everything on the screen. Where the output is no terminal, as in a hosting panel, the lines are plain.
- Written without `--pack`, the jar hosts the folder you start it in, prepared as below.
- A folder made by another build is refused. Rename it, start the new jar once, stop it, and copy `saves`,
  `server.properties`, `ops.txt` and `white-list.txt` over. Keep the old folder until the world has opened.

The rest of this guide does the same by hand, from a checkout.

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
go on with it. Stop the old game first and work on a copy with the same mod settings and id files.
Keep window-only mods that replace LWJGL Display off the host. For Babric mods, put
`intermediary-upstream-b1.7.3-v2.jar` in the game folder and the Babric platform libraries in
a separate folder named `extra-jars` beside the checkout's `build` directory. Use only extra
libraries there. The bridge names each missing library on startup.

### Let friends in

Use [Lazuria accounts](../reference/player-auth.md) to verify names before loading player data
or granting plugin access. Keep stock Beta chat on a trusted network. For encrypted access use
the TLS profile with an updated loader on both sides. A whitelist alone does not verify identity.

Beta's name service has shut down. The dedicated default `online-mode=true` rejects every
login. For a trusted private network use these lines in `server.properties` before first start.
Leave `server-ip` empty to listen on all interfaces only if the firewall restricts access to
your trusted network. Otherwise set it to this machine's private address.

```properties
server-ip=
server-port=25565
level-name=world
online-mode=false
white-list=true
```

Save `lazuria.toml`, `options.txt`, `jarmods.list` and player lists as UTF-8. The loader accepts
a UTF-8 byte order mark at the start. Keep `server.properties` in the original properties
encoding or use UTF-8 with that mark. In Windows PowerShell use `-Encoding UTF8` for these files.

Put each friend's exact player name on its own line in `white-list.txt` before starting.
Offline names can be impersonated, even names on that list or in `ops.txt`. Keep the port off
the public internet. Give each guest a different name. A later `whitelist on` or `off` takes
effect at the next start by default. The first 16 blocks around spawn are protected for
non-operators. Walk farther out to try placing a block.

## 2. Check the plan

The plan is the loader's decision for this folder, one line for each; the
[concept page](../concepts/mod-ecosystems.md#the-plan) explains it. Make it without starting the game:

In Bash, start in the checkout and substitute the folder you prepared for `my-host`.

```bash
LOADER="$PWD" HOST="$HOME/my-host"
DIST="$LOADER/target/loader/dist" DEPS="$LOADER/local/loader-deps"
java "-Dlazuria.game.jar=$LOADER/local/game/minecraft-b1.7.3-client.jar" \
  -cp "$DIST/lazuria-loader-launch-0.1.0.jar" lazuria.launch.Launch \
  resolve --dry-run --gameDir "$HOST" > plan.txt
tail -n 1 plan.txt
grep -E '^(refused|fix) ' plan.txt
```

In PowerShell start in the same place. Keep these variables for step 4.

```powershell
$Loader = (Get-Location).Path
$WorldDir = Join-Path $HOME my-host
$Dist = "$Loader/target/loader/dist"
$Deps = "$Loader/local/loader-deps"
$GameJar = "$Loader/local/game/minecraft-b1.7.3-client.jar"
$LaunchJar = "$Dist/lazuria-loader-launch-0.1.0.jar"
java "-Dlazuria.game.jar=$GameJar" -cp $LaunchJar lazuria.launch.Launch resolve --dry-run --gameDir $WorldDir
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

Use the same terminal as step 2. These examples put the windowless library first and
include the Java options for a mixed pack. In Bash run

```bash
cp="$DIST/lazuria-loader-nullgl-0.1.0.jar:$DEPS/lwjgl-2.9.3.jar:$DIST/lazuria-loader-launch-0.1.0.jar"
for jar in "$DEPS"/fabric-loader-*.jar "$DEPS"/asm*.jar "$DEPS"/sponge-mixin-*.jar \
           "$DEPS"/calamus-intermediary-gen2-b1.7.3-v2.jar "$LOADER"/extra-jars/*.jar; do
  if [ -f "$jar" ]; then cp="$cp:$jar"; fi
done
cp="$cp:$LOADER/local/game/minecraft-b1.7.3-client.jar"
cd "$HOST" || exit 1
java -Xmx2g -Djava.awt.headless=true -Dfabric.gameVersion=b1.7.3 \
  --add-opens=java.base/java.net=ALL-UNNAMED \
  --add-opens=java.base/java.lang=ALL-UNNAMED \
  --add-opens=java.base/java.lang.invoke=ALL-UNNAMED \
  --add-opens=java.base/java.util=ALL-UNNAMED \
  --add-exports=java.base/sun.net.www.protocol.http=ALL-UNNAMED \
  --add-exports=java.base/sun.net.www.protocol.https=ALL-UNNAMED \
  -cp "$cp" lazuria.launch.Launch host --gameDir "$HOST"
```

In PowerShell run

```powershell
$Libraries = @("$Dist/lazuria-loader-nullgl-0.1.0.jar", "$Deps/lwjgl-2.9.3.jar", $LaunchJar)
$Libraries += (Get-ChildItem "$Deps/fabric-loader-*.jar","$Deps/asm*.jar","$Deps/sponge-mixin-*.jar").FullName
$Libraries += "$Deps/calamus-intermediary-gen2-b1.7.3-v2.jar"
if (Test-Path "$Loader/extra-jars") { $Libraries += (Get-ChildItem "$Loader/extra-jars/*.jar" -File).FullName }
$Libraries += $GameJar
$JavaOptions = @(
    "-Xmx2g"
    "-Djava.awt.headless=true"
    "-Dfabric.gameVersion=b1.7.3"
    "--add-opens=java.base/java.net=ALL-UNNAMED"
    "--add-opens=java.base/java.lang=ALL-UNNAMED"
    "--add-opens=java.base/java.lang.invoke=ALL-UNNAMED"
    "--add-opens=java.base/java.util=ALL-UNNAMED"
    "--add-exports=java.base/sun.net.www.protocol.http=ALL-UNNAMED"
    "--add-exports=java.base/sun.net.www.protocol.https=ALL-UNNAMED"
)
Set-Location -LiteralPath $WorldDir -ErrorAction Stop
java @JavaOptions -cp ($Libraries -join [IO.Path]::PathSeparator) lazuria.launch.Launch host --gameDir $WorldDir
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

In a second terminal in the checkout, create a new folder `friend-files`. Copy only the
client mods in their original paths, `jarmods.list` and its files if used, the Babric mappings
if needed, and shared mod configuration including assigned ids. Include any window-only mods
the client needs. Omit the loader, Mojang JARs, saves, host files, logs, caches, resolver
reports and personal files. Check that you may share each file.

Create `friend-files/lazuria.toml` with these lines.

```toml
[host]
join = true
join_tls = "legacy"
```

This example uses a private network and a plain host. For a [TLS host](../reference/player-auth.md)
ship `join_tls = "required"` instead. Guests enter the normal server name or IP address.
Omitting `join_tls` requires TLS for network hosts by default.

Keep any custom `packet` value in that table. Copy the shared `[ids]`, `[bridge125]`,
`[recipes]` and `[mods.over]` settings if used. Leave `[mods.prefer]` to the host.
In `friend-files/options.txt` put one line such as `lastServer:192.168.1.20_25565` with
the host's reachable address. Use an underscore here and a colon on the Multiplayer screen.

Run this from the checkout in either shell. Omit `--libs extra-jars` when there are no extra libraries.

```sh
java -jar target/loader/dist/lazuria-loader-installer-0.1.0.jar prism --out friend.zip --pack friend-files --libs extra-jars --name "Our world"
```

Inspect the ZIP before sharing. Send `friend.zip` to each friend, who then:

1. Imports it in MultiMC or Prism (Add Instance, Import) and signs in, so the launcher downloads Beta 1.7.3.
2. Picks Java 21 (Prism picks or downloads it; in MultiMC, Edit, Settings, Java).
3. Launches the instance while your host is running, and joins your address from Multiplayer.

A guest with no saved answer can ask a running host about duplicate mods before launch.
A previous choice can come from `resolver-host-plan.txt`. If it no longer fits, close the game,
move that file aside and relaunch while the host is running. Remove any conflicting guest
`[mods.prefer]` first. The login checks id tables, relevant plan lines and 1.2.5 archive hashes.
It does not compare every mod, setting or loader build. Use the same loader release, mods and
shared settings on every machine. Rebuild and reimport the instance when they change.

## Back up, update and restore

1. Type `stop` and wait for the process to exit. Close the clients too. Copy the entire host folder
   to a dated folder outside the game directory. Keep a copy of the working loader distribution and
   extra libraries with it. Check that `saves/<level-name>/level.dat`, the dimension folders and
   `players/` and any `player-mods/` for returning guests are present. Keep these files private.
2. Update a separate working copy. Replace the client loader in `mods/` and use the matching
   launch and null-GL JARs. Keep the level name, configs, id files and world together. Avoid
   two releases of the loader in `mods/`. Run the plan again with the new files.
3. Start only the copy. Check an old machine, its inventory and each returning player's items.
   Stop and reopen before making it the live folder. If content disappears or ids change unexpectedly,
   stop and restore the entire backup with its matching loader and mods. Never merge save files.

## If the launch is refused

If login says `Failed to verify username!`, check the dedicated host's `online-mode` setting
and the private-network precautions in step 1. Check `white-list.txt` for the exact name.
If the host asks for a client with hosting support, check the guest's `[host] join = true`
and relaunch that instance. When a port is taken, stop the old host or choose another
`server-port` and update both the guest's saved address and the address used to connect.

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
