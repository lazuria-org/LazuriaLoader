# Starting the game

## Check dependencies

On the client a classic entry that extends BaseMod or BaseModMp directly needs the
player's Beta ModLoader. A dedicated host is a client too. The original Beta server
supplies the API. When making a plan away from the game, set `-Dlazuria.game.jar`
to the official Beta JAR so jar-mod discovery can see the loader.

If `fabric.mod.json` lacks a mod id or ends inside a string or object, the plan
names the archive. Replace it with a complete copy. Fabric checks the rest of the format.

A Fabric mod that requires an exact numbered 1.x Minecraft release needs a Beta build.
The plan also lists required mod ids missing among the top-level mods and their
`provides` names. These are warnings, including in the launch log and the JSON
`warnings` list. Fabric can still find a bundled module and checks the full version
requirements when it starts. A clear plan cannot guarantee every dependency.

## The start's end

**With ModLoader and StationAPI installed, the game's start ends where it
opens its title screen.** The start (`Minecraft.init`) opens the title screen
as its last act; StationAPI's mods do their start's end work after it:
StationAPI registers the game's dimensions at the start's tail, then posts its
init-finished event and checks its registries once the start returns. A
ModLoader mod may run the whole game loop inside that title screen
(BetaTweaks' `GuiInitialHijack`, until a world opens), and a world opened from
there found no dimension, on a real client as on the host.

The mixin callbacks at the start's tail and right after the start, those that
ignore their `CallbackInfo`, move to just before each title screen opening, in
their order; then the loader records the mod dimensions (`StartEnd`).
Callbacks of another shape, and the loader's own hook at the start's end, stay
where they are. A title screen opening a mod wrapped (MixinExtras'
`@WrapOperation`: UniTweaks chooses the title screen) counts as an opening. A
launch without both changes nothing.

ModLoader itself starts earlier than on its own, where StationAPI's registries
are still open (`ModLoaderTiming`): right after the texture manager, before
the game makes its text renderer. A mod that measures text while it loads (a
button made in `mod_Nether`'s constructor, which Translated Legacy measures)
found none, so the game's text renderer is made first, as the game makes it
(`ModLoaderEarly`, rule `start.text-renderer`). The game then makes its own
game renderer over the one ModLoader and its mods had set, so the one they left
is made again after it: ModLoader's proxy, or a mod's over it. OverrideAPI's
gives a screen the buttons of other mods (`ModLoaderEarly`, rule
`start.mods-renderer`).

Without StationAPI the same screen kept the 1.2.5 mods waiting: they start at the end of the game's start, which came
after a world was open. **The 1.2.5 mods start before the title screen** (`StartSite`, rule `start.before-title`), and a
dedicated host opens its world only after that, so the world is made with their blocks.

## Java version

Some StationAPI mods are built for Java 21 (Accessory API, RetroAuth, the Good
mods) and Fabric refuses to start them on an older Java. Classic mods find the game through the game thread's task,
`Thread.target`, which Java 19 dropped (ModLoader's and OverrideAPI's
`getMinecraftInstance`), and search the field lists of `Thread` and `Field`
by name (OverrideAPI, BetaTweaks). For code written against the official names
(jar-mods, ModLoader mods), a lookup of `Thread.target` the JDK lacks gets a
stand-in whose read gives the thread's task, and the field lists of `Thread`
and `Field` hold the stand-ins too (`ThreadTargets`, `FinalFields`). On a Java
that still has the fields nothing is redirected, so a classic pack alone on Java 8
is unchanged. The launch opens `java.lang` to the loader, as it does for
jar-mods already.

## MixinExtras

Fabric Loader 0.19.3 carries MixinExtras 0.5.4, whose redirect wrapper reads
a `@Redirect`'s `at` as one annotation. A class file may hold it as an array
of one, which Mixin itself reads (Release Tweaks, Modern Sounds for Beta,
MinecraftCapes, Beta Cubic Chunks); 0.5.4 then stops the game's start with a
`ClassCastException` in `FactoryRedirectWrapperMixinTransformer`. The
loader's archives nest MixinExtras 0.5.5 (`build/deps.properties`), which
reads `at` as a list, and Fabric runs the newest copy of a nested mod, so 0.5.5
replaces 0.5.4 in each launch the loader is in. The two archives differ in
that one class, the version class and `fabric.mod.json`, so a launch whose
mods hold no array `at` (classic mods, the 1.2.5 mods) runs the same
injections as before. Moving to a later Fabric Loader is not needed for it.

## Mods that need a window

A dedicated host is a client with no window: its LWJGL is a null-GL one
whose `Display` opens nothing. A mod that replaces or patches LWJGL's
`Display` (LegacyFix patches it with javassist, Pylon swaps it for SDL through
its own LWJGL 3, Starac ships its own `Display` over LWJGL 3) cannot run
there, and it changes nothing the host owns: it registers no block, item,
entity or recipe and adds no packet. **A mod that needs a window is a client
mod: the host leaves it out and a player's windowed client keeps it.** The
loader cannot tell such a mod from its archive, so whoever makes the host's
folder leaves it out. A guest that runs it
joins the host: the id tables and the plan lines a guest compares
(`ids.same-tables`, `ids.same-plan`) name no archive by file, and such a mod
adds no entry to them. A headless test guest has no window either, so it runs
the host's mods.
