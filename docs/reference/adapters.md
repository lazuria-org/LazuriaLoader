# lazuria-loader adapter SPI (version 1)

The lazuria-loader core finds mod archives, hands each one to the adapter that claims it, runs a
class transform pipeline, and fires lifecycle and game events. An adapter teaches the core one
mod ecosystem: ModLoader and ModLoaderMP, jar-mods, StationAPI through the bridge, 1.2.5 mods
through the 1.2.5 bridge.

The SPI is the package `lazuria.api` (`src/api/java`). It is compiled to Java 8 bytecode
(`--release 8`), depends on the JDK only, and is the same on every host:

| Host | Runs the core on | Runtime namespace |
| --- | --- | --- |
| `ornithe` (default) | Fabric Loader + Calamus gen2 intermediary, official JAR | `intermediary`, or the side's official names for classic packs (below) |
| `babric` (fallback) | Fabric Loader + Babric intermediary | `babric-intermediary` |

An adapter never names its host. It reads the runtime namespace from `Mappings` and names game
classes through it.

### Runtime names on Ornithe

Classic packs run under the names their code was written against. The setting `runtime-names`
(`auto`, `official`, `intermediary`; system property `lazuria.runtime-names`, else
`config/lazuria-loader.properties`) picks the namespace before Knot starts:

| `auto` finds | Runtime namespace |
| --- | --- |
| a Fabric mod that names `stationapi` | `intermediary` |
| any other Fabric mod in `mods/` (not an adapter archive, not one a pre-discovery step withholds) | `intermediary`: Fabric Loader remaps a mod's intermediary names only in development, so under official names its first game class would not load |
| a jar-mod, or (client) a `mods/` archive with a root `mod_*` class | `clientOfficial` / `serverOfficial` |
| anything else | `intermediary` |

Knot reads its namespace before any mod loads, so the choice is made by the launch entry
`lazuria.launch.Launch client|server [game arguments]` (`lazuria-loader-launch-<version>.jar`
on the class path, in place of `KnotClient`/`KnotServer`). It sets
`fabric.runtimeMappingNamespace`, `fabric.fixPackageAccess=true`, and for official names or a game
folder with jar-mods `fabric.loader.useCompatibilityClassLoader=true`; a value given on the
command line wins. The
core checks the choice again at boot: a mismatch is a `names.mode` warning under `auto` and fatal
when the setting is explicit. Under official names the bridge mixin targets the official classes,
the generated hook patches are applied in intermediary names and mapped back, and no reflection
redirect is needed. The server's reimplemented ModLoader API is compiled to intermediary, so a
server without a jar-mod ModLoader keeps `intermediary` under `auto`.

## Stability rules

- `Adapter.SPI_VERSION` is `1`. A change that breaks a compiled adapter raises it; the core
  refuses an adapter whose `spiVersion()` differs.
- Additions are new default methods or new types only. Nothing in version 1 is removed or renamed
  while version 1 is current.
- Every call happens on the thread that boots the core or fires the event. The core starts no
  threads and keeps no hash-ordered state that reaches the game: every list it returns is in a
  documented order.
- Errors fail closed. An adapter throws `LoaderException` (or reports `FATAL`); the core stops
  the boot and writes the diagnostics report.

## Packaging and registration

An adapter archive lists its implementation in
`META-INF/services/lazuria.api.Adapter` (`java.util.ServiceLoader`). On the Ornithe host
an adapter archive is also a Fabric mod (a `fabric.mod.json` with no entrypoints), so Knot puts it
on the game class path. Built-in adapters (`modloader`, `jarmod`) ship inside the loader archive.

```java
public interface Adapter {
    int SPI_VERSION = 1;
    String id();                                  // [a-z0-9-]+, unique
    default int spiVersion() { return SPI_VERSION; }
    int priority();                               // lower claims first
    Claim classify(Archive archive, Environment environment);
    void configure(AdapterContext context);
}
```

Adapter ids in use: `jarmod` (priority 100), `jarmodagent` (150), `modloader` (200), `stationapi-bridge` (300),
`bridge-1.2.5` (400, [bridge-125.md](bridge-125.md)). Pick a free priority for a new adapter; equal priorities that claim the same
archive are a fatal conflict. `modloader` claims a `mods/` archive with a root `mod_` class only
when that class is a Beta ModLoader mod: a class that declares `load()` and `getVersion()` (the
1.2.5 ModLoader/Forge `BaseMod` shape) is left to a later adapter.

## Boot sequence

| Step | Core does | Adapter sees |
| --- | --- | --- |
| 0. pre-discovery | the launch entry runs its pre-discovery steps before Knot (below) | nothing |
| 1. discover | lists `mods/` and the jar-mod list (below), hashes every archive | nothing |
| 2. classify | asks every adapter, in priority order, about every archive | `classify` |
| 3. configure | calls each adapter in priority order | `configure`: register transforms, remaps, class path, listeners |
| 4. seal | freezes the GAME transform target set | nothing; later GAME registrations throw |
| 5. game runs | runs the pipeline as classes load, fires hook events | transforms, listeners |
| 6. init site | fires `mod.pre-init`, `mod.init`, `mod.post-init`, `init.finished` | listeners |

Steps 1 to 4 run before the first game class is loaded. On Ornithe they run from the loader's
Mixin config plugin, the first loader code Knot executes.

## Archive discovery and classification

Sources, in this order:

1. The jar-mods. `<gameDir>/jarmods.list` names them: one archive path per line, relative to `gameDir`, in install order
   (MultiMC's jar-mod order; the last listed archive wins a class both contain). Blank lines and
   lines starting with `#` are skipped. With no such file they are the ones the plan found in `mods/`, in
   the order it settled ([jar-mods.md](../resolver/jar-mods.md)). Origin `JARMODS`.
2. `<gameDir>/mods/`: every other regular file ending in `.jar` or `.zip`, sorted by file name in
   `String.compareTo` order (never `File.listFiles` order). Origin `MODS`. Directories are not
   archives in version 1.
3. Host-owned archives (Fabric mods with a `fabric.mod.json`) are listed with origin `HOST`. They
   are never offered to `classify`; adapters may read them through `AdapterContext.archives()`.

Pre-discovery: before Knot discovers Fabric mods, the launch entry runs `lazuria.launch.PreDiscovery`
steps (its own, then any `ServiceLoader` provider on the launch class path). A step may withhold a
`mods/` archive that an adapter starts itself, not as a Fabric mod: Fabric skips it by its
`fabric.mod.json` id (`fabric.debug.disableModIds`), the system property
`lazuria.launch.withheld` lists it as `owner=path`, and the core offers it to `classify` with
origin `MODS` even though it has a `fabric.mod.json`. The launch entry's own step asks the player's
JarModAgent (`SpecialPatcher.handleSpecialMod`) which archives the agent starts itself.

`Archive` gives the file name, path, SHA-256, origin, install order, sorted entry names and entry
bytes. Archives are read-only. `AdapterContext.derive(fileName, entries[, source])` builds a `DERIVED`
archive from entries (a merged jar-mod set, a filtered copy); it can be remapped and added to the
class path like a discovered one. `Archive.derivedFrom()` names the archive a derived one was made
from (a remap's input, or the `source` passed to `derive`). `AdapterContext.gameClassBytes(name)`
reads a game class file in the runtime namespace without defining it;
`Archive.entryOrder()` lists the entries in the order the file stores them, the order a mod loader
walking its own archive sees, and `derive(fileName, entries, source, order)` writes a derived
archive (and its class-path copy) in a given order; `jarmod` stores its added classes in MultiMC's
merged-JAR order, so ModLoader initialises mods in the original order. it is `null` for anything
that is not one of the game's own classes, which is how adapters tell game classes from others in
every namespace.

`classify(archive, environment)` returns `Claim.none()` or `Claim.own(kind)`, where `kind` is a
short label recorded in the report (`modloader-mod`, `jar-mod`, `stationapi-mod`, ...). It must be
a pure function of the archive and the environment. The first adapter in priority order that owns
an archive gets it; a later adapter that also owns it is recorded as `classify.shadowed` (INFO).
Two adapters with the same priority owning one archive is `classify.conflict` (FATAL). An archive
no adapter owns is `classify.unclaimed` (WARNING) and is not loaded.

## Class transform pipeline

```java
public interface ClassTransform {
    enum Phase { REPLACE, REMAP, HOOKS, PATCH, OBSERVE }
    enum Scope { GAME, MOD, ANY }
    byte[] transform(String name, byte[] bytes);  // null means unchanged
}

context.transforms().register(id, phase, priority, scope, targets, transform);
```

- `name` is the internal class name (`a/b/C`) in the runtime namespace.
- `GAME` classes are the game's own; `MOD` classes come from archives added to the class path by an
  adapter (`ClassPath.add`). `ANY` is both.
- `targets` is the set of internal names the transform may change, or `null` for every class. A
  `GAME` or `ANY` transform with `null` targets may only use phase `OBSERVE`: the host must know
  which game classes it will change before the first one loads (on Ornithe it selects them for its
  Mixin bridge at step 4).
- Order: phase in the order listed, then `priority` ascending, then adapter priority, then
  registration order. The order is total and recorded in the report.

| Phase | Use | Example |
| --- | --- | --- |
| `REPLACE` | whole-class replacement | jar-mod overlays, ModLoader base-class edits |
| `REMAP` | rename a class from another namespace | rarely needed: archives are remapped as a whole (below) |
| `HOOKS` | the hook patches generated from the hook-surface IDL | `server.started`, `world.chunk-populated` |
| `PATCH` | an adapter's own bytecode edits | redirecting a mod's `Class.forName` with obfuscated names |
| `OBSERVE` | read-only checks; must return `null` | hazard scans, coverage of base-class edits |

A transform that changes a class outside its declared targets is a FATAL `transform.undeclared`.
The core keeps the input and output SHA-256 of every changed class, by transform id, in the
report, so a Worldline run can show which transforms touched what.

An archive can match even when an overlay or a preceding edit has changed a method. When a hosted or inventory
patch, the lore or portal key, death inventory or bridge bow cannot find its site, warn with the patch and class
and leave the preceding bytes in place. An unchanged class must not count as a successful bow edit.

## The player's own ModLoader, ModLoaderMP and Forge

Jar-mods are applied as the player installed them, the original loaders included:

- `jarmod` merges every jar-mod in order, ModLoader, ModLoaderMP and Forge
  jar-mods too. A jar-mod copy of a class the loader itself ships (the server's reimplemented
  ModLoader API) replaces that class, so the player's own class runs.
- `modloader` on the **client** reimplements nothing. It claims `mods/` archives with a Beta
  `mod_` class, remaps them and puts them on the class path, where the player's ModLoader finds
  them by name. With no ModLoader jar-mod it reports `modloader.no-modloader` (WARNING).
- `modloader` on the **server** runs its reimplemented API only when no jar-mod carries
  `ModLoader.class` and `BaseMod.class`. With one, it reports `modloader.pass-through` and only
  remaps and adds its `mods/` archives. Known gap: the player's server ModLoader then reads the
  loader archive as its own code source, so it finds `mod_` classes in `mods/` but not inside
  jar-mods.
- `jarmodagent` claims a `mods/` archive whose manifest names JarModAgent transformer lists
  (`JarModAgent-Transforms`, one class per line) and refmaps (`JarModAgent-Refmaps`). It runs the
  transformers through the player's own JarModAgent archive (the `jarmodagent.jar` setting, else
  the one `JarModAgent*.jar` in the game directory; fatal `jarmodagent.no-agent` without one), from a
  class loader of its own: the loader ships none of that library. One manager holds every
  transformer; each refmap rewrites its transformer's annotation strings first, and the library's
  Mixin translator runs when the archive has it. The transformers' targets, game classes and
  jar-mod classes, get one `PATCH` transform; the archives and the library's run-time callback class
  join the class path. The transformers name official members: under intermediary names (a pack with
  StationAPI) each class they target is mapped to official names for them and their result mapped back,
  and the archives join the class path remapped from official names, as jar-mods do (fatal
  `jarmodagent.names` on a host that cannot map a single class). Agent initializers
  (`JarModAgent-Initializers`) are reported, not run.
  It also claims the archives the pre-discovery step withheld for it (kind `jarmodagent-special`)
  and starts them as the agent does: each goes to the agent's `SpecialPatcher.handleSpecialMod`,
  then `postHandle` runs with an `Instrumentation` stand-in whose system class path is a class
  loader of the adapter's (looking in its own archives first, so an archive's own libraries win),
  and the special transformers it built run over every game class, fed the dotted official name and
  the class in official names, as one `PATCH` transform. The archives join the game's class path for the classes patched code calls
  (fatal `jarmodagent.special` when the agent cannot start them).

Code written for the official names sees official names. `Mappings.reflectionNames("official")`
is a `PATCH` transform the adapters register over the classes they add or replace (`null` when the
runtime namespace is the official one). It sends these calls to `ReflectNames`:

| Call | Effect for a game class or member |
| --- | --- |
| `Class.forName`, `ClassLoader.loadClass` | an official class name loads the runtime class |
| `Class.getDeclaredField`, `getField`, `getDeclaredMethod`, `getMethod` | an official member name finds the runtime member |
| `Class.getName`, `getSimpleName`, `StackTraceElement.getClassName` | report the official class name |
| `Field.getName`, `Method.getName` | report the official member name |
| `Unsafe.defineAnonymousClass` | a class built at run time in official names is remapped before it is defined |
| `Class.getDeclaredField(Field.class, "modifiers")`, `Field.getInt`, `setInt`, `set` | on Java 12 and later, where the JDK hides `Field.modifiers`, a stand-in: clearing `final` through it lets `Field.set` write a static final field (ModLoader's armour list), as on Java 8 |

Anything else, or a lookup the mapped name does not satisfy, is the plain JDK call. On Ornithe a
game class a jar-mod replaced gets Fabric's package-access widening again (every non-private member
public), as every other game class has it: jar-mods were written in the game's default package.
Mixin's metadata of that class (`ClassInfo`) is the replaced class's too, so another mod's mixin
into it sees the members it really has.

Launch setting: some jar-mods cast the game class loader to `URLClassLoader`. The launch entry
sets `-Dfabric.loader.useCompatibilityClassLoader=true` for official names and whenever the game folder
has a jar-mod (a classic pack with StationAPI runs under intermediary names); started another way,
pass it to Knot, since Knot reads it before the loader boots.

## StationAPI (`stationapi-bridge`)

StationAPI and its mods are Fabric mods compiled against Babric's intermediary names
(`net/minecraft/class_17`). Fabric loads a mod only in the host's runtime namespace, Calamus gen2
on Ornithe (`net/minecraft/unmapped/C_...`), so as they are, none of their mixins find a target.
The launch entry remaps them before Fabric looks. With no archive that names Babric classes in
`mods/`, nothing below happens and nothing changes.

**What the instance needs** (a missing one stops the launch with its name; Fabric checks the Java version):

| Need | Why |
| --- | --- |
| Java 17 or later | StationAPI's classes are Java 17 bytecode |
| `intermediary-upstream-b1.7.3-v2.jar` in the game directory (or `-Dlazuria.stationapi.mappings=PATH`) | Babric's mappings, from `maven.glass-launcher.net/babric`; kept off the class path, where Fabric would read them as the host's |
| Babric's instance libraries on the class path: log4j-api and log4j-core 2.16.0, slf4j-api 1.8.0-beta4, gson 2.8.9, guava 31.0.1-jre, failureaccess 1.0.1, commons-lang3 3.12.0, commons-io 2.11.0, commons-codec 1.15 | StationAPI calls them; Babric's launcher profile provides them |
| `--add-opens java.base/java.net=ALL-UNNAMED`, only with jar-mods | ModLoader opens `URLClassLoader.addURL`, which Java 17 refuses |

**What the launch step does.** Every Fabric archive of `mods/` goes to `.lazuria/stationapi/mods/`
under its own name; the step sets `fabric.modsFolder` to that folder. An archive that names Babric
classes is remapped: class files through their constant pool (names, descriptors, strings, mixin
annotation values), `fabric.mod.json`, mixin configs, refmaps and access wideners, and the archives
nested under `META-INF/jars/`. Other archives are copied unchanged. The join of the two mappings
fails closed: each Babric class must meet exactly one Calamus class through the official names, and
each `field_N`/`method_N` exactly one Calamus member. `bridge.report` lists each archive with its
input and output SHA-256; an unchanged input keeps its output on the next launch. StationAPI itself
is not patched: its classes only change names. Under `runtime-names=auto` a StationAPI mod selects
intermediary names (table above).

**The adapter** claims nothing (Fabric owns the archives). It copies the step's report and fails
closed when the bridged archives cannot run:

| Code | Severity | When |
| --- | --- | --- |
| `stationapi.bridged`, `stationapi.kept` | INFO | an archive the step remapped now, or kept from the last launch |
| `stationapi.unknown-members` | INFO | `field_N`-shaped names Babric does not have (StationAPI's own), left as they are |
| `stationapi.unbridged` | FATAL | a Fabric archive names Babric classes and the step did not remap it (the game was not started through `Launch`) |
| `stationapi.names` | FATAL | the runtime namespace is not intermediary |

### StationAPI with jar-mods

StationAPI's mixins were written against the game's own classes. A jar-mod (ModLoader, ModLoaderMP,
Forge) replaces some of them with a recompiled copy, so an injector can miss its target. The adapter
patches the copy, never StationAPI or the jar-mod's file: a `REPLACE` transform (`jar-mod-compat`)
runs after the jar-mod's copy is in place and before Mixin reads it. It is registered only when
bridged StationAPI archives and jar-mods are both present.

Policy, smallest change first:

1. **Give the copy the game's shape.** Every replaced class gets the game's class version, without
   stack map frames (Mixin counts frames as instructions when it shifts an injection point). Each
   method with a game counterpart takes the game's local slots: instructions are aligned with the
   original, each local takes the slot its counterpart uses, and the renaming is kept only if every
   load still reads the same stores. A double local the decompiler folded from an int is unfolded
   when that brings the copy closer to the original. The code computes the same values. A Forge-form
   furnace that adds the result's count to the output adds the game's one, which StationAPI's furnace
   makes the result's count (`FurnaceCounts`).
2. **Give back a member the jar-mod removed**, when StationAPI reaches it: Forge's tessellator gets
   the game's buffer size field (Forge's growing buffer, under the game's name) and the constructor
   taking a size; its buffer is allocated where Forge drops it.
3. **Let StationAPI size the block and item tables.** StationAPI's flattening grows the block and item
   tables with each id its registries hand out and replaces the game's width constants (256 blocks, 32000
   items, the 8-bit metadata shift of a block event) with their size. A jar-mod that widened the same
   tables itself (Block ID Expansion's 32000-entry block arrays, a table's own `length`, Forge's 16-bit
   block event) leaves those `@ModifyConstant`s nothing to replace. Where the copy's code matches the
   game's around a constant one of StationAPI's `@ModifyConstant`s names, and the copy has a larger
   constant or a table's length in its place, the copy gets the game's constant back; StationAPI's mixin
   then gives that place its tables' size, for the jar-mod's ids and its own.
4. **Keep both owners' calls** where both change one call. In Forge's interaction managers the
   game's call is made again for StationAPI's redirect and item hook; the answer is StationAPI's for a
   block a StationAPI mod defines, Forge's for every other block (`StationBlocks`).

Each patch is a `stationapi.compat` finding. The check is `java src/playtest/probes/accept/StationApiAudit.java
[JARMODS_DIR | jarmods.list]`: it boots class loading with the mods in `local/stationapi/mods/`, has
Mixin apply every StationAPI mixin, and lists each injector, accessor, shadow or mixin that fails, with
Mixin's reason; it exits 1 when any fails. With jar-mods it also runs once without them and compares
how often each injector applied: an injector a mod marks optional matches nothing in a jar-mod's copy
without an error, and is listed as `silent` when it applies fewer times than without the jar-mods.

| Jar-mods (StationAPI 2.0.0-alpha.6.5, Stone Walls) | Failing before | Failing now |
| --- | --- | --- |
| ModLoader, ModLoaderMP, Forge 1.0.7 | 13 | 0 |
| ModLoader, ModLoaderMP, Forge 1.0.6 | 13 | 0 |
| the full jar-mod list of a classic pack | 59 | 20 |
| the same list, with 22 more StationAPI mods | 36 | 20 |

The failures counted before and now include the `silent` ones.

**Start.** A headless host with StationAPI, Stone Walls, ModLoaderMP, ModLoader and Forge 1.0.7
starts and ticks a world: ModLoader starts before StationAPI freezes its registries, and the loader's
`PATCH` transforms run after MixinExtras' late injectors (docs/resolver/README.md). A classic pack's other
jar-mods (Block ID Expansion, ForgeGLSL, PlayerAPI, a dimension API) still break 20 injectors: 11 fail
outright and 9 apply fewer times. A windowed client and a server are not tested.

## Remap hooks

```java
Mappings m = context.mappings();
m.runtimeNamespace();                          // "intermediary" on Ornithe
m.mapClass("official", "lb");                  // net/minecraft/unmapped/C_...
m.mapMethod("official", owner, name, desc);    // resolved through the class hierarchy
m.mapField("official", owner, name, desc);
m.mapDescriptor("official", desc);
Archive r = m.remap(archive, "official");      // every class and listed resource, cached by SHA-256
m.addTiny(stream, fromNamespace, toNamespace); // an extra namespace (babric-intermediary, 1.2.5)
m.addRemapHook(fromNamespace, hook);           // refmaps, reflection strings, manifests
```

Namespaces every host provides: `official` (the side's obfuscated names: `clientOfficial` or
`serverOfficial` of Calamus gen2), `intermediary` (Calamus gen2) and the runtime namespace.
`named` (Feather) is available when its mappings are on the class path; adapters must not depend on
it at run time.

Member lookups walk the class hierarchy of the source namespace: a mod class that calls an inherited
game method gets the declaring class's mapping. Names with no mapping stay unchanged. `remap`
writes nothing beside the game: the remapped archive lives in `<cacheDir>/remap/<sha256>-<ns>.jar`.

`RemapHook.resource(path, bytes)` rewrites non-class entries (a mixin refmap, a `fabric.mod.json`);
`RemapHook.afterClass(name, bytes)` sees each remapped class. Hooks run in registration order.

## Mod lifecycle phases and events

Lifecycle and game events share one bus. Ids are the event names of the hook-surface IDL
(`contracts/hooks/surface.idl` in Worldline, plus the loader sites in `src/hooks/`):

| Id | When |
| --- | --- |
| `mod.pre-init` | at the init site, before any adapter loads its mods' main classes |
| `mod.init` | adapters instantiate and register their mods |
| `mod.post-init` | after every `mod.init` listener (ModLoader's `ModsLoaded`) |
| `init.finished` | the last lifecycle event; registries are complete |
| `server.started` | server: in `startServer`, right after the console command handler exists |
| `server.tick` | server: once per run-loop pass, before the ticks of that pass |
| `client.started` | client: at the end of `Minecraft.init`, before the first frame |
| `client.tick` | client: once per game tick, after the vanilla tick |
| `worldgen.chunk-populate` | server: after a chunk's vanilla population (world, generator, chunk x, chunk z) |
| `worldgen.local-populate` | client: the same point in the client's own chunk cache (single player, a Lazuria host) |
| `player.login` | server: after a player is added to the world at login |
| `network.packet` | a packet whose id an adapter registered was received |

The init site is `server.started` on the server and `client.started` on the client: the core
fires the four lifecycle events there, in order, before the site's own listeners. Each lifecycle
event carries the init site's arguments (the `MinecraftServer`, or the `Minecraft` client). The IDL lists
every site with its target method; the table above is the subset every host fires in version 1.

```java
context.events().on("server.tick", priority, event -> { ... });
Event e = context.events().fire("modloader.custom", args...);  // adapter-local ids: "<adapter>.<name>"
```

An `Event` carries its id, its arguments in IDL parameter order (game objects as themselves),
`cancel()` for cancellable events, and a result slot. Listeners run by priority ascending, then
registration order. A listener's exception stops the game (FATAL `event.failed`) unless the event
id is listed as tolerant in the IDL.

## Registry facade

```java
Registries r = context.registries();
r.register(Registries.Kind.BLOCK, owner, key, id, handle);
r.lookup(Registries.Kind.ENTITY, id);
r.firstFree(Registries.Kind.ENTITY, 1, 255);
r.snapshot();                                  // sorted by kind, then id
```

Kinds: `BLOCK`, `ITEM`, `ENTITY`, `TILE_ENTITY`, `PACKET`. `owner` is the adapter id plus the mod
id (`modloader:mod_Foo`), `key` the name the mod gave (or its class name).

- `BLOCK` and `ITEM`: the game registers them in its constructors; `register` records the
  registration and checks the id. A taken id is FATAL `registry.conflict`, as the game itself throws
  for a block id that is in use.
- `ENTITY`, `TILE_ENTITY` and `PACKET`: `register` also performs the game registration (the
  entity class-to-name-to-id maps, the TileEntity id map, the packet id maps with its
  directions). `handle` is the `Class`. A TileEntity has no numeric id in the game: pass a
  negative id and the facade numbers TileEntities in registration order. For `PACKET`, `register(kind, owner, key, id, handle)`
  takes the directions from `key` (`both`, `clientbound`, `serverbound`).
- `snapshot()` is what Worldline's `r` lines and the Pack Doctor's ID table read.

### Block ids above 255

Beta stores one byte per block. With `ids.remap` on, the core listens on the
`registry.block-id` site (the head of the game's block constructor): a block constructed with an id
above 255 gets the highest Beta id (1-255) no block holds yet, the rule Forge uses for an id it has
to choose, and the choice is kept in `<gameDir>/lazuria/block-ids.txt` (`block <requested> <id>`) so
the next start and the worlds saved with it keep it. Ids at or below 255 are never changed.
It fails closed: `ids.block-full` when no Beta id is free, `ids.block-taken` when a block asks for an
id the table gave away. Item ids need no remap: Beta items already reach 32,000.

`ids.remap` is `auto` (on for a server that loads mod archives, off otherwise), `on` or `off`. Not
yet done: sending the server's table to clients at login; until then a client gets the same ids
only from the same sidecar, mod set and order.

### Wide block ids (`ids.extend`)

`ids.extend=on` (off by default; with it off the `wide-ids` adapter registers nothing) gives both
sides block ids up to 32,000, for packs whose blocks do not fit the Beta range; the remap above
stays the fallback for packs that fit, and is off while wide ids are on.

- **Storage.** Where the game keeps one byte per block, the adapter widens the game's 256-entry
  block and mined-block tables to 32,000 and gives the chunk class a high byte per block
  (`WideChunk`): the chunk's getter and setters move to new names, and methods under the game's
  names compose the full id. Between ids below 256 the game's own code runs unchanged. Where the
  game's tables are wide already (a jar-mod that widens them), storage stays the game's; then a
  chunk packet, which writes low bytes only, leaves that storage's high bytes as they were, so after
  one the client gives each cell above 255 in its box the id its entry names, or its low byte.
  `ids.extend.storage` overrides the choice: `game` leaves the storage to the game; `loader` keeps
  the high bytes in the game's chunk class though another mod widened the tables (StationAPI,
  whose own worlds use flattened chunks that keep their blocks themselves; a guest's world that is not StationAPI's uses the
  game's chunks). A chunk of a subclass with storage of its own is read through the game's getter.
  Known limit: a block above 255 gets the light opacity of its low byte's block when placed.
- **Saves.** The high bytes go to a sidecar next to the region files, `<world>/lazuria-wide/c.<x>.<z>.dat`
  (gzip, 32,768 bytes), written with the chunk and removed when no id above 255 is left; region
  files keep the low byte, readable by the original game. The game's load-time cleanup keeps a
  position whose full id has a block.
- **Negotiation.** A client with `ids.extend=on` puts `0x4C617A7572690001` in its login request's
  seed field (the original server ignores it). A server with `ids.extend=on` answers that client
  with a hello on packet id 211 and refuses any other client at login, since it would see only low
  bytes (fail closed).
- **Carriage.** Right before each chunk, block or blocks packet it sends a negotiated client, the
  server sends the full ids above 255 of that packet's region on packet id 211 (deflated
  `x y z id metadata` entries); a position whose high byte names no block (a stale one) is left
  out, and the packet's low byte stands. The client keeps the entries and writes them, the way it
  applies a block packet, at the end of the game's own handler for the packet they precede, so no
  frame renders a low byte alone. A block or blocks packet writes the full id at once where its
  entry waits: the game's setter runs the new block's callback, and run for the low byte alone it
  would build that block's block entity, another mod's, where the full id's block needs its own.
  A change to an id with no block on the client is dropped, with one warning per id, since the
  game's setter would crash on it. A hello drops entries left from an earlier connection.
- **Reads.** A chunk never shows an id with no block, as the load-time cleanup leaves a saved
  chunk: a high byte whose full id has none reads as its low byte, and a low byte with no block of
  its own reads as air. The game's renderers and block code index the block table with every id
  they read and fail on an empty slot. A height outside the chunk (mods read y -1) reads as air, as
  StationAPI's flattened chunks answer it.

## Logging and diagnostics

```java
Diagnostics d = context.diagnostics();
d.log(Severity.INFO, "loaded 3 mods");
d.report(Severity.WARNING, "modloader.prop-range", "mod_Foo.cfg", "probeId=999 is above max 255");
throw d.fatal("jarmod.zip-unreadable", archive.fileName(), cause.toString());
```

- `log` lines go to `<gameDir>/lazuria-loader.log`, prefixed with the adapter id. Nothing is
  written to the game's standard output, so the game's own log stays unchanged.
- `report` adds a finding with a stable `code`; the core writes every finding to
  `<gameDir>/lazuria-loader-report.tsv` (`severity code adapter subject message`, in report order)
  when the init site finishes and when the boot fails.
- The report also holds the archive table (file, SHA-256, origin, owner, kind), the transform order
  and the per-class transform hashes, and the registry snapshot.

## What the core guarantees adapters

- No archive is read twice from disk; `Archive.read` serves cached bytes.
- Every list is ordered as documented; nothing reaching the game depends on hash order or the
  file system's listing order.
- A hook site is injected only when its event id has a listener at step 4, and the init site only
  when a lifecycle event has one or an adapter owns an archive (a modded boot: the core writes the
  registry snapshot and the per-class changes there). Subscribe in `configure`; a listener added later for a site that
  was not injected is never called (WARNING `event.late`).
- With no archives claimed and no listeners, the core adds no class, changes no game class and
  sends nothing: a loader-neutral variant has the vanilla traces.

## Credits

- Apron was the first project to run legacy ModLoader and Forge mods alongside Fabric and
  StationAPI on Beta 1.7.3. The lazuria-loader is written from scratch and shares no code with it.
- The Ornithe project's Calamus (intermediary) and Feather (named) mappings are CC0; the loader
  reads them as data. Fabric Loader (Apache-2.0), Sponge Mixin (MIT) and ASM (BSD-3-Clause) are the
  host's own libraries: the loader runs on them and ships none of their code.
- ModLoader is Risugami's; ModLoaderMP is its multiplayer extension. The modloader adapter keeps their
  public API so their mods run unchanged; it reimplements that API from observed behaviour and
  ships none of their code.
- StationAPI is Modification Station's (MIT); Babric's intermediary mappings are the Babric
  project's. The bridge reads both as the player installed them and ships neither; once StationAPI
  publishes builds for Ornithe, the bridge has nothing to do.
