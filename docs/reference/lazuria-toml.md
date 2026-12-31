---
title: lazuria.toml keys for mods and ids
description: The lazuria.toml keys that choose a mod's copy, the recipe order and wide block ids when several mod ecosystems share one game.
status: draft
---

# `lazuria.toml` keys for mods and ids

`lazuria.toml` sits in the game folder, beside `server.properties`. These are the keys a server owner sets when
classic, StationAPI and 1.2.5 mods share one game. The host keys (port, MOTD, spawn protection, RCON) are in
[host.md](host.md). In a game with a window you need not write the choices of `[mods.prefer]` and `[mods.over]`: the
loader asks before the game starts and writes the answers here.

| Key | Values | Default | Set on |
| --- | --- | --- | --- |
| [`[mods.prefer]` `<mod>`](#modsprefer) | `"classic"`, `"stationapi"`, `"fabric"`, `"1.2.5"` | none: the world chooses, else the launch is refused | the host |
| [`[mods.over]` `"<file>"`](#modsover) | a file, or a list of files | what the jar-mods' files show, else the launch is refused | host and guests, the same |
| [`[recipes]` `first`](#recipes-first) | list of mod names | ecosystem order: classic, StationAPI, 1.2.5 | the host |
| [`[ids]` `extend`](#ids-extend) | `true`, `false` | on when the mods can have such blocks | host and guests |
| [`[ids]` `extend_storage`](#ids-extend_storage) | `"game"`, `"loader"` | chosen by the plan | leave unset |
| [`[ids]` `extend_packet`](#ids-extend_packet) | packet number | `208` | host and guests, the same |
| [`[ids]` `remap`](#ids-remap) | `"auto"`, `"on"`, `"off"` | `"auto"` | leave unset |
| [`[bridge125]` `beta_only`](#bridge125-beta_only) | `true`, `false` | `true` | host and guests, the same |
| [`[bridge125]` `fetch_jar`](#bridge125-fetch_jar) | `true`, `false` | `true` | each machine its own |
| [`[host]` `join`](#host-join) | `true`, `false` | `false` | guests |
| [`[host]` `guest_channels`](#host-guest_channels) | list of channel names | `[]` | the host |
| [`mod-options.properties`](#mod-optionsproperties) | choices for single mods | the mods as they were made | the host |

```toml title="lazuria.toml"
[ids]
extend = true

[mods.prefer]
ic2 = "classic"
aether = "stationapi"

[recipes]
first = ["nfc", "mod_IC2"]
```

## `[mods.prefer]`

Chooses which copy runs of a mod installed in several ecosystems. One line per mod: the mod's name, then its
ecosystem.

| | |
| --- | --- |
| Key | the mod's name as the plan prints it: `ic2`, `buildcraft`, `redpower`, `iron-chests`, `aether`, `better-than-wolves`, `coral-reef`, `mocreatures` |
| Value | `"classic"`, `"stationapi"` (`"fabric"` means the same) or `"1.2.5"` |
| Default | none. A mod with no line runs the copy whose content your saved worlds hold, when they hold exactly one; in a game that joins a host, the host's copy; otherwise the launch is refused |
| Read | at each launch, before the game starts |

```toml title="lazuria.toml"
[mods.prefer]
ic2 = "1.2.5"
buildcraft = "classic"
```

The copies left out do not load, and neither do mods that only extend them. A guest needs no line of its own: before
its game starts it asks the host which copy runs, and keeps the answer in `resolver-host-plan.txt`.

Refusals this key causes or fixes:

| Refusal | Means | Fix |
| --- | --- | --- |
| `mods.same-mod-unsettled` | the mod is in several ecosystems and no world holds content of exactly one copy | add one of the `[mods.prefer]` lines the refusal prints |
| `mods.prefer` | the line names an ecosystem the mod has no copy in | use an ecosystem the refusal lists |
| `mods.same-mod-world` | a world under `saves/` holds content of the copy left out | choose the copy the world holds, or move the world out of `saves/` |
| `mods.same-mod-needs` | the copy kept needs another mod whose copy in its ecosystem is left out | choose the same ecosystem for both mods |

## `[mods.over]`

Says which of two jar-mods in `mods/` has a class both change. One line: the file that goes over, then the file, or the
list of files, it goes over. The loader settles most pairs itself ([how](../resolver/jar-mods.md)) and prints both lines
of a pair it cannot (`mods.jar-mod-order`). With a `jarmods.list` its order counts and this table is not read.

```toml title="lazuria.toml"
[mods.over]
"Arrows.zip" = "BetterThanWolves.zip"
"BoatFix.zip" = ["BetterThanWolves.zip", "Carts.zip"]
```

## `[recipes]` `first`

Puts mods ahead when recipes of several ecosystems match one crafting grid. The first name in the list wins.

| | |
| --- | --- |
| Value | a list of mod names: Fabric ids (`nfc`) and classic or 1.2.5 mod classes (`mod_IC2`) |
| Default | classic mods first, then StationAPI, then 1.2.5; two mods of one ecosystem keep the game's order |
| Applies | when ModLoader and StationAPI are both installed |

```toml title="lazuria.toml"
[recipes]
first = ["nfc", "mod_IC2"]
```

The names to use are in `resolver-recipes.txt`, which each start writes to the game folder: one line per crafting
grid that several mods' recipes match, with the plan's choice. A name no installed mod has changes nothing.

```text title="resolver-recipes.txt"
recipes.conflict stationapi:nfc nfc:wool_slabs:0x6 | classic:mod_zipline modloader:item_31202:0x9 -> classic:mod_zipline modloader:item_31202:0x9 (a mod of classic ranks first)
```

Here the classic mod `mod_zipline` wins the grid; with `first = ["nfc"]` the `nfc` wool slabs win it.

## `[ids]` `extend`

Carries block numbers above 255 to guests. The original protocol sends a block as one byte. StationAPI numbers its
blocks from 256, the 1.2.5 bridge from 4095 down, and some packs' jar-mods widen the game's own numbers.

| | |
| --- | --- |
| Value | `true` or `false` |
| Default | the plan turns it on with StationAPI or 1.2.5 mods, and with a jar-mod that replaces the game's chunk |
| Set on | the host and each guest |

A host with wide block ids turns away a guest without them, with `This host uses block ids above 255: join with
the lazuria-loader and ids.extend=on`. Add `extend = true` under `[ids]` in the guest's `lazuria.toml`.

## `[ids]` `extend_storage`

Where the high byte of a wide block number is kept: `"game"` leaves it to the game, `"loader"` keeps it in the
loader. With StationAPI installed the plan sets `"loader"`. Leave it unset.

## `[ids]` `extend_packet`

The packet number that carries wide block numbers. Default `208`. Change it only when a mod already uses packet 208,
and set the same number on the host and every guest.

## `[ids]` `remap`

The older one-byte block remap for a server with mod archives. It is off whenever `extend` is on, so a combined
pack never uses it. Leave it unset.

## `[bridge125]` `beta_only`

Keeps the blocks, items and mobs of 1.2.5's own game out of the world, though its mods know them: a recipe takes a Beta
item where it asked for a blaze rod, an ender pearl or iron bars, and nothing gives one of 1.2.5's own.
[bridge-125.md](bridge-125.md) lists the swaps. Set it to `false` for the mods as they were made, when the pack gives
those items by a mod of its own.

## `[bridge125]` `fetch_jar`

A 1.2.5 mod needs Minecraft 1.2.5's own `client.jar`. It is looked for in the game folder and where launchers keep
versions; when it is nowhere, it is fetched once from Mojang and kept in the game folder. Set it to `false` for a machine
that must not go online, and put the file at `versions/1.2.5/1.2.5.jar` in the game folder.

## `[host]` `join`

Lets this game join a lazuria-loader host. Set `join = true` in each guest's `lazuria.toml`; a game without it is
turned away at login.

## `[host]` `join_tls`

With `join = true`, the default `"auto"` requires TLS for network addresses including LAN hosts.
Use `"required"` for TLS on loopback as well. Reserve `"legacy"` for an isolated trusted
profile on a plaintext network. See [account security and certificates](player-auth.md).

## `[host]` `guest_channels`

The channels on which a guest's messages reach a 1.2.5 mod's own reader. Leave it out unless a mod needs it. A host runs
the builds 1.2.5 mods made for a client, and those do whatever their server tells them, so a guest whose client lies could
fill any chest with any item. The loader knows what a guest may ask of the mods it was tried with, and leaves the rest.

The same holds for a Beta mod's own packet (ModLoaderMP's `Packet230ModLoader`): the log says `the packet <name> is left
when a guest sends it`, and its class name goes into this list.

When a mod's button or screen does nothing for guests, look in the host's log for `what guests send on channel <name> is
left`. If you trust everyone who joins, open that channel:

```toml title="lazuria.toml"
[host]
guest_channels = ["<name>"]
```

## `mod-options.properties`

A file of its own beside `lazuria.toml`, for choices a mod does not give itself. Each line is `<mod>.<option>=<value>`; a
line that is left out keeps the mod as it was made, and a wrong one is named in the log. In multiplayer only the host's file
counts. A change holds from the next start on.

| Option | Values | Without it | What it does |
| --- | --- | --- | --- |
| `thaumcraft.taint.natural` | `0`, `1`, `2` | the mod's `aura.taintspawn`, `1` | tainted places in new land: none, a few, many (a little taint is in the air everywhere) |
| `thaumcraft.taint.pollution` | `0` to `200` | `100` | percent of what machines, spills and bursts add to a chunk's taint |
| `thaumcraft.taint.spread` | `0` to `200` | `100` | percent of the taint that flows from a chunk to its neighbours |
| `thaumcraft.taint.land` | `true`, `false` | `true` | whether taint turns plants, wood and ground into tainted ones |

Taint inside crucibles, tubes and tanks is never changed: recipes ask for it. Taint that is in the world already stays, and
goes away as the mod lets it.
