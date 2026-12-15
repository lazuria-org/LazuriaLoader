---
title: Several mod ecosystems in one game
description: How lazuli-loader runs classic jar-mods, StationAPI mods and 1.2.5 mods together, and which choices it leaves to you.
status: draft
---

# Several mod ecosystems in one game

lazuli-loader can run mods from three ecosystems in one Beta 1.7.3 game. Each ecosystem was written as if it owned
the game, so before the game starts the loader reads every installed mod and settles where they overlap into one
plan. Most overlaps it settles by fixed rules; one choice is yours.

## The three ecosystems

| Ecosystem | Mods | Example pack | Name in `lazuria.toml` |
| --- | --- | --- | --- |
| Classic | jar-mods, ModLoader, ModLoaderMP and Forge 1.0.7 mods | MangoPack | `classic` |
| StationAPI | StationAPI and Babric mods | Pitstop Pack | `stationapi` |
| 1.2.5 | Minecraft 1.2.5 ModLoader and Forge mods, run through the 1.2.5 bridge | Cross Era Pack | `1.2.5` |

The 1.2.5 bridge translates a 1.2.5 mod to Beta as the game starts, or stops the game and names what Beta lacks;
[its page](../../loader/docs/BRIDGE_125.md) lists what a 1.2.5 mod can and cannot do on Beta.

## The plan

The step that makes the plan is the resolver. It runs on each launch, before the first game class loads:

```text
game folder (mods/, jarmods/, config/, saves/, lazuria.toml)
        |
     resolver
        |
      plan ----> refused: the game does not start, and each line says what to change
        |
   game starts ----> guests that join play the host's plan
```

| Question | How the plan answers |
| --- | --- |
| The same mod is installed in two ecosystems | one copy runs; the world or you choose which (below) |
| Several mods give a recipe for one crafting grid | classic mods first, then StationAPI, then 1.2.5; you can put mods ahead with `[recipes] first` |
| Two mods want one block or item number | StationAPI numbers its blocks around the classic ones; two classic mods on one number refuse the launch, unless ID Resolver is installed |
| Blocks numbered above 255 | carried to guests with wide block ids |
| Several mods change one game class, texture or rule | settled by fixed rules; you choose nothing |

Each launch writes the plan to two files in the game folder: `resolver-report.txt` for people and
`resolver-plan.json` for tools. You can make the plan without starting the game; the
[guide](../guides/host-several-mod-ecosystems.md#2-build-the-hosts-folder-and-check-the-plan) shows how.

## One mod, one copy

MangoPack ships Beta builds of IC2, BuildCraft, RedPower, Iron Chests and the Aether, and the Pitstop and Cross Era
packs carry their own builds of some of these. Two copies of one mod register the same blocks, items and recipes
twice, so only one copy runs. The loader recognises a mod across ecosystems by its `mod_` class, its Fabric id or
name, or a list of known renames.

No ecosystem wins by default: a wrong guess would leave out the copy whose blocks your world holds. The first of
these that applies chooses the copy:

1. A `[mods.prefer]` line in `lazuria.toml` names the copy, for example `[mods.prefer] ic2 = "classic"`.
2. Otherwise, if your saved worlds hold blocks, items or entities of exactly one copy, that copy runs.
3. Otherwise a game that joins a host runs the host's copy (below).
4. Otherwise the launch is refused, and the refusal names the line that chooses each copy.

A mod that only extends the copy left out leaves with it: with the classic Aether chosen, the StationAPI add-on
Aether Expansion does not load either.

## Saved worlds keep their content

The plan never drops content a world already holds. If a world under `saves/` holds blocks, items or entities of a
copy the plan leaves out, the launch is refused and names that world. Switch `[mods.prefer]` back to the copy the
world uses, or move that world out of `saves/`.

## Guests play the host's plan

A friend who joins needs the same mods as the host, and never chooses a copy. Before the friend's game starts, it
asks the host which copy of each shared mod runs. The host's address comes from the Java option
`-Dlazuli.loader.host.server=host:port`, else from the last server in `options.txt`. The game keeps the answer in
`resolver-host-plan.txt` and plays it, so the first join needs no restart.

If the host later runs another copy, the friend leaves at login with a request to restart, and the next start
follows the host. A friend whose mods differ from the host's leaves at once and names the first difference, so a
mismatch never shows up later as a missing block.

## Limits

- 1.2.5 mods run as their client builds, on a lazuli-loader host. Beta's own server does not load them.
- A MangoPack world saved before StationAPI was installed keeps its blocks numbered above 255 in a form StationAPI
  does not read yet. Start a new world for the combined pack, or keep a backup.
- 1.2.5 mods have known gaps on Beta (no potions, enchantments kept but not applied): see the
  [bridge's limits](../../loader/docs/BRIDGE_125.md#known-limits).

## Related

- [Host several mod packs on one server](../guides/host-several-mod-ecosystems.md)
- [`lazuria.toml` keys for mods and ids](../reference/lazuria-toml.md)
- [The resolver's design](../../loader/docs/RESOLVER.md), for contributors
