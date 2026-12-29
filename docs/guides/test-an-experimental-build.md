# Test an experimental build

An experimental build plays, and may still surprise you. This page says what to do before you start, what is known
already, and what to send when something goes wrong.

## Before you start

- Copy your world first. Do so again before you add or remove a mod: the game drops what a missing mod owned from each
  chunk it saves, and putting the mod back does not bring it back.
- Everybody in a world needs the same build and the same pack. A friend with another build may be refused, or see things
  otherwise than the host.
- To update, stop the game or the host, copy the world into the new instance and keep the old instance until the world
  has opened once.

## Hosting

- Keep `online-mode=false` to a network or a list of friends you trust. Names are not checked any more by anybody, so
  whoever joins as an operator's name has every command. On an open host keep `ops.txt` empty and use the console.
- A white list or a ban by name stops nobody who picks another name.
- Join hosts you trust. A host cannot choose a file on your computer or bring code of its own, as far as we have
  read; what each mod does with a host's data we have not read for every mod.
- Give the host 2 GB of memory and a disk with room. The log's load line tells how it does: `tick` is the average and
  should stay below 50 ms, `longest` is the worst since the line before, which players feel as a stop.

## Known already

- The first launch takes some minutes. The first trip to a dimension stops the host for some seconds.
- Some mods lose what a machine holds as it is dug out, as they do in single player: empty it first. The list is in
  [host.md](../reference/host.md#known-limits).
- Equivalent Exchange's relays burn what they are given, by design, and an ender chest cannot be dug out while somebody
  looks into it.
- The automatic crafting table of 1.2.5's BuildCraft refuses recipes that wear another mod's tool, join charges or give
  a cart's parts back. It used to eat them. By hand they work.
- Some chains of recipes give more than they take (steel carts melted down, stone and sand through machines into
  Equivalent Exchange). They are the mods' own.
- A plan with two mods that saved the same block number before is refused. The message names both.
- What the original of a mod does wrong is left as it is, unless it loses things or ends the game.

## When something goes wrong

Tell us, for the host and for whoever saw it:

1. what you did, what you saw and what you had expected, and whether it comes again;
2. whether the others saw it too, and whether joining again puts it right;
3. the files `.minecraft/lazuria-loader.log`, `.minecraft/resolver-report.txt` and, of a host, `server.log` and
   `console.log`.

Look into these files before you post them: they name folders on your computer, players and their addresses.

What helps most: items lost or doubled, somebody thrown out, a machine that works alone and not with two, a mod's thing
that does nothing at all.
