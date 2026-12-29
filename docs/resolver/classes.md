# Who owns a changed class

A game class can be replaced by a jar-mod, changed by the loader's compat
transforms and mixed into by StationAPI. The order is fixed:

1. jar-mod copy replaces the game's class (`REPLACE`, before Mixin), and gets
   the Fabric mods' access wideners Knot gave the game's class (a merged JAR
   would have given them the copy: Glass Networking widens `Minecraft.INSTANCE`);
   with several ecosystems installed, the copy of the class Fabric writes its
   mods' start into (`Minecraft`) starts them where its constructor ends
   (`FabricStart`), on a host, a guest and a player's client alike;
2. the copy is reshaped to the game's class shape so mixins find their
   targets (`jar-mod-compat`);
3. Mixin applies every mixin, MixinExtras' late injectors included;
4. the loader's `PATCH` transforms run on the result (`PipelineExtension`
   keeps them after MixinExtras), JarModAgent's transforms among them.

**The jar-mod's copy owns the code it rewrote.** With several ecosystems, an
injection of a Fabric mod's mixin into a class a jar-mod replaced is applied as
optional: an injection point the jar-mod's code no longer has (a call, a
constant, a string a classic pack's copy changed) leaves the copy's code as it is,
and a required one that injected nothing is named on the log
(`classes.jar-mod-code <class>: <mixin>.<handler> found no injection point`;
`JarModInjections`). The mixin's other targets keep their requirements. In a
mix of the three ecosystems 62 injections are named so, among them Translated Legacy's pause
menu strings and Better Than Wolves' cake (a classic pack's own Better Than Wolves
rewrote the cake).

**A mixin that took a code site first keeps it.** JarModAgent's transforms run
after the mixins (step 4); with several ecosystems one whose target is gone is
logged by its library and skipped, where the library would end the process
(UniTweaks' front view over FrontViewMod's: `AgentLibrary`, rule
`classes.agent-after-mixins`).

**A call two mods redirect belongs to the redirect Mixin applies first.**
Mixin replaces a call once: a later `@Redirect` of the same call finds
nothing and, when required, ends the game's start. Before Mixin applies a
class's mixins, a redirect whose call (its target method, its point's kind and
the member it redirects, read through its mixin's refmap) an earlier mixin of
another mod also redirects is applied as optional; once the class is done, one
that redirected nothing is named (`classes.redirect-owner: <class>: <mixin>.<handler>
(<config>) redirects a call <mixin>.<handler> (<config>) redirected first; the
first redirect stands`; `RedirectOwners`). Customizable Player Models
redirects the cape texture call MinecraftCapes redirects; Accessory API
redirects the inventory screen's title text Animated Menu redirects (each
the first, by Mixin's order). The losing mod's other handlers apply.

**A method a mod's mixin overwrites belongs to that mixin.** Mixin refuses
another mixin's injection into a method a mixin merged over the class's own
(an `@Overwrite`, or a concrete method of the same name and descriptor),
unless the injecting mixin's priority is above the overwriting one's or the
point is a plain `HEAD`, `RETURN` or `TAIL`; the refusal ends the game's
start. Before Mixin applies a class's mixins, such an injection is left out of
that class, named (`classes.overwrite-owner: <class>: <mixin>.<handler>
(<config>) injects into <method>, which <mixin> (<config>) overwrites; the
overwrite stands`; `OverwriteOwners`): New Frontier Craft's ice block replaces
the break that melts ice into water, and Midas Touch's hook in that melt
stays out. The overwrite is the mod's own rewrite of the method, as a jar-mod's
copy is (above).

Both rules hold in any launch, one ecosystem too, and act only where Mixin
would end the game's start: a launch that starts without them applies the same
injections with them, and only gains the named lines of redirects that lost a
call (StationAPI pack alone: FOV Slider's FOV read, which RetroSprint redirects first
and which FOV Slider leaves optional).

**A mixin's own state is made before the jar-mod's constructor body.** With
several ecosystems, in a game class a jar-mod replaced, a Fabric mod's handler
at a constructor's tail whose only work is putting new objects, made with no
arguments, in fields its mixin added runs right after the super constructor
(`MixinStateFirst`, rule `classes.mixin-state-first`). The jar-mod's copy owns
the constructor's body, and that body can reach the mod's other handlers
before the tail: a classic pack's World makes its spawn area inside its
constructor, a TelsTerrain spring flowing there drops an item, and Good
Clumps' entity handler gave it to an item tracker its tail had not made yet
("itemTracker is null"). A handler that reads anything, takes an argument or
sets a field the class had, and a constructor that hands over to another of
its own, stay where Mixin put them; each move is logged
(`classes.mixin-state-first: <class>: <handler> makes its mixin's state after
the super constructor`).

**A method a jar-mod's copy adds runs as the `super` of a mixin's override.**
A mixin's method the game's class does not declare is an override that calls
`super`. Where a jar-mod's copy of the class declares it, Mixin takes the
copy's for the game's and puts the mixin's over it. PlayerAPI's copy of the
client's player adds the death that tells each mod's player base; Good Death
Messages' override took its place, and no classic mod heard of a death:
Accessory Drop left the Aether's accessories where they were. The copy's method
keeps a name of its own and the mixin's `super` call goes to it
(`JarModSuper`, rule `classes.jar-mod-super`), each one named
(`classes.jar-mod-super: <class>: a mixin's <method> calls the jar-mod's, which
it would have replaced`). A method the game's class declares too is the
overwriting mixin's (above), and one that calls no `super` replaces the copy's,
which the line then says.

**An abstract method a mixin adds answers nothing in a subclass that lacks
it.** A mod that adds an abstract method to a game class writes it for the
subclasses it knows, the game's. Another ecosystem's mod brings subclasses of
its own, and the first call on one ends the game: Better Than Modern asks each
animal for its breeding food as a player clicks it with an item, and
Thaumcraft's travelling trunk is an animal. With several ecosystems the method
gets a body that answers an empty list, set or map, zero or null
(`MixinAbstracts`, rule `classes.mixin-abstract`), each one named
(`classes.mixin-abstract: <class>: a mixin's <method> answers nothing in a
subclass that lacks it`). The subclasses that have the method keep theirs.

**The achievements screen belongs to a jar-mod copy that keeps its own
pages.** A classic pack's achievements screen pages through Shockah's page list
(`ACPage`, `SAPI.acPageNext`), and StationAPI's achievements screen mixin
adds a second page list to the same screen: its own previous and next
buttons and title, and hooks in the screen's drawing that look for the game's
code the copy rewrote (the StationAPI audit's 3 failing parts: one found no
injection point, two landed elsewhere). With several ecosystems, when the copy
that replaced the game's screen calls Shockah's page list, StationAPI's
achievements screen mixin stays out of it, each removal logged
(`classes.achievements-owner: <class>: <mixin> stays out of the jar-mod's
achievements screen`; `AchievementsOwner`), and the first time the screen is
made, each StationAPI page but the game's own becomes a page of the copy's list
with its title and achievements (`AchievementPages`, rule
`classes.achievements-pages`): Tropicraft's, Fishin' Food Tweaks' and What Are
You Scoring's pages are pages of a classic pack's screen. StationAPI's per-page
background is not drawn there; the copy draws its own. Other mixins into the
screen, a copy without its own pages and a single-ecosystem launch are
unchanged.

**A class name belongs to the classic mod that has it; a 1.2.5 archive that
has the same name moves to its own namespace.** One class loader holds one
class per name. A 1.2.5 build of a mod a classic pack also ships (BuildCraft,
RedPower, IC2) is the same mod and does not load at all ("The same mod",
above); the namespace is for a 1.2.5 archive of another mod whose class names
a classic archive also has. When a classic archive (a jar-mod or a Beta ModLoader mod) has a class
name a 1.2.5 archive also has, the bridge moves that archive's classes under
`era125/` before it translates them, and with it each 1.2.5 archive that
shares a named package with a moved one (BuildCraft's modules and its core
share `buildcraft/`, and package access crosses archives). The references of
every 1.2.5 archive follow, and so do their string constants that spell a
moved class, dotted or slashed (`Class.forName`, `isModLoaded`): IC2 finds the
1.2.5 BuildCraft it was built for. A name a mod builds while it runs, and a
moved mod class's simple name, go through `MovedNames` (rule
`classes.era125-asked`): IC2 finds its own BuildCraft part, and Railcraft finds
IC2. A 1.2.5 game class an archive carries keeps
its name; resources keep their paths. A 1.2.5 archive in `mods/` is never
the `mods/` copy of a jar-mod's class (the copy Beta's ModLoader would load
first): Beta's ModLoader, scanning `mods/`, gets the jar-mod's class by that
name (`JarModAdapter`). Each moved archive is logged
(`classes.era125-namespace: <archive> moves its classes under era125/`), and a
1.2.5 mod's registry owner carries the moved name
(`bridge-1.2.5:era125.mod_BuildCraftCore`). Without a collision nothing moves
(`Namespace125`). **A moved class gets the game's own folder.** The move is
for class names; the one 1.2.5 archive whose files a classic mod also keeps
is a build of that mod (both BuildCraft builds keep
`buildcraft/config/buildcraft.cfg`, both RedPowers `config/redpower.cfg`),
which the same-mod rule never runs beside it and which keeps its files in
`era125/` beside its namesake (`mods.copy-files`). Forestry, Thaumcraft, Railcraft
and Extra Bees move for the BuildCraft API classes they carry, and Forestry
finds Extra Bees by scanning the game's `mods/` (before, a moved class got
`era125/` in the game's folder, and the mix's Forestry scanned an empty
`era125/mods`: Extra Bees never started). The copy of a mod another
ecosystem also has keeps its files in `era125/` by its own rule, not by the
move (`mods.copy-files`, "The same mod"); the resolver reads the Forge
configuration files under `era125/` as reservations (classic id sources,
above).

A JarModAgent mod's own classes look the game up as a jar-mod does, in
official names and through `Thread.target` (FrontViewMod's `getMC`). When the
game runs in other names, they get the same reflection redirect as jar-mods
(`JarModAgentAdapter`, rule `reflect.agent-mods`); without it the guest's
front view stops the frame with a missing game.

In step 2 a copy's code that means what the game's code means, in another
form, goes back to the game's form where StationAPI's mixins look for it, so
StationAPI's change lands and the jar-mod keeps its own: a renamed private
field (ItemNBT's tag map), an enum constructor that repeats the name and
ordinal (the Aether paxels' tool materials), ItemNBT's four-argument item stack
(the game's constructor, then its tag), ID Resolver's `instanceof ItemBlock`
in the two methods where StationAPI redirects the game's id test, and a table
length where the game has 256 (`Members`, `GameCalls`, `WidthSites`). Block ID
Expansion's furnace, in Forge's form, adds the result's count to the output
where the game adds one; StationAPI's furnace mixin turns the first constant one
of that method into the result's count it read at the first count read, so on
the copy it turned the input's decrement and stopped the host's tick on a null
result the first time an item cooked into an empty slot. The copy adds the
game's one and StationAPI makes it the result's count, the same sum
(`FurnaceCounts`). A copy's
method loses its local variable names where the game's method has none: Mixin
then names each local by its slot (`var3`), as in the game's method, where a
mod's mixin looks for that name (Entity Render Distance; `ClassShape`).
Later branches in the guest chunk, sound manager and sheet hooks take compressed stack map
frames only on class version 50 or higher. A copy reshaped to Beta's version 49 may still
have that version when the hook runs, and ASM refuses the frame before the class is written
(`GuestWorldTests.testBranchesAfterTheGameShapeHasBeenRestored`).

Forge's tessellator keeps its growing buffer's size in `rawBufferSize`, which
takes the game's size field name so StationAPI grows the buffer Forge grows;
a classic pack's copies (with the shaders mod's changes) also keep a static native
size under that game name, which gives the name up (`ForgeTessellator`).
Without it StationAPI kept growing the static size while Forge shrank the
buffer, and a guest's chunk drawing wrote past it.

**A transform that rewrites a class must run after step 3.** Rewriting before
MixinExtras' late injectors drops them without an error.
