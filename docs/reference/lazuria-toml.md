---
title: lazuria.toml keys for mods and ids
description: The lazuria.toml keys that choose a mod's copy, the recipe order and wide block ids when several mod ecosystems share one game.
status: draft
---

# `lazuria.toml` keys for mods and ids

`lazuria.toml` sits in the game folder, beside `server.properties`. These are the keys a server owner sets when
classic, StationAPI and 1.2.5 mods share one game. The host keys (port, MOTD, spawn protection, RCON) are in
[HOST.md](../../loader/docs/HOST.md).

| Key | Values | Default | Set on |
| --- | --- | --- | --- |
| [`[mods.prefer]` `<mod>`](#modsprefer) | `"classic"`, `"stationapi"`, `"fabric"`, `"1.2.5"` | none: the world chooses, else the launch is refused | the host |
| [`[recipes]` `first`](#recipes-first) | list of mod names | ecosystem order: classic, StationAPI, 1.2.5 | the host |
| [`[ids]` `extend`](#ids-extend) | `true`, `false` | on when StationAPI mods add blocks | host and guests |
| [`[ids]` `extend_storage`](#ids-extend_storage) | `"game"`, `"loader"` | chosen by the plan | leave unset |
| [`[ids]` `extend_packet`](#ids-extend_packet) | packet number | `208` | host and guests, the same |
| [`[ids]` `remap`](#ids-remap) | `"auto"`, `"on"`, `"off"` | `"auto"` | leave unset |
| [`[host]` `join`](#host-join) | `true`, `false` | `false` | guests |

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
| Default | none. A mod with no line runs the copy whose content your saved worlds hold, when they hold exactly one; otherwise the launch is refused |
| Read | at each launch, before the game starts |

```toml title="lazuria.toml"
[mods.prefer]
ic2 = "1.2.5"
buildcraft = "classic"
```

The copies left out do not load, and neither do mods that only extend them. A guest takes the host's choice and
needs no line of its own.

<!-- TODO(same-mod rule): confirm the default row and the guest sentence once the no-default rule lands. -->

Refusals this key causes or fixes:

| Refusal | Means | Fix |
| --- | --- | --- |
| `mods.same-mod-unsettled` | the mod is in several ecosystems and no world holds content of exactly one copy | add one of the `[mods.prefer]` lines the refusal prints |
| `mods.prefer` | the line names an ecosystem the mod has no copy in | use an ecosystem the refusal lists |
| `mods.same-mod-world` | a world under `saves/` holds content of the copy left out | choose the copy the world holds, or move the world out of `saves/` |
| `mods.same-mod-needs` | the copy kept needs another mod whose copy in its ecosystem is left out | choose the same ecosystem for both mods |

<!-- TODO(same-mod rule): align the refusal code mods.same-mod-unsettled with the landed code. -->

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

<!-- TODO(same-mod rule): confirm the recipe order (classic, StationAPI, 1.2.5) stays as the default once the
     same-mod rule has no default winner. -->

The names to use are in `resolver-recipes.txt`, which each start writes to the game folder: one line per crafting
grid that several mods' recipes match, with the plan's choice. A name no installed mod has changes nothing.

```text title="resolver-recipes.txt"
recipes.conflict fabric:nfc nfc:hard_wall:0x6 | stationapi:stonewall stonewall:cobblestone_wall:0x6 -> stationapi:stonewall stonewall:cobblestone_wall:0x6 (a mod of stationapi ranks first)
```

## `[ids]` `extend`

Carries block numbers above 255 to guests. The original protocol sends a block as one byte, and StationAPI numbers
its blocks from 256.

| | |
| --- | --- |
| Value | `true` or `false` |
| Default | the plan turns it on when StationAPI mods add blocks |
| Set on | the host and each guest |

A host with wide block ids turns away a guest without them:

```text
This server uses block ids above 255: join with the lazuli-loader and ids.extend=on
```

Add `extend = true` under `[ids]` in the guest's `lazuria.toml`.

## `[ids]` `extend_storage`

Where the high byte of a wide block number is kept: `"game"` leaves it to the game, `"loader"` keeps it in the
loader. With StationAPI installed the plan sets `"loader"`. Leave it unset.

## `[ids]` `extend_packet`

The packet number that carries wide block numbers. Default `208`. Change it only when a mod already uses packet 208,
and set the same number on the host and every guest.

## `[ids]` `remap`

The older one-byte block remap for a server with mod archives. It is off whenever `extend` is on, so a combined
pack never uses it. Leave it unset.

## `[host]` `join`

Lets this game join a lazuli-loader host. Set `join = true` in each guest's `lazuria.toml`; a game without it is
turned away at login.
