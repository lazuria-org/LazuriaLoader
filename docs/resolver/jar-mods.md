# Jar-mods in the mods folder

A jar-mod carries its own copies of the game's classes. The player puts it in `mods/` like any other mod, ModLoader,
ModLoaderMP and Forge for Beta included. The game's JAR on the disk never changes: the copies take the game's place in
memory, as each class loads.

**Nothing is looked for when there is a `jarmods.list`.** It names the jar-mods, one path a line, in the order they go
into the game, and a pack that has one plays as it always did.

Use paths from the game folder such as `mods/base.zip`. The list also accepts
Windows backslashes and a leading `./`. The plan shows forward slashes and
counts the same file in `mods/` once.

## Check the files first

Before ordering, both a dry run and a launch stop for a missing or repeated path in
`jarmods.list`, a broken archive, or a download that just wraps mod archives. Replace
a wrapper with the mod files it contains. Leave a Fabric mod's nested modules intact.
A plain file such as a settings file in `mods/` stays there. A JAR or ZIP containing
only instructions belongs outside it. A resource overlay can have no classes.

Modern Forge, NeoForge and Quilt descriptors without Fabric metadata ask for a
different loader. In `mods/` two byte-for-byte copies of an unlisted ModLoader
archive need only one file. A class shared by a mod and its patch is no such proof.
Correct the files and check the plan again to see the ordering decisions.

## Which mod classes belong to the bridge

A mod_ class outside META-INF belongs to 1.2.5 if it declares or inherits both
load() returning void and getVersion() returning String in that archive. The plan
follows up to 16 classes, as the adapter does. A mention of a method name or
an inner class is no entry point. An unreadable entry names the file and class
to replace. This keeps a Beta mod that mentions getVersion on the Beta side.

## Which archives are jar-mods

`JarModFinder` reads each archive of `mods/` that is not a Fabric, StationAPI, JarModAgent or 1.2.5 mod. A jar-mod is

- one that carries a copy of a class of the game. Another version of the game uses the same short names for other
  classes, so at least half of the copies must extend what the game's own class extends;
- one with classes and no mod class, a library other mods use;
- a ModLoader mod with a class another of these archives has in a different copy: a mod and its patch.

Any other ModLoader mod is left to ModLoader. The game's classes come from its JAR on the class path; a plan made with
no launch needs `-Dlazuria.game.jar=<the game's JAR>`. The installed Beta server supplies its game JAR
through `-Dfabric.gameJarPath`. An explicit `lazuria.game.jar` takes precedence over it.

## The order

Two archives with different copies of one class cannot both have it: the later one in the order does. `JarModOrder`
settles each pair, and the report says how (`conflict mods.jar-mod-order`):

1. **The player's line.** `[mods.over]` in [`lazuria.toml`](../reference/lazuria-toml.md#modsover).
2. **The loaders first.** ModLoaderMP, ModLoader over it, then Forge, known by their classes and not by a file's name.
3. **What the files show** (`JarModClues`), when every clue of the pair speaks for one order:

| Clue that B goes over A | Read from |
| --- | --- |
| Without B's copy the game stops | a class uses a field or a method that B's copy of the contested class has and A's has not; it decides alone, whatever the others say |
| B carries A whole, changed | all of A's classes are in B, A has a mod class and needs nothing of B |
| B is a patch of A | all of B's classes are in A, and B has no mod class |
| B holds what A added, and more | the classes, members, texts and numbers A's copy names and the game's does not are all in B's copy, with others |
| B was made with A there | B's copy names a class that only A brings |

4. **Else it is a question**, asked on [the choices screen](README.md#the-choices-screen). Where no one sees a screen
   the launch is refused, and the refusal names both archives, the classes they want and the line for each answer. An archive named a patch, a fix or a compatibility file that the clues would put under the
   other is a question too.

**A wrong guess is worse than a question**: a copy left out breaks its mod with no word of why. A pack of 177 jar-mods
with a known order is the measure. 170 classes there have different copies; the order found gives 129 of them to the same
archive as the pack, asks about 30 and differs on 11, six of them two copies of one shader mod.

ModLoader lists `mods/` itself. The jar-mods are left out of that listing (`BlockedMods`): their mod classes are in the
game already, and each would start twice.

## Lazuria starts first

The plan is made before Fabric Loader looks at the mods, by the launch entry (`lazuria.launch.Launch`), so the launcher
has to start that. Where a file sorts in `mods/` changes nothing. When Fabric Loader was started by itself and the
folder has mods, `StartedFirst` stops the game with the reason and the ways to fix it, before a world opens. A test that
starts the game with no plan passes `-Dlazuria.launch.unplanned=true`.
