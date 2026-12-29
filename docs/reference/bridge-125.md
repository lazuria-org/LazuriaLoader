# The 1.2.5 bridge (`bridge-1.2.5`)

A Minecraft 1.2.5 ModLoader or Forge mod dropped in `mods/` runs on the Beta 1.7.3 client: the
loader translates its classes to Beta's names when the game starts, or stops the game and tells you
exactly which 1.2.5 class, member or API Beta or the bridge does not have. This page lists what
translates, what the bridge provides in place of ModLoader 1.2.5 and Forge 1.2.5, and what each
refusal means.

## Quick reference

| Question | Answer |
| --- | --- |
| Which archives? | A `mods/` archive with a `mod_*` class, in any package as Forge 1.2.5 finds them, that declares `load()` and `getVersion()` (the 1.2.5 `BaseMod` shape), itself or through a parent class of the same archive. Beta ModLoader mods declare `Version()` and stay with the `modloader` adapter. |
| Which side? | The client: single player, and a Lazuria host (`Launch host`, a client with no window) with guests that have the same 1.2.5 mods (below). Beta's own server with a 1.2.5 mod stops at boot: `bridge125.side`. |
| How are names found? | Calamus gen2 intermediary, shared by both versions (below). |
| What runs the mod? | The bridge's own `BaseMod`, `ModLoader` and part of Forge 1.2.5's API (below), not ModLoader or Forge themselves. |
| What if something is missing? | The game stops before the first game class loads, with one finding per missing reference. |
| Several 1.2.5 archives? | Each sees the others' classes (BuildCraft modules name BuildCraft core's), and translates only its own. A class several archives bring (the BuildCraft API Railcraft, Thaumcraft and Forestry carry) is the copy of the first archive by file name, as ModLoader 1.2.5 loads it; a member that copy lacks is not refused but fails when the call runs, as in 1.2.5 (Railcraft's `Orientations` has no `rotateLeft`, which BuildCraft's blueprints call). |
| A Beta build of the same mod (BuildCraft, RedPower, IC2, Iron Chests)? | One copy runs, the one `[mods.prefer]` or the saved world settles (else the launch is refused, naming the line that settles it), and the other is not loaded (`mods.same-mod`, docs/resolver/README.md "The same mod"). A Beta mod of another mod with a class name a 1.2.5 archive has? The 1.2.5 archive's classes move under `era125/`, with the 1.2.5 archives sharing a package with it, and the 1.2.5 archives' references and class name strings follow (`classes.era125-namespace`). Beta's ModLoader never takes a 1.2.5 archive's class as a `mods/` copy of a jar-mod's. |
| An integration with a mod that is not installed? | Left out, as Forge 1.2.5 never loads it: a class no `mod_*` class of the 1.2.5 archives names, directly or through classes it names, that names a class nothing has (`bridge125.library`), and each such class that names one left out (IC2's BuildCraft and CraftGuide modules, which IC2 loads by a name it builds and goes on without). The log lists them; a class asked for by name is not found. A class the mods name keeps its findings (`Optional125`) |
| Adapter priority | 400, after `modloader` (200). |

## How a 1.2.5 name becomes a Beta name

A 1.2.5 mod is compiled against the 1.2.5 client's obfuscated names (`pb` is `Block`, `yr` is `Item`).
Ornithe's Calamus gen2 mappings give a class or member that survives between versions the same
intermediary name in every version, so the bridge maps in two steps:

```text
1.2.5 client name  --(Calamus gen2 1.2.5)-->  intermediary  --(host mappings)-->  runtime name
pb                                            C_81592558                          uu (official) or C_81592558
pb.a_(I)I                                     m_79262324(I)I                      uu.a(I)I
```

| 1.2.5 reference | Translated to |
| --- | --- |
| A game class Beta also has | its Beta class in the runtime namespace |
| A game field or method Beta also has, by intermediary name and descriptor | the Beta member, found through the class that declares it |
| A mod method that overrides a shared game method | renamed with it, so Beta's own code calls the override |
| A game member the bridge redirects (below) | a static call of the bridge's helper, receiver first |
| A class of the mod archive, or of another 1.2.5 archive | unchanged |
| `BaseMod`, `ModLoader` | `lazuria/mods/bridge125/api/BaseMod`, `.../api/ModLoader` |
| A Forge 1.2.5 class `forge/<name>` | `lazuria/mods/bridge125/api/forge/<name>`, when the bridge provides it |
| A Forge ModLoader (FML) class `cpw/mods/fml/<name>`, which Forge 1.2.5 ships | `lazuria/mods/bridge125/api/fml/<name>`, when the bridge provides it (`ReflectionHelper` is `api/fml/common/PrivateFields`) |
| A JDK class (`java/`, `javax/`) or a library the game ships (LWJGL, JInput, the sound system) | unchanged |
| A 1.2.5 game class Beta lacks (`DamageSource`, `CustomPayloadPacket`, `ChestModel`) | translated out of the player's 1.2.5 JAR (below) into the game's package, under its intermediary name |
| A 1.2.5-only constant of a shared class (`Block.VINE`, `Item.BLAZE_ROD`) | a call of its holder, which builds it out of the player's 1.2.5 JAR (below) |

A shared class's parents are Beta's. A member that 1.2.5 declares on a shared class and Beta lacks
(`ItemStack.damageItem`, `World.isAirBlock`) is therefore never found, and is refused, unless the
bridge redirects it (below) or it is a constant with a holder.

## What only 1.2.5 has: the player's 1.2.5 JAR

The bridge never ships 1.2.5 code. Classes and constants that exist only in 1.2.5 are translated at
load time out of the player's own Minecraft 1.2.5 client JAR, like a mod's classes:

| Question | Answer |
| --- | --- |
| Where is the JAR? | the first of `<game dir>/versions/1.2.5/1.2.5.jar`, the official launcher's `versions/1.2.5/1.2.5.jar` and the `libraries/` of a launcher the game folder lies in (`Jar125Places`); or the path the loader property `bridge125.client-jar` names (`-Dlazuria.bridge125.client-jar=...`) |
| None of them has it? | it is fetched once from Mojang's own servers (about 4 MB), as a launcher does, and kept at the first place; `[bridge125] fetch_jar = false` turns that off |
| Which JAR? | the released 1.2.5 `client.jar`, SHA-1 `4a2fac7504182a97dcbcd7560c6392d7c8139928`; another file is not used |
| Which classes? | those the mods reach, directly or through each other, and nothing else |
| Their names | the game's runtime package and the class's intermediary name (`C_83334639`); their own members take intermediary names, overrides of game methods take Beta's |
| A constant (`Block.VINE`) | a holder class runs the straight run of 1.2.5's static initialiser that builds it, once; every holder runs at `mod.init` before the first mod loads, so its 1.2.5 id is taken before a mod picks one. An array literal (`Facing.offsetsXForSide`) is such a run. A constant built any other way (a branch, a local, a store into another static array) stays refused |
| Its block or item | draws from the 1.2.5 terrain or item sheet, takes its 1.2.5 name, gets a block item, and is recorded in the registry facade as `bridge-1.2.5:minecraft-1.2.5` |
| Without the JAR | the archive is refused: `bridge125.client-jar` names the path, beside each missing class or member |

A translated class is never refused: what it lacks on Beta becomes a stop right before the
instruction that needs it, which ends the game naming the class and what it lacks, and a translated
class that overrides a 1.2.5 method Beta never calls stops in its constructors (`Stops125`). A
holder whose constant stops while it is built is left unbuilt, which the ModLoader log names with
what it lacks: the mod that reads the constant stops there. So a mod that reaches 1.2.5's whole block and item list loads, and only what it really
uses of what Beta lacks ends the game.

The 1.2.5 mappings (`calamus-intermediary-gen2-1.2.5`, CC0) are a pinned build dependency; the
client archive carries them as `lazuria/bridge125/calamus-1.2.5.tiny`.

## What the bridge provides

The relocated API calls the Beta game's own tables, which have the same shape as 1.2.5's.

| 1.2.5 API | On Beta 1.7.3 |
| --- | --- |
| `BaseMod.load()`, `getVersion()`, `modsLoaded()`, `getName()`, `getPriorities()` | called as ModLoader 1.2.5 calls them |
| `BaseMod.onTickInGame` with `ModLoader.setInGameHook(mod, true, true)` | once per unpaused game tick while a world is open, at the end of the frame drawn after it as FML runs it (or with the next tick when none was drawn, as on a host); `false` ends the hook |
| `BaseMod.addFuel(id, damage)` | for an item the furnace does not burn itself, a Forge fuel handler's time above 0, else the mods' largest answer, as FML's `fuelLookup` (site `item.fuel`, `Mods.fuel`) |
| `BaseMod.takenFromFurnace(player, stack)` | each mod, from the furnace's output slot (site `item.smelted`) |
| `BaseMod.generateSurface(world, random, x, z)`, `generateNether(...)` | each mod, once Beta populated a chunk of the overworld or the nether in single player or on a Lazuria host (site `worldgen.local-populate`), at the chunk's first block, with one random of the world seed and the chunk |
| `BaseMod.onItemPickup(player, stack)` | each mod, once Beta's pickup of an item off the ground went through, before the player's pickup animation (`HandlerSites`) |
| `BaseMod.takenFromCrafting(player, stack, grid)`, Forge's crafting handlers | each mod, then each handler, from the crafting slot (site `item.crafted`), with the grid of the open menu's crafting result slot: a crafting table's, the player's inventory's or a mod menu's (Railcraft's work cart) |
| `ModLoader.registerPacketChannel(mod, channel)`, `BaseMod.receiveCustomPacket` | on a guest of a Lazuria host, each payload of the channel from the host ([Multiplayer](#multiplayer)); single player calls nothing, as ModLoader 1.2.5 calls it on a multiplayer connection only |
| `ModLoader.sendPacket(packet)`, `BaseMod.serverConnect(handler)`, `serverDisconnect()` | a custom payload or a mod's own packet goes to the Lazuria host this client joined, another packet to the server; told when this client joins and leaves a Lazuria host |
| `ModLoader.getUniqueBlockModelID(mod, item3d)`, `BaseMod.renderWorldBlock`, `renderInvBlock`, `ModLoader.renderWorldBlock`, `renderInvBlock`, `renderBlockIsItemFull3D` | a render type from 1000 up; Beta's block renderer hands a block of that type to its mod once its own types are done (`BlockModels`) |
| `ModLoader.registerBlock`, `addName`, `addRecipe`, `addShapelessRecipe`, `addSmelting` | the game's block item, language, crafting and smelting tables |
| Forge's `FurnaceRecipes.addSmelting(id, metadata, result)`, `getSmeltingResult(stack)` | recipes by item id and metadata kept by the bridge (`Smelting`); a stack's result is its metadata's recipe, else Beta's by its id. Beta's furnace asks it with the stack it cooks (`FurnaceSites`). With StationAPI and ModLoader installed the recipe plan keeps each recipe by metadata with its owner and answers both (docs/resolver/recipes.md, "Recipes") |
| `ModLoader.addLocalization(key, value)`, `(key, "en_US", value)` | the game's language table (Beta has en_US only) |
| `ModLoader.registerTileEntity(type, id)`, `(type, id, renderer)`, `registerEntityID(type, name, id)` | the registry facade, which registers them in the game; the renderer joins the game's TileEntity renderers |
| `ModLoader.getMinecraftInstance()`, `openGUI(player, screen)`, `throwException(...)` | the client, its screen, the mod's error |
| `ModLoader.getLogger()`, `getLoadedMods()`, `isModLoaded(String)` | as in ModLoader 1.2.5 |
| `ModLoader.addAllFuel(id, damage)`, `takenFromCrafting(player, stack, grid)` | 0, as Forge 1.2.5's ModLoader (FML's) answers, so BuildCraft's stirling engine burns no mod's fuel (Railcraft's coke); each mod's `takenFromCrafting` (Beta's crafting slot does not call it, so a mod overriding the callback is still refused) |
| `ModLoader.loadImage(textures, path)` | the image of the selected texture pack; a missing one stops the mod |
| `BaseMod.addRenderer(map)` | once, before `modsLoaded()`: the renderers join the game's entity renderers, each told of the dispatcher |
| `ModTextureStatic(sprite, atlas, image)`, `(sprite, size, atlas, image)` | a Beta dynamic texture drawing the image, scaled to a 16 by 16 sprite, into the terrain (0) or item (1) sheet, or the file the subclass binds; anaglyph colours as Beta's |
| `forge.NetworkMod` | the mod base; its own network id packets are not carried yet |
| `forge.Configuration`, `forge.Property` | Forge's file format and id rule; block ids inside Beta's range (below) |
| `forge.MinecraftForge`: `getVersionString`, `versionDetect`, `killMinecraft`, `isClient`, ore dictionary members, `setGuiHandler`, `getGuiHandler`, `registerConnectionHandler`, `registerCraftingHandler` | as Forge 3.3.8.152 |
| `forge.MinecraftForge.registerCustomBucketHandler`, `fillCustomBucket`, `forge.IBucketHandler` | an empty bucket used on a block asks the handlers first, in registration order, and becomes the full bucket the first one answers (`HandlerSites`) |
| `forge.MinecraftForge.registerDestroyToolHandler`, `forge.IDestroyToolHandler` | told, in registration order, of the stack once a used up tool left the hand (`PlayerEntity.clearItemInHand`, `HandlerSites`) |
| `forge.MinecraftForge.registerPickupHandler`, `forge.IPickupHandler`, `forge.ForgeHooks.onItemPickup` | asked, in registration order, when a player touches an item it may pick up, in a world that is not a guest's network copy; the first that answers false keeps the item on the ground that tick (`ItemEntity.onPlayerCollision`, `HandlerSites`) |
| `forge.MinecraftForge.registerAchievementPage`, `getAchievementPage`, `getAchievementPages`, `isAchievementInPages`, `forge.AchievementPage` | the pages are kept and answered; Beta's achievements screen has one page and shows no other |
| `forge.IConnectRedstone` | redstone wire asks such a block (not wire, air or a repeater) whether it turns to it, before Beta's own test (`SolidSites`, `Blocks.connects`) |
| `forge.ISpecialResistance` | an explosion asks such a block for its resistance at its place, with the explosion's centre (`ExplosionSites`, `Blocks.blastResistance`) |
| `forge.MinecraftForge.registerSaveHandler`, `forge.ISaveEventHandler` | told when a world loads (single player sets it: site `client.world-set`) and saves (`world.saved`), when a chunk loads (`world.chunk-loaded`) and unloads, and of a chunk's compound as it is written and read (`HandlerSites`) |
| `forge.MinecraftForge`: `setToolClass`, `setBlockHarvestLevel`, `removeBlockEffectiveness`; `forge.ForgeHooks`: `canHarvestBlock`, `blockStrength`, `isToolEffective` | Forge's tool classes and harvest levels (`api/era/Harvest`), which single player's mining asks (below). Beta's pickaxes, shovels and axes start with Forge's classes at their tier's level, the blocks their Beta lists mine fast need level 0, and the ores Beta guards by tier need that level, so Beta's blocks mine and drop as before. A block a 1.2.5 mod or the 1.2.5 content adds also mines as in 1.2.5: a pickaxe is fast on any stone or iron block, an axe on any wooden one |
| `forge.ForgeHooks.getItemBurnTime(stack)`, `onTakenFromCrafting(player, stack, grid)` | the furnace's burn time with the mods' fuel; each registered `ICraftingHandler` |
| `forge.oredict.OreDictionary` | Forge's names, numbers and handler replay |
| `forge.oredict.ShapedOreRecipe`, `ShapelessOreRecipe` | Beta crafting recipes whose ingredients may be ore names: an ore name matches any stack registered under it, also later; a shaped one matches mirrored unless a leading `false` says otherwise; damage -1 matches any |
| `forge.ITextureProvider`, a block's or item's `getTextureFile()` | Beta's renderers bind the block's or item's own file (below) |
| Forge's `TileEntity.canUpdate()` overridden by a mod TileEntity | its `updateEntity()` opens with that test, so Beta's tick loop skips it while it answers false, as Forge never ticks it |
| `forge.MinecraftForgeClient`: `preloadTexture`, `bindTexture(file)`, `unbindTexture`, `checkMinecraftVersion` | as Forge 3.3.8.152; the version check accepts `Minecraft 1.2.5` |
| `forge.MinecraftForgeClient.registerHighlightHandler`, `forge.IHighlightHandler` | asked once a frame before Beta draws the mining progress and outline of the block looked at, in registration order; the first that answers true draws instead of both (`RenderSites`) |
| `forge.MinecraftForgeClient.getRenderPass`, `forge.IMultipassRender` | the pass of the chunk being compiled, -1 outside compiling; a multipass block is drawn in each pass its `canRenderInPass` accepts, any other block in its render layer (`Passes`). Where a jar-mod's Forge for Beta compiles the chunk, it asks its own interface, so `RenderSites` gives its question to the 1.2.5 block too: Thaumcraft's crucible and other apparatus drew in the second pass only, as nothing |
| `forge.MinecraftForgeClient.registerItemRenderer`, `getItemRenderer`, `forge.IItemRenderer` | an item's renderer (`api/era/ItemModels`): Beta's dropped item, menu slot and held item drawing ask it first (below); `FIRST_PERSON_MAP` is never asked, Beta drawing only its own map item as one |
| `forge.ForgeHooksClient`: `getTexture`, `overrideTexture` | the file a block, item or texture provider draws from, and binding it |
| `forge.MessageManager`, `IConnectionHandler`, `IPacketHandler` | channels kept per connection, as Forge keeps them; the connection handlers hear of a guest's connection to its Lazuria host, and on the host of each guest's; a payload reaches the channel's handlers on its connection ([Multiplayer](#multiplayer)) |
| `forge.IGuiHandler`, `IOreHandler`, `ISidedInventory` | the interfaces |
| FML's `modloader.BaseMod` (the bridge's `BaseMod` is one), `ModLoaderModContainer.findContainerFor`, `ModContainer`, `ModMetadata` | one container per mod; its metadata is kept for the mod (Beta has no mod list) |
| FML's `FMLCommonHandler.instance().getFMLLogger()` | the `FML` logger |
| FML's `ReflectionHelper.getPrivateValue`, `setPrivateValue` (by index or name) | on a 1.2.5 game class the mod passes as a class constant, the Beta field of 1.2.5's field at that index or of that name (a table the adapter builds from the player's 1.2.5 JAR); a 1.2.5 field Beta lacks stops the game, naming it. On other classes, their own declared fields |
| FML's `FMLCommonHandler.registerTickHandler`, `ITickHandler`, `TickType` | at each game tick with a world open, started before it and ended after it (`TickSite`), the handlers of `WORLD` unless paused, and `GAME` (and `WORLDGUI` while a screen is open), with the data FML's client hands them: 0, the screen, the world; `RENDER` and `GUI` around each drawn frame, with the partial tick and the screen (on a dedicated host a handler that throws there, for want of a player, is told of no more frames); `WORLDLOAD` at the first tick of a world just set, with the world. `GUILOAD` never runs |
| FML's `FMLTextureFX` | a Beta dynamic texture of 16 by 16 sprites |
| `ModLoader.registerKey(mod, key, repeat)`, `BaseMod.keyboardEvent(key)` | the key joins Beta's options, so the controls screen shows and saves it; a press in play tells its mod, repeating each tick if requested. A press held in a screen waits for release before another action, including a mouse binding. Unbound and out-of-range codes stay up (`api/Keys`) |
| `ModLoader.addArmor(name)` | a new armor texture variant Beta's player renderer draws, its index answered (`Armors`) |
| `BaseMod.dispenseEntity(world, x, y, z, xVel, zVel, stack)` | a dispenser asks the mods first; when one answers true the dispenser throws nothing and clicks (`CallSites`, `ForgeEvents.dispense`) |
| `forge.MinecraftForge.registerFuelHandler`, `forge.IFuelHandler` | asked first for an item's burn time, then the mods' `addFuel` |
| `forge.MinecraftForge.registerHoeHandler`, `forge.IHoeHandler`, `ForgeHooks.onUseHoe` | kept, and asked when a mod calls `onUseHoe`; Beta's hoe does not ask them |
| `forge.MinecraftForge.registerEntityInteractHandler`, `forge.IEntityInteractHandler` | asked before a player attacks or right-clicks an entity; one that answers false ends it (`PlayerSites`) |
| `forge.ISpecialArmor`, `forge.ArmorProperties` | a player wearing such a piece takes the damage Forge's armor leaves, in Forge's priority groups, and its armor bar shows the pieces' `getArmorDisplay` (`PlayerSites`, `Armors`); the pieces are told 1.2.5's damage source of the hit: Beta's falls, fire, lava, drowning, suffocation, cactus, void, explosions, missiles and strikes name theirs (`DamageSites`, `Causes`), a Beta mod's hit is generic. Charged IC2 quantum boots take a fall |
| `forge.DimensionManager` | the ids -1, 0 and those registered; each id's provider; the client's world when its dimension is that id |
| `forge.IShearable`, `IThrowableEntity` | the interfaces; Beta's shears ask no block |
| `forge.ForgeHooks.toolClasses`, `toolHarvestLevels`, read by reflection | the bridge's harvest tables, as the `HashMap`s Forge has, by item id and by block, metadata and tool class (`Harvest`); IC2's miner reads them before each block it digs |
| A classic tool on a 1.2.5 block | Where the bridge has no class for the tool, `Harvest` asks the classic Forge for its registered class and level. A wooden paxel knows stone by material alone, so without its level it could take a ruby that needs iron. The block's metadata decides the required level. |
| `forge.MinecraftForge.registerEntity` | true: a Lazuria host spawns entities on guests as Beta's server does; the name and number come from `ModLoader.registerEntityID` |
| `forge.MinecraftForge.registerBonemealHandler`, `forge.IBonemealHandler` | asked, in registration order, when bonemeal is used on a block, before Beta's own use; the first that answers true uses one bonemeal (`BonemealSites`, `Grass`) |
| `forge.MinecraftForge.addGrassPlant(id, metadata, weight)`, `addGrassSeed(id, metadata, quantity, weight)` | bonemeal on grass grows a mod plant where Beta grows a flower, weighted against Beta's dandelion (20) and rose (10); tall grass drops a mod seed where it drops seeds, weighted against Beta's (10). Until a mod adds one, Beta's choice and random numbers are unchanged. A seed of another metadata or quantity stops the game |
| `forge.MinecraftForge.addDungeonLoot(stack, rarity)`, `(stack, rarity, least, most)` | kept; Beta's dungeons pick their own loot, so the item is not found in them |
| `forge.MinecraftForgeClient.registerSoundHandler`, `forge.ISoundHandler`, `forge.adaptors.SoundHandlerAdaptor` | Beta loads its sounds before the mods load, so the handler hears `onLoadSoundSettings` at once and adds its sounds to the pool Beta plays from. The play methods are never asked: a handler whose class answers one itself (not the adaptor's, the sound as asked) stops the game, naming it |
| `forge.IArmorTextureProvider` | a player wearing such a piece is drawn with the file it answers, for both armor layers (`PlayerSites`, `Armors.texture`) |
| FML's `FMLCommonHandler.registerWorldGenerator`, `IWorldGenerator` | each generator, after the mods' `generateSurface`, once Beta populated a chunk in single player, with a random seeded per chunk as FML seeds it |
| `BaseMod.registerAnimation(game)`, `ModLoader.addAnimation(texture)` | once the game's textures are loaded; the texture joins Beta's dynamic textures |
| `forge.MinecraftForgeClient.registerRenderContextHandler`, `bindTexture(file, subid)`, `forge.IRenderContextHandler`, `ForgeHooksClient.beforeBlockRender`, `afterBlockRender` | the handler hears of the switch to and from its file; the tesselator's open draw is flushed first (`RenderContexts`) |
| `forge.ISleepHandler`, `forge.packets.ForgePacket`, `forge.EnumHelper.addArmorMaterial` | the interfaces and the packet base; a new armor material (`ArmorTiers`, below) |
| `forge.MinecraftForge.registerChunkLoadHandler`, `forge.IChunkLoadHandler` | a dedicated host asks each handler before a chunk nobody is near unloads, and lets it add chunks to those that tick at random (rule `chunks.kept-by-mod`); single player asks none: Beta's client keeps the chunks near its player alone |

Redirected game members (`Era125Members`):

| 1.2.5 member | What runs |
| --- | --- |
| `Tesselator.end()` returning `int` (Beta's returns nothing) | Beta's `end()`, returning the drawn buffer size in bytes as 1.2.5 does |
| Forge's `EntityPlayer.openGui(mod, id, world, x, y, z)` | the mod's `IGuiHandler` builds the screen for the client's player, and the client shows it |
| `Gui.drawRect(x1, y1, x2, y2, color)`, static in 1.2.5 | Beta's `fill`, an instance method there, draws the rectangle (`Guis.fill`) |
| Forge's `Block.addCreativeItems`, `Item.addCreativeItems` | the receiver's own override, else Forge's default; a `super` call gets the default |
| `Container.mergeItemStack(stack, from, to, reverse)` | 1.2.5's merge over the menu's slots: same item, damage and tag first, then the first empty slot |
| `IInventory.openChest()`, `closeChest()` | the inventory's own method when a mod class declares it; Beta's inventories have none |
| `ItemStack.stackTagCompound`, `hasTagCompound`, `getTagCompound`, `setTagCompound`, `loadItemStackFromNBT` | a tag field the loader adds to Beta's item stack (`StackTags`), saved as `tag` beside the stack's id, count and damage |
| Forge's `Block.getTextureFile()`, `Item.getTextureFile()`, `setTextureFile(file)` | the mod class's own `getTextureFile`, else the file set, else `/terrain.png` or `/gui/items.png`; a block item answers with its block's file |
| `NBTBase.copy()`, `CompressedStreamTools.compress`, `decompress` | a deep copy and the gzipped compound, through Beta's own NBT encoding |
| Forge's `World.isBlockSolidOnSide(x, y, z, side)`, `Block.isBlockSolidOnSide(world, ...)` | no block is solid nowhere; else the block's override, else Forge's default: the block's `isBlockNormalCube` override, else Beta's normal-cube test (opaque material, full cube) |
| Forge's `Block.getTileEntity(metadata)`, `BlockContainer.getBlockEntity(metadata)` | the block's override; a block with a block entity makes one through its `getBlockEntity(metadata)`, else Beta's `createBlockEntity()` |
| Forge's `Block.hasTileEntity(metadata)` called by a mod | the block's override, else whether Beta gives the block a block entity |
| `EntityLiving.setEntityHealth(health)`, `Entity.setFire(seconds)`, `extinguish()`, `getAir()`, `setAir(air)` | Beta's health field, at most the mob's most health; Beta's fire timer, at least that many seconds; the timer run out; Beta's breath (`Mobs`) |
| `Entity.isSprinting()`, `setSprinting(on)` | false; nothing: Beta has no sprinting |
| Forge's `Item.onItemUseFirst(...)` called by a mod | the item's override, else Forge's default, false |
| `ItemStack.damageItem(amount, living)` | Beta's `takeDamageAndBreak(amount, entity)` (Beta has no unbreaking enchantment, nor break particles and sound) |
| `ItemStack.onCrafting(world, player, amount)` | Beta's `onResult(world, player)` |
| `NBTTagCompound.getTag(key)` | the compound's element of that name, else `null` |
| `WorldInfo.getGameType()` | 0, survival: Beta has no other game mode |
| `FontRenderer.drawStringWithShadow` returning `int` | Beta's, answering where the text ends |
| `OpenGlHelper`'s texture units | 1.2.5's, set as the translated class loads: 1.2.5's game sets them at its start, which Beta has not. At 0 a mod that draws with them (TubeStuff's black hole chest) asked for no unit, and Mesa's threaded driver then died at the next texture matrix push (`TextureUnits`) |
| `RenderHelper.enableGUIStandardItemLighting()` | Beta's item lighting, its lights turned toward a flat screen |
| `RenderItem.zLevel` | kept per renderer; Beta draws menu items at the screen's depth, so it draws nothing differently |
| `IInventory.getStackInSlotOnClosing(slot)` | a mod inventory's own, else the slot's stack, taken out of the slot |
| `World.getSaveHandler()`, `ItemBlock.getBlockID()` | Beta's world storage; the block the item places |
| Forge's `MovingObjectPosition.subHit` | kept per hit result, -1 until a mod sets it (`Worlds`) |
| `world instanceof WorldClient` (a mod's test of a network client's world, BuildCraft's `APIProxy.isClient`) | Beta's multiplayer world while it is one (`Worlds.networkCopy`): a guest's replay of the action that opened a host's menu turns that off, so the mod opens its screen as in single player |
| `IBlockAccess.isAirBlock(x, y, z)` | no block there, as Beta's `World.isAir` answers |
| `Block.dropBlockAsItem(world, x, y, z, metadata, fortune)`, `dropBlockAsItemWithChance(..., chance, fortune)` | Beta's drop; with a fortune (EE2's harvest ring asks for 1) the stacks 1.2.5's rules give for the blocks both versions have: ores, redstone, glowstone, gravel, tall grass and wheat (`Fortune`) |
| `EntityPlayer.canPlayerEdit(x, y, z)` | true, as 1.2.5 answers for any player and Beta has no such check |
| Forge's `Block.getHardness(metadata)`, `blockStrength(...)`, `canHarvestBlock(player, metadata)`, `Item.getStrVsBlock(stack, block, metadata)`, `EntityPlayer.getCurrentPlayerStrVsBlock(block, metadata)` | the receiver's override, else Forge's default on the harvest levels (`Harvest`): Beta's hardness; Beta's player speed with the held item's share from `getStrVsBlock`, where a Beta tool mines at its tier's speed if its class is effective there |
| Forge's `Block.getBlockDropped(world, x, y, z, metadata, fortune)`, `quantityDropped(metadata, fortune, random)`, `removeBlockByPlayer(...)` | the block's override, else Forge's default (`Drops`): `quantityDropped` stacks of Beta's drop item and metadata; Beta's count; the block set to air |
| 1.2.5's `Item.getItemDisplayName(stack)`, `addInformation(stack, lines)` | the item's override, else Beta's translated name; no line (`Tooltips`) |
| an item's name outside a menu (a Beta mod that looks `<key>.name` up, What's This) | once the 1.2.5 mods have loaded, each 1.2.5 item's own name fills the line the language table lacks; a line it has stays, and one that kinds of different names share is left out (`NameTable`) |
| the game's recipes in a list of a Beta mod (How Many Items' tabs for the table and the furnace) | the list as it is when the tab is opened, each recipe of a kind Beta has not (IC2's, Forge's ore recipes, RedPower's covers, EnderStorage's dyes) as Beta's shaped or shapeless ones, once for each thing a place takes; Forge's furnace recipes by metadata, and the fuels 1.2.5's mods tell (`era/recipes`, `HmiRecipesPatch`). For showing alone: the game matches the mods' own |
| 1.2.5's `Item.requiresMultipleRenderPasses()`, Forge's `Item.getRenderPasses(metadata)` | the item's override, else false; 2 passes for an item drawn in passes, else 1 (`Layers`) |
| Forge's `Item.getIconIndex(stack, pass, player, using, useLeft)` | the item's override, else the stack's sprite (`Layers`); IC2's BuildCraft triggers ask it |
| A mod item's override of `Item.getItemNameIS(stack)` or `getIconFromDamage(damage)` | the override, but a runtime error it throws other than a null-pointer or index error becomes an index error that keeps it (`SubtypeOverrides`, `Subtypes`): Beta's items fail a damage they have no subtype for that way, and How Many Items catches it as it walks each item's damages to list them. Railcraft's track threw a plain error for an unknown track (`Unknown Track Spec = 28`), which stopped any client of a mixed host the first time a menu opened |
| `TileEntity.updateContainingBlockInfo()`, `TileEntityChest.checkForAdjacentChests()` | nothing: Beta's block entities cache no block, and Beta's chest finds its neighbours as it is drawn |
| `TileEntityChest.numUsingPlayers` read | 0: Beta counts no viewers, and in single player the player acting has no chest open. A write is refused |
| `NetHandler.handleCustomPayload(packet)`, which a translated custom payload packet calls on receipt | stops the game: Beta has no custom payload packet, so none is received (payloads ride the host's side channel) |
| `NetClientHandler.addToSendQueue(packet)` | a custom payload goes to the Lazuria host this client joined (none to another server, which has no such channel); another packet is Beta's `sendPacket` |
| `Entity.attackEntityFrom(source, amount)` with a translated `DamageSource` | a mod entity's own override gets the source; else Beta's damage by the source's attacker (none for a fall, fire or a potion) (`Mobs`) |
| `EntityLiving.getHealth()`, `getMaxHealth()`, `isEntityUndead()`, `setPositionAndUpdate(x, y, z)` | Beta's health field; a mod mob's own `getMaxHealth`, else 20, the most Beta heals its own mobs to; zombies, pigmen and skeletons; Beta's move keeping where the mob looks |
| 1.2.5's `EntityMob.isValidLightLevel()` overridden by a mod monster, or by 1.2.5's silverfish or blaze under one | Beta's `MonsterEntity.canSpawn()` asks it in place of its own light test (`Mobs.spawnLight`, `SpawnSites`) |
| 1.2.5's `EntityLiving.getMaxHealth()` overridden by a mod mob | the mob's health once its game parent's constructor ran, as 1.2.5's `EntityLiving` starts it (the bridge's call after that constructor, `Mobs.startHealth`), and the most Beta's `heal` gives it (`MobSites`) |
| `EntityLiving.addPotionEffect(effect)` | kept per mob by id, combined with the mob's effect of that id, none of regeneration or poison for the undead; each ticks at the end of the mob's base tick (poison hurts, regeneration heals) and saves as `ActiveEffects`, as 1.2.5's `EntityLiving` (`MobEffects`). Speed and slowness change its walk, a player's too, as `getSpeedModifier()` does; one that runs 1.2.5's AI goes at that AI's speed whatever its effects, as in 1.2.5. A guest's client moves its own player, so its host tells it the two levels (`moves/GuestPace`, `Lazuria125Pace`): another guest's mask of cruelty slows it there alone. No effect shows on the screen; the swirls a mob with one gives off are there unseen (`moves/Swirl`), as they touch the blocks they pass (Thaumcraft's taint seed poisons a mob beside it as it bursts, whose swirls make it burst again), but not on a dedicated host, as on 1.2.5's server |
| `EntityPlayer.addExhaustion(amount)` | nothing: Beta has no hunger |
| `EntityPlayer.dropPlayerItem(stack)` | Beta's drop, answering the item entity it spawned |
| `EntityPlayer.setItemInUse(stack, ticks)` | Beta uses an item at once: at the next game tick the item's 1.2.5 `onFoodEaten` answers the stack the hand holds next, while the player still holds the stack or one of the same item, damage and size (a host's copy after a guest's use; `Players.finishUses`) |
| `EntityPlayer.capabilities` | one translated `PlayerCapabilities` per player, a survival player's; a player a mod lets fly (`allowFlying`) flies and falls as 1.2.5's does (`era/moves/Flight`), but for the wider view; a guest's client tells its host when it takes off and lands (`Lazuria125Fly`) |
| `EntityPlayer.displayGUIBrewingStand`, `displayGUIEnchantment` | stops the game, naming the block: Beta has no brewing or enchanting |
| `Item.getMovingObjectPositionFromPlayer(world, player, liquids)` | Beta's ray trace from the player's eyes, 5 blocks along where the player looks |
| `Item.setPotionEffect(name)`, `getPotionEffect()`, `isPotionIngredient()` | kept per item by the bridge; Beta's own items have none |
| `Item.getIconFromDamageForRenderPass(metadata, pass)` called by a mod | the item's override, else its sprite for the metadata (`Layers`) |
| `IBlockAccess.getBiomeGenForCoords(x, z)`, `BiomeGenBase.getBiomeFoliageColor()` | Beta's biome there; the foliage colour Beta's leaves take at the place last looked up, else Beta's default foliage colour (`Worlds`) |
| `Block.idDropped(metadata, random, fortune)` called by a mod | Beta's `getDropItem(metadata, random)`; a `super` call gets the block's own id, 1.2.5's default; a fortune makes gravel give flint more often, as in 1.2.5 |
| `new ItemFood(id, heal, saturation, wolfFood)`, `new ItemSeeds(id, crop, soil)` | Beta's `(id, heal, wolfFood)` and `(id, crop)` constructors (`Ctors`): Beta has no saturation, and a 1.2.5 food stacks to 64 where Beta's stacks alone (IC2's canner stopped after its first filled tin can); seeds for a soil other than farmland keep their crop and soil, which Beta's seeds plant on (`PlacementSites`), as nether wart goes on soul sand the game |
| `new ChunkPosition(vec)` | Beta's `(x, y, z)` constructor with the vector's coordinates rounded down |
| `new EntityArrow(world, shooter, target, speed, spread)` (1.2.5's `EntityAIArrowAttack`: Thaumcraft's skeleton allies shoot with it) | Beta's `(world, shooter)` constructor, then the arrow is placed a block from the shooter's eyes toward the target and aimed as 1.2.5 aims it (`Ctors`, `Arrows.aimed`). The first ally shot stopped a mixed host while the bridge refused it |
| `new NBTTagDouble(name, value)` and the other NBT elements' `(name, value)` and `(name)` | Beta's `(value)` and `()` constructors, then the name is set on the element (`Ctors`, `Nbts`) |
| Forge's `WorldProvider.getSaveFolder()` | none for the overworld, else `DIM<id>` (Beta keeps the nether in `DIM-1`) |
| `Material` setters and `RenderBlocks.uvRotate*` fields public in 1.2.5 and private on Beta | the loader's accessors (`Materials`, `RenderFields`); any other Beta-private game member a translated class reaches is made public in its game class (`PrivateReach`, patch `era125-private-reach`); a direct call (`invokespecial`) of one is still refused (`bridge125.missing-member`, "private on Beta"), as no access opens it; before, each such member was refused, a call through the mod's own class (Thaumcraft's tainted creeper's fuse direction) slipped past that check and stopped the game, and a translated 1.2.5 game class (the creeper's swell task) stopped where it ran |
| `Tesselator.setBrightness(packed)`, its colour setters and `startDrawing` called by a 1.2.5 class | the colour drawn times the light's brightness, as Beta draws light (`Tesselators`) |
| `Tesselator.setNormal(x, y, z)` called by a 1.2.5 class | the direction packed as 1.2.5 packs it: Beta's overflows a full x and lets a negative x or y cover what follows, and the surface is dark (`Tesselators.normal`) |
| `IBlockAccess.getLightBrightnessForSkyBlocks(x, y, z, least)`, `Block.getMixedBrightnessForBlock`, `getAmbientOcclusionLightValue`, Forge's `getLightValue(world, x, y, z)` | Beta's light level of the place in both halves of the packed value; 0.2 beside a solid block, else 1; the block's override, else its light (`Lights`) |
| `World.updateAllLightTypes(x, y, z)`, `getHeight()` | Beta's sky (where the world has one) and block light updates at the place; 128 |
| `RenderBlocks.overrideBlockTexture`, `RenderGlobal.renderEngine`, `TileEntityFurnace.getItemBurnTime(stack)` | the loader's accessors (`RenderFields`, `BlockEntities`) |
| `EntityFX.setParticleTextureIndex(sprite)` | Beta's particle sprite field, which Beta keeps protected and sets with no method (`RenderFields`) |
| Forge's `Item.setNoRepair()`, `isRepairable()` | nothing: Beta's crafting grid repairs no item, so an override is not refused |
| `new ModelRenderer(...)`, a class extending it, `setTextureSize`, `setTextureOffset`, `addBox(...)` returning the part, `addChild` | the bridge's `ModelPiece`, a Beta model part with 1.2.5's many boxes, any texture size (the model's `textureWidth` and `textureHeight` when built) and child parts drawn with it; each box has the faces of Beta's box with texture coordinates scaled to the part's texture. On a part Beta built (a Beta model's), these members stop the game, naming it |
| `ModelBase.render(entity, ...)` | Beta's `render(...)` with the entity recorded as the one being drawn (`EntityModels`); a `super` call reaching `ModelBase` draws nothing, as 1.2.5's; one through a Beta model (`ModelBiped`) is refused |
| `ModelBase.textureWidth`, `textureHeight` | kept per model, 64 and 32 until set (`EntityModels`) |
| `ItemTool.efficiencyOnProperMaterial`, `damageVsEntity`, which a mod tool sets | the loader's accessors (`Items`); Beta keeps them private |
| `EntityPlayer.getFoodStats()` | one 1.2.5 food stats per player, full; Beta has no hunger, so nothing drains it |
| `EntityLiving.getActivePotionEffect(potion)`, `removePotionEffect(id)`, `clearActivePotions()` | the mob's effect of the potion's id; it ends (`MobEffects`) |
| `ChunkCoordIntPair.getCenterXPos()`, `getCenterZPosition()`, `WorldProvider.getAverageGroundLevel()` | the chunk's middle block; 64 |
| `BiomeGenBase.biomeID`, `Chunk.getBiomeGenForWorldCoords(x, z, manager)`, `Chunk.getBiomeArray()` | 1.2.5's id of Beta's biome where it has one (plains 1, desert 2, forest 4, taiga 5, swampland 6, hell 8, sky 9), 23 to 28 for Beta's own (rainforest, seasonal forest, savanna, shrubland, ice desert, tundra), the next number from 29 for a biome another Beta mod adds (in the order 1.2.5 mods first ask); Beta's biome at the place; the chunk's biomes by 1.2.5's index. `setBiomeArray` stops (`Biomes`) |
| `BiomeGenBase.temperature`, `rainfall` | a biome 1.2.5 also has answers 1.2.5's own, which 1.2.5 keeps per biome (a forest is 0.7 and 0.8 anywhere), read out of the player's 1.2.5 JAR (`Climates125`); a biome only Beta has answers the place it was looked up at (as its foliage colour), and read with no place, the game stops |
| A 1.2.5-only biome constant (`BiomeGenBase.jungle`) | a biome of its 1.2.5 number that Beta's worlds never hold, so a mod's comparison with the biome at a place is false (`Biomes.absent`) |
| `BiomeGenBase.biomeList` | 1.2.5's 23 biomes at their 1.2.5 numbers, each with its 1.2.5 climate: Beta's where both versions have it, else the 1.2.5-only biome above; and each biome a 1.2.5 mod builds. Beta's own biomes are not in it, as 1.2.5 has none of them (Forestry sorts its bees' climates by this list, so a bee works in a forest and not in Beta's rainforest) (`Biomes.list`) |
| `new BiomeGenBase(id)`, a mod biome's `super(id)` | Beta's `Biome()` constructor, then the number is kept for the biome (`Ctors`, `Biomes`) |
| `Item.getRarity(stack)`, `getShareTag()`, `ItemFood.setAlwaysEdible()`, `ItemFood.setPotionEffect(...)` | the item's override, else the common rarity; the override, else false; nothing (Beta eats any food at any time); nothing (`Items`) |
| `Item.onFoodEaten(stack, world, player)` called by a mod | a food item's heal and one item used up, else the stack |
| `ItemDoor.placeDoorBlock(world, x, y, z, facing, door)` | the two halves as Beta's door item places them: Beta keeps a hinge on the other side as a turned facing with the open bit |
| `BlockMushroom.fertilizeMushroom(...)` | stops: Beta has no huge mushrooms |
| `GuiContainer.guiLeft`, `guiTop` | what the screen set, else the screen's corner from Beta's menu size (`Screens`) |
| `TileEntitySpecialRenderer.bindTextureByName(path)` | Beta's, and nothing while the dispatcher has no texture manager, as before the first world frame (`RenderFields.bind`) |
| `super(null)` in a menu screen's constructor | an empty menu in its place that stays open, as 1.2.5's player keeps a null one (`Guis.standIn`) |
| `GuiContainer.itemRenderer` | Beta's private one, which a mod's screen reads and sets (`Screens.itemRenderer`) |
| Forge's `Block.setBurnProperties(id, encouragement, flammability)` | Beta's fire table, through the loader's accessor (`Materials`) |
| Forge's `TileEntity.onChunkUnload()`, `Block.isGenMineableReplaceable(world, x, y, z)` called by a mod | the block entity's override, else nothing; stone answers true |
| `Class.getMethod(name, types)` naming a Forge hook | the game method the bridge gives that hook (`ForgeMethods`), so a mod's check that Forge is installed finds it |
| `EntityPlayer.experienceLevel`, `experience`, `experienceTotal`, `addExperience(points)`, `removeExperience(levels)`, `xpBarCap()` | kept per player by the bridge while the game runs, with 1.2.5's level sizes (7, then 3.5 more per level); the points also count toward Beta's score (`Experience`). Beta drops no experience and draws no bar, so only a mod's calls change it; saved with the player |
| `EntityLiving.isPotionActive(potion)`, `onFinishedPotionEffect(effect)` | whether the mob has an effect of the potion's id (`MobEffects`); nothing |
| `EntityLiving.jumpMovementFactor` | kept per mob, 0.02 until a mod sets it; Beta's movement in the air takes its own 0.02 (`Mobs.airSpeed`) |
| `EntityPlayer.foodStats` read as a field | the player's food stats, as `getFoodStats()` |
| `Container.retrySlotClick`, `GuiContainer.handleMouseClick` | the menu's or screen's override, asked by Beta's shift-click that goes round again and by a click on a slot (`Menus`, `MenuSites`) |
| `ModelRenderer.addBox(name, ...)`, `childModels`, `cubeList`, `boxName`, `ModelBase.setTextureOffset`, `RenderLiving.renderModel` | 1.2.5's part tree beside Beta's part: named boxes take the model's texture offsets, the box list holds 1.2.5's translated `ModelBox` (`ModelPiece`, `Pieces`, `EntityModels`); a mob renderer's override draws the model (`Mounts`) |
| `Entity.getParts()`, `isEntityEqual(entity)`, `EntityLiving.onDeathUpdate()`, `attackEntityAsMob(entity)`, `Entity.playStepSound(...)` | the mob's override, asked by Beta's chunk box search, its dead mob tick, its move's steps (`Mounts`, `MountSites`); Beta's own mobs answer as Beta. A monster with no attack of its own hits as hard as it is, as 1.2.5's |
| `FMLClientHandler.instance().onItemCrafted(player, stack, grid)` | each mod's `takenFromCrafting`, then Forge's crafting handlers |
| Forge's `Block.isDefaultTexture` | what the block set, else whether it named no texture file of its own (`Textures`) |
| `KeyBinding.pressed` | whether the binding's key, or mouse button, is down now (`Screens.keyPressed`) |
| `PlayerController.isInCreativeMode()` | the creative flag of Beta's interaction manager |
| `ItemStack.areItemStackTagsEqual(a, b)` | both stacks' tags compared, as `isItemStackEqual` compares them (`ItemStacks.tagsEqual`) |
| `Item.getColorFromDamage(metadata, pass)` called by a mod | the item's override, else Beta's `getDisplayColor(metadata)` (`Layers.color`) |
| Forge's `SoundManager.getSoundsPool()`, `SoundPool.addSound(name, url)` | the pool Beta's sound effects are picked from, through the loader's accessor; the sound added under its name as Beta names its own, played from the URL (a mod's own archive) (`SoundPools`) |
| `new WorldGenTrees(updates)`, and the birch, spruce and big tree features' | Beta's `()` constructors: Beta's trees, as its saplings grow them, set their blocks without block updates (`Ctors`, `Worlds.treeUpdates`) |
| `new BlockFence(id, sprite, material)` (the nether brick fence) | Beta's `(id, sprite)` fence, then the material set on it (`Ctors`, `Materials.taking`, `fenced`) |
| `WorldGenerator.setBlockAndMetadata(world, x, y, z, id, metadata)`, its `(id)` form | Beta's quiet block set, as Beta's features place blocks (`Worlds.featureBlock`) |
| `forge.EnumHelper.addArmorMaterial(name, durability, reductions, enchantability)` | a new 1.2.5 armor material; an armor piece of it is built as cloth, then takes the material's durability and protection for its slot (`ArmorTiers`) |
| `ItemStack.getTooltip()`, `getRarity()`, `Item.getMaxItemUseDuration(stack)` | the name and the item's lines (`Tooltips.lines`); the item's rarity; the item's override, else 0 |
| `StringTranslate.getCurrentLanguage()`, `Minecraft.getVersion()` | `en_US`; `1.2.5` |
| `GuiTextField.isFocused()`, `textboxKeyTyped(char, key)` | the field's focus; a focused, editable field takes the key through Beta's own (`Screens`) |
| `EntityPlayer.canEat(any)`, `isUsingItem()`, `stopUsingItem()` | true (Beta has no hunger); false; nothing |
| Forge's `EntityMinecart.getItemsDropped()` | the cart's item, then its contents for a chest cart (`Items.cartDrops`) |
| Forge's `Block.isAirBlock(world, x, y, z)`, `isBlockNormalCube(world, x, y, z)` called by a mod | the block's override, else no block there; else Beta's solid test |
| `Container.transferStackInSlot` merge override (`mergeItemStack` declared by a mod menu) | the menu's own, else 1.2.5's merge (`Menus.moveItem`) |
| An enum constant a holder builds (`EnumStatus.NOT_SAFE`), a tool material Forge's `EnumHelper.addToolMaterial` adds | made through the JDK's reflection factory on Java 8, and on Java 9 and later (a mixed host runs Java 21) through the enum's constructor as a method handle with the enum's private access, as the enum is not the holder's (`Vanilla.newEnum`); Thaumcraft's static start makes its thaumium material so |
| `Item.setContainerItem(item)` | the item's container set through the loader's accessor (`Menus.containerItem`): 1.2.5 allows it on a stackable item, Beta's setter refuses that |
| `Class.getProtectionDomain()` called by a mod class | the code source of the archive the player installed, not the loader's translated copy (`CodeSources`): Forestry reads its plugins out of its own archive and skips it when it scans the mods folder |
| Forge's `ITextureProvider.getTextureFile()` on a block or item | Forge's blocks and items are texture providers and Beta's are not: the block's or item's file, as `getTextureFile()` answers (`Textures.provided`) |
| `o instanceof ITextureProvider`, `(ITextureProvider) o` | true for Beta's blocks and items as for Forge's, and the cast lets them through (Railcraft's tank cart draws its liquid's block from its file); anything else is no provider and fails the cast (`Textures.isProvider`, `asProvider`) |

Forge hooks Beta's code calls while 1.2.5 mods are installed (`ForgeSites`):

| Forge hook | Where Beta calls it |
| --- | --- |
| `BlockContainer.getBlockEntity(metadata)` overridden by a mod block | `BlockWithBlockEntity.onAdded`, which makes a placed block's block entity, also when a chunk asks for a missing one; when a mod block's own `onAdded` makes none (IC2's, or Forestry's engine's in a network world), the chunk makes it through the block's `getBlockEntity(metadata)`, overridden or not, as Forge's chunk does (`CallSites`, `Blocks.chunkAdded`) |
| `Block.onBlockAdded(...)` overridden by a mod block with a block entity | Beta's `onAdded`; then the block entity is made if the override made none, as Forge's chunk makes it, and one that a block of another mod left at the place goes (`BlockEntityOverrides`, `BlockEntityKeeper.added`) |
| `Block.onBlockRemoval(...)` overridden by a mod block with a block entity | Beta's `onRemoved`; then the block entity goes, whatever the override did, as Forge's chunk removes it (`BlockEntityOverrides`, `BlockEntityKeeper.replaced`) |
| `Item.onItemUseFirst(stack, player, world, x, y, z, side)` overridden by a mod item | first in `ClientPlayerInteractionManager.useBlock` (single player's right click on a block); true ends the click |
| `TileEntity.receiveClientEvent(a, b)` overridden by a mod block entity | a block event at its block (`World.playNoteAt`), from `BlockWithBlockEntity` |
| `GuiContainer.drawGuiContainerBackgroundLayer(partial, mouseX, mouseY)` overridden by a mod menu screen | Beta's `renderMenuBackground(partial)`, which the bridge adds to the mod class, with the mouse position Beta's `render` began with (`OverrideAdapters`) |
| `Block.idDropped(metadata, random, fortune)` overridden by a mod block | Beta's `getDropItem(metadata, random)`, which the bridge adds to the mod class, with a fortune of 0 (Beta has no fortune); a `super` call of the 1.2.5 method is refused |
| Forge's `Block.getLightValue(world, x, y, z)` overridden by a mod block | Beta's light updates, for the block's light at its place (`LightSites`) |
| Forge's `Block.isBlockSolidOnSide(world, x, y, z, side)` overridden by a mod block | Beta's tests of a solid neighbour where Forge 1.2.5 asks the side: doors, rails, redstone wire, levers, fire, ladders, buttons, trapdoors, torches, repeaters, chests and pressure plates (`SolidSites`) |
| Forge's `Block.isBlockReplaceable(world, x, y, z)` overridden by a mod block | Beta's `World.canPlace`, which treats a block that answers true as no block in the way, beside Beta's own water, lava, fire and snow (`PlacementSites`, `Blocks.placedOver`); a mod's own call gets the override, else Forge's default, false |
| Forge's `Block.isBlockNormalCube(world, x, y, z)` overridden by a mod block | Beta's `World.isSolidBlock`, which asks the block first (`PlacementSites`) |
| Forge's `TileEntity.onChunkUnload()` overridden by a mod block entity | the unload of its chunk, before the save handlers hear of it |
| Forge's `Item.onBlockStartBreak(stack, x, y, z, player)` overridden by a mod item | the removal of a block single player mined, with the held item, first; true keeps the block and ends the break, so the tool wears only as the item itself wears it (`Drops.removed`, `Drops.wears`); a guest's break on a host too |
| `Block.dropBlockAsItemWithChance(..., chance, fortune)` overridden by a mod block | Beta's `dropItems(world, x, y, z, metadata, chance)`, which the bridge adds to the mod class, with a fortune of 0; its `super` call drops the stacks of `getBlockDropped` |
| Forge's `Block.getBlockDropped`, `quantityDropped(metadata, fortune, random)` overridden by a mod block | Beta's `dropItems`, which the bridge adds to the mod class: each stack of `getBlockDropped` (Forge's default asks `quantityDropped`), with the chance, on single player's world |
| Forge's `Block.blockStrength`, `canHarvestBlock`, `getHardness`, `Item.getStrVsBlock` overridden by a mod | single player's mining: a block's mining speed and whether it drops (`SurvivalInteractionManager`); a block whose class answers Beta's `getMiningSpeed(player)` keeps that answer |
| Forge's `Block.removeBlockByPlayer(world, player, x, y, z)` overridden by a mod block | the removal of a block single player mined (`ClientPlayerInteractionManager.finishMiningBlock`) |
| 1.2.5's `Item.getItemDisplayName(stack)`, `addInformation(stack, lines)` overridden by a mod item | a menu screen's item tooltip: the name, then the lines in grey below it, on a box grown to hold them (`InventoryMenuScreen.render`) |
| 1.2.5's `Item.getColorFromDamage(metadata, pass)` overridden by a mod item | Beta's `getDisplayColor(metadata)`, which the bridge adds to the mod class, with the pass being drawn (0 for an item drawn once, as 1.2.5 colours it) |
| 1.2.5's `ModelBase.render(entity, ...)` overridden by a mod model | Beta's `render(...)`, which the bridge adds to the mod class, with the entity Beta's entity render dispatcher started drawing last, or the one a 1.2.5 class drew the model with (`EntityModels`); `null` for a block entity's model drawn by Beta |
| 1.2.5's `Item.requiresMultipleRenderPasses()`, `getIconFromDamageForRenderPass(metadata, pass)`, Forge's `getRenderPasses(metadata)` overridden by a mod item | a dropped item, a menu slot's item and a held item drawn in passes: Beta's own drawing runs once per pass, with the pass's sprite and colour (`ItemModelSites`, `Layers`) |
| 1.2.5's `Entity.attackEntityFrom(source, amount)` overridden by a mod entity | Beta's `takeDamage(attacker, amount)`, which the bridge adds to the mod class, with the attacker's 1.2.5 source: a player's or a mob's attack, else 1.2.5's generic damage (Beta's falls, fire and drowning name no attacker). The override's `super` call goes on to Beta's damage of its game parent (`DamageOverrides`, `Mobs.takeDamageSuper`) |
| Forge's `Block.isFireSource(world, x, y, z, metadata, side)` overridden by a mod block | fire's tick, which treats a block answering true as netherrack below it (`Blocks.fireBase`) |
| 1.2.5's `Achievement.getDescription()` overridden by a mod achievement | the achievement toast and screen, which read the description through `Tooltips.achievement` |

Lifecycle: at `mod.init` each mod class is constructed, each of its static fields marked
`@SidedProxy` gets a new instance of the field's `clientSide` class, and its `load()` runs,
archives in discovery order and each archive's `mod_*` classes by name; at `mod.post-init` each
mod's `modsLoaded()` runs. A ModLoader or Forge annotation the bridge does not act on (`@MLProp`)
refuses the mod.
The blocks and items a mod adds, and its TileEntities and entities, are recorded in the registry
facade, owned `bridge-1.2.5:<mod class>`.

**Block ids** are chosen in one place, `api/Ids`: Forge's rule (the default when free, else the
highest free id) inside Beta's 0 to 255. A default above 255 takes a free Beta id and logs it; the id
is saved in the mod's configuration like any id Forge picks. A configured id above the block table
stops the game (`bridge125.block-id`), naming the key: no world is written with a cut-short id.
With several ecosystems the resolver's plan sets the rules instead (docs/resolver/ids.md, "Ids"):
a new block or item id is one no ecosystem holds, wide when the tables are, a block asked next to
the one before keeps its neighbour, a mod's own free-block search walks the wide table, and an item
whose code asks a fixed number another ecosystem holds takes the number `config/bridge-1.2.5.cfg`
saves for it.

`ids.era125-saved` (`SavedBlocks`): with 1.2.5's mods alone a new number is Forge's choice, but none that another mod's
configuration had saved as the game started. Forge asks only which numbers have a block by then: IC2 put beside a Railcraft
already played took a number Railcraft loads later, and the game did not open any more.

## Game classes the bridge patches

The adapter registers these `PATCH` transforms only when it claims at least one 1.2.5 archive; a
game without 1.2.5 mods loads none of them.

| Game class (Feather name) | Patch | What changes |
| --- | --- | --- |
| `ItemStack` | `item-stack-tags` (`StackTags`) | a tag field, saved, loaded, copied, split and compared |
| InfSprites, in a classic pack | a render hook of its own (`SheetHook`) | its item and chunk renderers, which stand in for the game's, bind a 1.2.5 block's or item's own texture file |
| `PlayerInventory`, `InventoryMenu` | `item-stack-merges` (`StackMerges`) | a picked up stack keeps its tag; two stacks join only with equal tags (`ItemStacks.mergeable`) |
| `BlockRenderer` | `block-models` (`BlockModels`), `forge-texture-files` (`TextureSites`) | mod render types drawn by their mod; a block's own texture file in chunks |
| `ItemInHandRenderer`, `entity.ItemRenderer`, `RenderChunk` | `forge-texture-files` (`TextureSites`) | the block's or item's own texture file |
| `BlockWithBlockEntity` | `forge-hook-sites` (`ForgeSites`) | `onAdded` makes the block entity through `getBlockEntity(metadata)`; a block event reaches the block entity's 1.2.5 `receiveClientEvent` |
| `ClientPlayerInteractionManager` | `forge-hook-sites` (`ForgeSites`) | `useBlock` asks the held item's `onItemUseFirst` first |
| `InventoryMenuScreen` | `forge-hook-sites` (`ForgeSites`) | `render` records the mouse position, which a 1.2.5 menu's background method takes |
| `InventoryMenuScreen` | `forge-call-sites` (`CallSites`) | the tooltip's name and lines come from `Tooltips` |
| `entity.ItemRenderer`, `ItemInHandRenderer` | `forge-item-renderers` (`ItemModelSites`) | a dropped item, a menu slot's item and a held item open with `ItemModels`, which draws an item whose Forge renderer takes that drawing, as Forge places it, then with `Layers`, which draws an item of several passes once per pass |
| `entity.ItemRenderer`, `ItemInHandRenderer` | `forge-call-sites` (`CallSites`) | a dropped item's and a held item's sprite come from `Layers`, the pass's while an item is drawn in passes |
| `SurvivalInteractionManager`, `MultiplayerInteractionManager`, `ClientPlayerInteractionManager` | `forge-call-sites` (`CallSites`) | the mining speed (a guest's too) and drop test ask `Harvest`; a mined block is removed through `Drops.removed`. A Lazuria host reckons a guest's dig of a 1.2.5 block, or with a 1.2.5 tool, the same way (site `hosting.mining-speed`) |
| `Block`, where a jar-mod's own Forge gave it `blockStrength` and `canHarvestBlock` | `forge-jar-mod-mining` (`JarModForge`) | those methods answer a 1.2.5 block, and any block dug with a 1.2.5 mod's item, by `Harvest` first: that Forge's own table never heard of either. `Harvest` reads that Forge's levels for the blocks it has none of (`PackForge`) |
| `PathFinder` | `forge-call-sites` (`CallSites`) | a block's material test asks `Mobs.blocked`: a 1.2.5 block's `getBlocksMovement` (an open fence gate) decides |
| doors, rails, redstone wire, levers, fire, ladders, buttons, trapdoors, torches, repeaters, chests, pressure plates | `forge-solid-sites` (`SolidSites`) | a test of a solid neighbour asks the neighbour's Forge `isBlockSolidOnSide` for the side that faces the block (`Blocks.solidFacing`) |
| `RenderChunk` | `forge-render-sites` (`RenderSites`) | a block's render layer is asked of `Passes.layer` with the pass being compiled; compiling's return ends the pass |
| `GameRenderer` | `forge-render-sites` (`RenderSites`) | the mining progress and outline of the block looked at go through `ForgeEvents`, which asks the highlight handlers first |
| `EntityRenderDispatcher` | `forge-render-sites` (`RenderSites`) | `render(entity, x, y, z, yaw, partial)` first records the entity, which a 1.2.5 model's `render(entity, ...)` takes (`EntityModels.drawing`) |
| `Explosion` | `forge-explosion-sites` (`ExplosionSites`) | the blast resistance of a block an explosion reaches is asked of `Blocks.blastResistance` with the world, the place and the centre |
| `RedstoneWireBlock` | `forge-solid-sites` (`SolidSites`) | `shouldConnectTo` first asks `Blocks.connects` |
| `World` | `forge-placement-sites` (`PlacementSites`) | `canPlace` reads the block in the way through `Blocks.placedOver` |
| `FurnaceBlockEntity` | `forge-furnace-sites` (`FurnaceSites`) | `canCook` and `finishCooking` read the result of the stack they cook through `Smelting.cooking`; the furnace is a Forge `ISidedInventory` (fuel below, input above, result at the sides), which mods' tubes and pipes ask |
| `MobEntity` | `mob-health-sites` (`MobSites`) | `heal` stops at `Mobs.maxHealth(this)` instead of 20, which answers 20 for Beta's own mobs and players |
| `PlayerEntity` | `forge-handler-sites` (`HandlerSites`) | `clearItemInHand` tells the destroy tool handlers of the stack that left (`ForgeEvents.toolDestroyed`) |
| `ItemEntity` | `forge-handler-sites` (`HandlerSites`) | `onPlayerCollision` first asks the pickup handlers (`ForgeEvents.pickup`) and returns when one keeps the item; a pickup that went through tells the mods (`ForgeEvents.pickedUp`) |
| `LightUpdate`, `World` | `forge-light-sites` (`LightSites`) | a light update's read of a block's light asks the block's Forge `getLightValue(world, x, y, z)` (`Lights.emission`) |
| `BucketItem` | `forge-handler-sites` (`HandlerSites`) | an empty bucket first asks the Forge bucket handlers (`ForgeEvents.bucket`) |
| `WorldChunk`, `AlphaChunkStorage` | `forge-handler-sites` (`HandlerSites`) | a chunk's unload, and the writing and reading of its compound, tell the Forge save handlers (`ForgeEvents`) |
| `WorldChunk` | `forge-call-sites` (`CallSites`) | `getBlockEntityAt` asks a missing block entity's block through `Blocks.chunkAdded` |
| `DispenserBlock` | `forge-call-sites` (`CallSites`) | `dispense` takes the stack through `ForgeEvents.dispense` |
| `World` | `forge-placement-sites` (`PlacementSites`) | `isSolidBlock` first asks `Blocks.normalCube` |
| `WheatSeedsItem` | `forge-placement-sites` (`PlacementSites`) | `useOn` first asks `Items.plant`, which plants 1.2.5 seeds of another soil |
| `PlayerEntity` | `forge-player-sites` (`PlayerSites`) | `attack` and `interact` first ask the entity interaction handlers; `applyDamage` first asks `Armors.applied` |
| `PlayerEntity` | `era125-flight` (`FlightSites`) | its own tick, its movement by its keys and its fall ask `era/moves/Flight`: the double jump, the lift, the glide, no hurt |
| `MobEntity` | `era125-walk` (`WalkSites`) | the 0.1 and 0.02 that push a mob on the ground and in the air ask `era/moves/Walk`: the speed 1.2.5's AI set on the ground for a mob that runs it; else a player's `speedOnGround` and `speedInAir` once a mod sets them (Thaumcraft's boots), or Beta's own, on the ground times the mob's speed and slowness (`MobEffects.pace`) |
| `PlayerInventory` | `forge-player-sites` (`PlayerSites`) | `getArmorProtection` first asks `Armors.display` |
| `PlayerRenderer` | `forge-player-sites` (`PlayerSites`) | `bindTexture` reads the armor texture names from `Armors.variants`, and binds the file `Armors.texture` answers (a Forge `IArmorTextureProvider` piece's own) |
| `DyeItem` | `forge-bonemeal-sites` (`BonemealSites`) | `useOn` first asks the bonemeal handlers (`Grass.bonemeal`); its flower pick and placement while bonemeal grows grass ask `Grass.flowerChoice` and `Grass.flower` |
| `TallPlantBlock` | `forge-bonemeal-sites` (`BonemealSites`) | `getDropItem`'s seeds go through `Grass.seed` |
| `CraftingResultSlot` | `forge-call-sites` (`CallSites`) | a used up ingredient's container item goes back through `Menus.remainder`: into the grid when its slot emptied, else to the player's inventory or dropped |
| `FireBlock` | `forge-call-sites` (`CallSites`) | the block below fire is read through `Blocks.fireBase` |
| `ToastGui`, `AchievementsScreen` | `forge-call-sites` (`CallSites`) | an achievement's description is read through `Tooltips.achievement` |
| `MinecartEntity` | `forge-cart-sites` (`CartSites`, `CartMethods`) | the cart's type, rail test, rail shape, speed limit, drags, drops, collision box, push, save and load ask `Carts` and `CartEvents`, which call a Forge cart's overrides and the minecart handlers; Beta's three carts answer as Beta |
| `RailBlock`, `RailNode` | `forge-cart-sites` (`CartSites`) | a rail test, a rail's shape and slopes ask `Rails`: a Forge rail's `isFlexibleRail`, `getBasicRailMetadata` and `canMakeSlopes` |
| `Entity` | `forge-entity-data` (`EntitySites`) | Forge's `getEntityData()` is saved and read with the entity (`ForgeData`); `isRiding` also asks the vehicle's `shouldRiderSit` (`EntityData.sits`) |
| `WorldChunk`, `World` | `forge-block-entity-sites` (`BlockEntitySites`) | a null block entity is not set, and a block holds one when Forge's `hasTileEntity(metadata)` says so (`BlockEntities`); their calls of `setBlockEntityAt` place such a block entity themselves in a chunk of another class that tests Beta's has-block-entity table (StationAPI's flattened chunk, where Railcraft's tracks lost theirs: `BlockEntities.setAt`), and the one a mod or a 1.2.5 block replaces there ends, as Forge's chunk ends it, where Beta ticks it on (`BlockEntities.succeeds`: Thaumcraft's portable hole left a hole in the wall for good); one of a 1.2.5 mod's the world takes away while others tick leaves its chunk at once, as Forge's does, where Beta waits for it to say it is removed (`BlockEntities.removedInTick`: BuildCraft's landmark never says so and stayed under the stone a filler laid) |
| `FireBlock` | `forge-fire-sites` (`FireSites`) | a neighbour's flammability and spread chance ask the block's Forge `getFlammability`, `isFlammable` and `getFireSpreadSpeed` (`Fires.chance`) |
| `MonsterEntity` | `era125-spawn-light` (`SpawnSites`) | the light test of `canSpawn` is the mob's own `isValidLightLevel` when it has one |
| `MobEntity` | `mob-health-sites` (`MobSites`) | climbing asks Forge's `isLadder` (`Mobs.ladder`); the mob tick's AI step goes through `MobAi.aiTick`, which runs 1.2.5's AI tasks for a mob whose `isAIEnabled()` answers true. The mob owns its controls, targets and the fact that its AI started in a transient field. Giving it a network id cannot turn its AI off or start another mob's. A static map would keep the mob through its own controls (`Era125MobAiTests.testAControlAndItsMobCanLeaveTogether`) |
| `BlockRenderer` | `forge-call-sites` (`CallSites`) | a fence's neighbour test asks Forge's `canConnectFenceTo` (`Blocks.fenceNeighbor`) |
| `GameRenderer` | `forge-render-sites` (`RenderSites`) | the end of `render(partial)` ticks the mods' per-frame ModLoader hooks (`Callbacks.frame`) |
| `BlockWithBlockEntity` | `forge-hook-sites` (`ForgeSites`) | `onAdded` sets the block entity only when the block made one (`Blocks.setPlaced`) |
| `PlayerEntity` | `forge-enchant-sites` (`EnchantSites`) | `attack` adds the held stack's damage enchantments and acts its knockback and fire aspect on a hit; `applyDamage` takes the armor's protection off first (`EnchantEffects`) |
| `ItemStack` | `forge-enchant-sites` (`EnchantSites`) | `takeDamageAndBreak` asks `EnchantEffects.spared` first: unbreaking spares the wear |
| `WorldChunk` | `forge-mount-sites` (`MountSites`) | an entity found in a box adds its parts there too (`Mounts.added`, 1.2.5's `getParts`) |
| `Entity` | `forge-mount-sites` (`MountSites`) | a move's step sound goes through `Mounts.step`, which calls a mob's own `playStepSound` |
| `MobRenderer` | `forge-mount-sites` (`MountSites`) | the model's draw goes through `Mounts.rendered`, which calls a renderer's own `renderModel` |
| `MobEntity` | `forge-mount-sites` (`MountSites`) | a dead mob's tick asks `Mounts.dying` first, which runs a mob's own `onDeathUpdate` |
| `InventoryMenu` | `forge-menu-sites` (`MenuSites`) | a shift-click that goes round again asks the menu's own `retrySlotClick` (`Menus.retry`) |
| `InventoryMenuScreen` | `forge-menu-sites` (`MenuSites`) | a click on a slot asks the screen's own `handleMouseClick` with the slot (`Menus.screenClick`); a screen that goes tells a 1.2.5 mod's menu that it closed (`Menus.closed`), as 1.2.5 does: Beta's single player tells the player's own menu only |
| `BlockEntityRenderDispatcher` | `gone-block-entities` (`GoneEntitySite`) | a block entity whose block is gone has no renderer: a chunk draws it until it is built anew, and a mod's renderer that asks its block there (EE2's pedestal) stopped the game |
| `Item`, `ItemStack` | `era125-item-probes` (`ItemProbeSites`) | `getSprite(stack)`'s sprite by damage and `ItemStack.getTranslationKey()`'s name by stack go through `ItemProbes`: a 1.2.5 item that refuses a damage it does not know (Railcraft's tracks) throws an `IndexOutOfBoundsException`, as Beta's items do, which Beta-era item lists (HowManyItems) stop at |
| `BowItem` | `era125-bow` (`BowSite`) | `startUsing` first asks `Bows.drawn`: a 1.2.5 mod's bow begins to be drawn, Beta's shoots |
| `World` | `era125-random-ticks` (`RandomTickSites`) | the block tick `tickChunks` gives a random place goes through `RandomTicks.tick`: a 1.2.5 block takes 3 in 10 of them, as 1.2.5 ticks 3 places of a 16-block section where Beta ticks 80 of a 128-high chunk; Beta's blocks take all |
| a game class whose private member a translated 1.2.5 class reaches | `era125-private-reach` (`PrivateReach`) | the member is made public: 1.2.5 opened some of Beta's private members (the creeper's fuse direction, 1.2.5's `getCreeperState()`), and Thaumcraft's tainted creeper calling it stopped the game with `IllegalAccessError` at its first tick; members no 1.2.5 class reaches keep Beta's access |

## Refusals

Every refusal is an `ERROR` finding in the loader's log and report with the subject
`<archive>!<class>`, followed by the fatal `bridge125.refused`, and the game stops. Nothing of a
refused archive is translated.

| Code | Means | Example message |
| --- | --- | --- |
| `bridge125.missing-class` | a 1.2.5 game class Beta 1.7.3 does not have | `names the 1.2.5 class aic (net/minecraft/unmapped/C_...), which Beta 1.7.3 does not have` |
| `bridge125.missing-member` | a 1.2.5 field or method Beta 1.7.3 does not have | `uses the 1.2.5 member yr.bx Lyr; (...C_98888256.f_01382254), which Beta 1.7.3 does not have` |
| `bridge125.unbridged` | a ModLoader, Forge or FML class or member, or an overridden `BaseMod` callback, the bridge does not provide yet | `names the 1.2.5 API class forge/EnumHelper, which the 1.2.5 bridge does not provide yet` |
| `bridge125.unhooked` | a mod class overrides a method Forge adds for its patched game code to call (`getFlammability`, `isLadder`, ...): Beta never calls it, and the bridge does not call it either (`canUpdate`, `getTextureFile`, `getBlockEntity`, `onItemUseFirst`, `getLightValue`, `isBlockSolidOnSide`, the harvest and drop hooks above are called) | `overrides the Forge 1.2.5 hook getFlammability(...), which Beta 1.7.3 never calls and the 1.2.5 bridge does not call yet` |
| `bridge125.unhooked` | a mod class overrides a 1.2.5 game method Beta lacks (its 1.2.5 signature), which 1.2.5's game calls and Beta's never does, unless the bridge adapts it (above) or 1.2.5 calls it only for what Beta has none of (an inventory's item on closing, an item's rarity, glint, enchantability or multiplayer tag) | `overrides the 1.2.5 method b(Laan;)I (Item.getUseDuration), which Beta 1.7.3 does not have, so the game never calls it` |
| `bridge125.library` | a class that is not in the 1.2.5 archives, the game, the bridge or the platform (another mod) | `names buildcraft/api/BuildCraftAPI, which is not in the mod archive, ...` |
| `bridge125.side` | a 1.2.5 mod on a server | |
| `bridge125.client-jar` | the mod reaches what only 1.2.5 has and the player's 1.2.5 JAR is missing or another file | `... from your own Minecraft 1.2.5 client JAR, which is not there: put Mojang's 1.2.5 client.jar at <path>` |

An overridden callback or Forge hook is refused rather than ignored: a mod whose `keyboardEvent`
or `getFlammability` never runs would load and quietly behave differently. Two refusals happen in
the running game instead, because they depend on a value: a configured block id above 255
(`bridge125.block-id`) and an in-game hook asked for every frame (`setInGameHook(mod, true, false)`).

## Bundled cables

A RedPower cable reads all sixteen channels even when the saved
`pwrs` array is shorter. Beta returns an empty array for a missing
key. Keep each supplied channel and start the missing ones unpowered,
as on a new cable (`CablePatch`). The writer stays the same.

## Pausing

Beta keeps taking screen input while the world is paused. The bridge
withholds FML's `WORLD` at both ends of those ticks and skips clocked
in-game ModLoader hooks. Otherwise IC2 keeps draining an enabled saber
through the pause menu. Screen, frame and `GAME` handlers continue.
A screen that lets the world run still gets a world tick.

## A builder in another world

BuildCraft uses an artificial player when a filler, robot or stripes
pipe uses an item. Reuse that player while its world matches. Ask the
mod to make another when it differs, so both the item and its user
see the world of the machine. The same check applies on a host after
the player cache has wrapped the factory's read
(`BuilderWorldTests.testTheFillerPlayerBelongsToItsWorld`).

## Path markers

A BuildCraft path marker saves each neighbour under its own three
coordinates. The second link uses `x1`, `y1` and `z1`, the keys the
reader already expects. A second write under the first link's keys
erased that link. Old saves keep the coordinates they still have
(`PathMarkerPatch`).

## Canning

The IC2 canner saves its progress as a short under `LazuriaCanning`
(`CannerPatch`). Its energy and inventory already survive a reload.
Keep the work they paid for, even between the steps of filling a fuel
can. A save from before this change starts with zero progress.

## Growing near the sky

Forestry checks the room for firs, rubber trees and giant mushrooms
against the bridge's world height, 128 in Beta (`TreeHeightPatch`).
Its own fixed 256 allowed a trunk whose crown the world could never hold.

## Pipes in a second world

BuildCraft's client proxy returns zero for every world. Its pipe table
therefore shared coordinates even between two dimensions. The index now
uses the world itself as the key. Rendering through a world region uses
its world too. A view without an identifiable world gets an empty index.
The table has ordinary world keys for `LeftWorlds` to release
(`PipeWorldsPatch`).

## Known limits

- **Block dispensers and carts.** A classic block dispenser switching off can collect only
  Beta's three cart kinds. In every world it leaves a bridged cart in place, before ejecting its
  rider or removing it. Count the target as handled so the rail underneath also stays. Follow
  the cart whose type selects the conversion. Two builds exchange the locals for the cart and
  its type (`DispenserTests.testAConvertedCartAndItsTrackStayPut`).

- **Saving a transfer.** An in-place count change bypasses the inventory setter. After a
  BuildCraft or Railcraft top-up, notify the destination. After a Logistics provider splits a
  stack, notify the source. Otherwise an idle chunk can reload its old count after the other
  end has saved the new one.

- **Pouring by hand.** A BuildCraft tank or refinery can take part of a pipe transfer, but
  the player would spend an entire can or bucket for that part. Ask the same fill path with
  storage disabled first and pour only if all of it fits across the available tanks or slots.

- **Empty drop lists.** A block's drop hook can answer null when its block entity is missing.
  Give the breaker a fresh empty list. It can then iterate safely without inventing a default drop.

- **Distant links.** IC2 checks the other teleporter in its chunk. If it gets no chunk or the
  dedicated host's empty stand-in, stay inactive and keep both the machine's and transmitter's
  coordinates. A loaded chunk where the block is gone still clears the link. This grants no
  chunk loads and no travel between dimensions.

- **Compacting pipe.** The powered pipe saves only numbers and emits batches of up to 64.
  Let tagged items and items with a smaller stack limit travel through it as they entered.
  It still accumulates ordinary stacks of fewer than 16.

- **Stacks in flight.** BuildCraft also groups travelling items inside a crowded pipe and
  when the pipe breaks. Require matching tags there, keeping its damage, routing and size checks.
  By the time an inventory sees a combined stack the second tag is already lost.

- **Farm outputs.** Forestry planters and harvesters use the slots exposed towards the farm,
  respecting both stack limits, damage and tags. Charge the harvest only for the increase the
  slot kept. A classic filter can silently trim a whole harvest to one item.

- **Power routes.** IC2 can cache a machine which another mod removes without leaving its
  network. Before asking a sink for demand and before paying it, check that the loaded chunk
  still holds that very machine. Check the conductors at delivery too, since another delivery
  can melt one. Skip a broken route without spending and let that source discover again.

- **Recipes needing a player.** A BuildCraft automatic table has no crafting slot to wear a
  registered tool, move charge between stars, return cart fittings or exchange tank filters.
  Decline these recipes at preview and collection so the table refunds the inputs. Use a
  player bench for them. The table logs the reason once per output item. Making the first star,
  upgrading empty stars and building a tank cart still work automatically. Check the stack actually
  withdrawn from each neighbour in the crafting grid. An empty pattern can draw a charged star
  with the same id and damage (`testAnEmptyUpgradeNeedsNoChargeTransfer`).

- **Tube batches.** A RedPower filter may select different variants. Once the first slot supplies
  the stack, collect only matching damage and tags, up to the item's limit. Add only the count
  actually handed over by each further slot. Leave the other variants for another pulse.

- **Automatic table supplies.** Only the slots exposed towards a BuildCraft table may refill its
  pattern. Keep the actual withdrawal for a refund and skip a refusal. Refunding the preview could
  otherwise create an ingredient even when a pipe merely asked what the table could make.

- **Railcraft 5.4.7b item loaders**. Before inserting a copy of a multi-item result, check that the receiving
  side can take the whole result. A partial insertion would leave the recipe unspent. Two special inventories
  cannot promise that much space, so a multi-item result waits for ordinary storage. Single items keep their
  usual path (`testAWholeRecipeMustFitOnTheCartSide`). When the source search runs out of slots,
  refuse the move. Its last rejected stack is still in hand and the slot to debit is already
  past the end (`testAFilterCannotCopyTheLastRejectedSlot`).

- **IC2 1.97 trades**. Count stock, take goods and store payment with the same tags. Orders and deposits
  keep a copy of the sample's tag. Both the quote and insertion respect the receiving inventory's stack
  limit, including deposits from a miner through the same helper (`testThePriceAndTheDepositKeepTheirTags`).

- **Stored stacks**. In BuildCraft 3.1.5 pipe insertion, RedPower 2.0pr5b2 tube insertion and Railcraft 5.4.7b
  inventory moves, a count may join another count only when the tags match too. The same applies to Forestry
  1.4.8.6 backpack transfers and stack utilities, and EE2 1.4.6.7 bag, alchemical chest and condenser storage.
  Otherwise a drone can acquire another drone's genes. Keep recipe and filter comparisons separate
  (`testTwoDroneTagsAtTheSamePipe`).

- **Texture files**: the held item, dropped items, inventory slots and world chunks draw a block
  or item from its own file (`TextureSites`, a patch of Beta's renderers). A chunk draws such a
  block on its own, so many of them cost more than in Forge, which batches them per file. So do the
  bits of a block dug or broken (`ParticleSites`, `digs/BlockBits`): from the terrain sheet a Thaumcraft log
  threw bits of whatever Beta has there. A piston moving such a block still uses that sheet.
  `ModLoader.addOverride` puts a picture in a free place of the game's sheet, kept by Beta's ModLoader when it is there.
- **Rendering**: Beta has no light map. A 1.2.5 light value carries Beta's light level of the place, and
  a 1.2.5 class's tesselator colours are drawn times that level's brightness (`Lights`, `Tesselators`),
  so a block lit by 1.2.5's light map is shaded as Beta shades its own blocks, not with the light
  map's colours or flicker.
- **Item stack tags**: Beta's copy, split, save, load and `matches` keep the tag, an item picked up keeps it
  (`StackMerges`), and the player's inventory and every menu put two stacks together only when their tags are equal,
  as 1.2.5 does. A mod's or a game block's own code that builds a stack from another's id, count and damage loses it.
- **1.2.5-only content** translates only as far as Beta has what it uses. 1.2.5's mob AI (goal
  selectors, path navigation, look, movement and jump controls, translated from the player's JAR) runs for a
  mod mob whose `isAIEnabled()` answers true; Beta's own mobs keep Beta's AI. A mod mob built on a game mob whose
  1.2.5 `isAIEnabled()` answers true (Thaumcraft's Brainy Zombie on the zombie, its tainted creeper on the creeper)
  gets that mob's 1.2.5 AI as in 1.2.5: the 1.2.5 constructor's code after its parent's call, out of the player's
  JAR, is translated as a static `start(mob, world)` (`VanillaAi`), run right after the mod mob's game parent is
  built (`MobAi.start`), and the mob answers `isAIEnabled()` true unless it overrides it. Before, the Brainy
  Zombie ran Beta's zombie AI and turned to the player where 1.2.5's stays still in its cell. A parent whose
  constructor the bridge cannot translate is named in the log (`mobs.era125-ai: ... left out`), and its mod mobs
  keep Beta's AI. One of Beta's own zombies, skeletons or creepers runs 1.2.5's AI from the moment a mod gives it a goal
  selector (`MobAi.given`), and until then its attack target is the one Beta's AI has: Thaumcraft's charm against
  the undead turned nothing away, for the zombie went on with Beta's AI, and in 1.2.5 it goes for its own kind. The
  navigation's path asks go to
  Beta's path finder without 1.2.5's door and water flags, its path members work on Beta's path (`Paths`), a
  mob's age is Beta's despawn count and `canAttackClass` answers as 1.2.5's (`MobTargets`). Potions, brewing stands and
  enchanting tables load (a mod's blueprints and recipes name them) but stop the game when one is drunk,
  thrown or opened. A timed item use (eating, drinking) ends at the next tick, as Beta uses items at once:
  Forge's `onUsingItemTick` is told of that one tick, and an item that only overrides
  `onPlayerStoppedUsing` (a bow) is let go with no time left, a full draw. An item 1.2.5 lets a player use for an
  hour (72000 ticks) and that has an `onUsingItemTick` works at each tick while the button is down
  (`moves/HeldUse`): Thaumcraft's wands of fire and water worked one tick in five. A guest's client tells its host
  when the button comes up (`Lazuria125Use`). A mod's bow built on the game's is drawn and let go by its own code
  (`moves/Bows`): Thaumcraft's bone bow shot Beta's arrows at each click and never wore. Beta's bow stays Beta's.
- **Beta's own content** (`BetaContent`, on unless `[bridge125] beta_only = false`). The mods know blocks, items and
  mobs of 1.2.5's game that Beta does not have. They load, so that the mods do, but none enters the world:
  - A mod can replace a block with a version that does more. A replacement of the same specific kind or a
    subclass, with the same name and the very block item the bridge made, stays out too. Stone brick that
    grows moss is still stone brick. A mod that takes the number for a different block keeps its recipes.
  - Ingredients (`BetaIngredients`): once every mod has added its recipes, a blaze rod, blaze powder or ghast tear becomes
    gunpowder; an ender pearl a diamond; a gold nugget a gold ingot; iron bars an iron ingot; a cauldron a block of iron;
    a glass pane or bottle glass; a fence gate or nether brick fence a fence; stone brick sandstone, the mossy one mossy
    cobblestone; nether brick brick; a redstone lamp glowstone; magma cream a slimeball; a glistering melon a golden
    apple; a spider's eye string; vines leaves; a lily pad cactus. A bottle of water in
    Thaumcraft's infusions is a bucket of it, as in the mod's own urn (`BetaStandIns`). This covers the crafting table, Railcraft's rolling
    machine, Forestry's carpenter and Thaumcraft's infuser.
  - A recipe that makes one of 1.2.5's own items, or asks for one with nothing in its place, is out: something of Beta's
    may stand for what a recipe asks, never for what it makes (Forestry's carpenter made a diamond of what bees give). So are the farms and
    harvesters of Forestry for melons, nether wart and huge mushrooms, which would have nothing to grow, and the research
    of Thaumcraft's charm of souls, which eats the experience Beta's mobs do not drop.
  - `recipes.as-drawn` (`DrawnRecipes`): Beta takes a shaped recipe also as its mirror image, so of two mods' recipes that
    are each other's mirror image the first made both ways round and the other's result could not be had (RedPower's
    screwdriver beside a classic mod's scepter). Where both would match, each takes only its own drawing. A wildcard
    alone still takes either orientation. Keep each recipe in place with its original owner so that the recipe plan
    cannot pick the other tool or restore the unrestricted recipe as a removal. Read each shape once at startup.
  - The furnace loses recipes that name one on either side, in Beta's table by id and Forge's by metadata.
    Withdrawing a metadata recipe also withdraws the recipe plan's copy. IC2's rubber wood would otherwise
    cook into jungle wood, a fourth kind of log that Beta does not have.
  - The other machines' recipes that name one are out (IC2, Railcraft, RedPower, Forestry): a swap there would make more
    of an item out of itself. A rock crusher only loses that one result. A mod that keeps its recipes in lists side by
    side (Thaumcraft's infusions: results, ingredients, costs) loses the recipe from each of them (`TableRows`).
  - A block set in the world gives way: stone brick to cobblestone (mossy to mossy), mycelium to dirt, a melon to a
    pumpkin, the stone a silverfish hides in to plain stone or cobblestone, vines and all others to air.
  - Gifts: IC2's scrap boxes give a bone for rotten flesh and cooked porkchop for steak and chicken; its gold crop gives an
    ingot one time in nine for a nugget; its melons and nether wart are not bred, and a pumpkin is the pumpkin's seed.
    Thaumcraft's zombies drop feathers; a research asks for and is led to by what stands for the item, a bone for rotten
    flesh and a bookshelf for an enchanting table among them. Equivalent Exchange gives 1.2.5's items no worth, its collectors turn alchemical
    coal into glowstone at once, and its philosopher's essence makes Beta's mobs (`BetaStandIns`).
  - Nothing shows or gives one: How Many Items does not list them, the console's `give` answers that there is no such
    item, and one a player carries all the same is taken away with a line in the log (`KeptOut`).
    `-Dlazuria.bridge125.beta-audit=on` lists what the mods' own tables still name.
  - Thaumcraft's two enchanting tables put on an item Thaumcraft's own enchantments alone (its nine: repair, potency, relic
    hunter, vampiric, soul stealer, ice and venom aspect, striding, swimming), none of 1.2.5's nor of another mod's (RedPower's against endermen, which Beta has none of); an item none of them comes
    to is offered nothing and costs no vis (`OwnEnchantments`, `BetaEnchantments`). One an item already has stays and acts.
  - Wood, saplings, leaves, sandstone, slabs and planks of a kind Beta does not know are kept out too; planks a recipe
    makes of such a kind are Beta's.
- **Enchantments** a mod puts on a stack are kept in its tag (`ench`, as 1.2.5 keeps them) and act through
  1.2.5's own `EnchantmentHelper` (translated from the player's JAR, `EnchantEffects`): sharpness, smite and
  bane of arthropods add to the player's attack, knockback and fire aspect act on a hit, efficiency adds to the
  mining speed of a block the tool harvests, unbreaking spares the wear and armor protection takes its share of
  a hit whose cause is named (capped as 1.2.5 caps it, the remainder carried per player), feather falling and
  fire, blast and projectile protection by that cause (`DamageSites`). Looting, fortune, silk touch and
  respiration do nothing: Beta's drops and air ask no enchantment. A mod's enchanting button (`clickMenuButton`)
  acts in single player, and on a host it rides the bridge's own channel (`Lazuria125Button`) and is pressed in
  the guest's menu on the host.
- **Kept, not applied**: a mob's move speed, an arrow's damage and knockback,
  and the field of view a mod sets are kept and read back; Beta's movement, arrows and camera use their own.
  `World.villageCollectionObj` is an empty collection: Beta has no villages. `ModLoader.addSpawn` keeps the
  weight; Beta's spawner picks its own pack sizes. A mob's armor (`getTotalArmorValue`) is taken off the
  damage Beta applies to that mod mob.
- **Experience** a mod gives or takes (EE2's Mind Stone) is saved with the player (`XpP`, `XpLevel`, `XpTotal`,
  as 1.2.5 saves it) and read back; Beta shows none of it. A mob's air speed a mod sets moves nothing.
- **Crafting containers**: a used up ingredient's container asks the item's
  `doesContainerItemLeaveCraftingGrid` (`Menus.remainder`); one that leaves goes to the player's inventory, else
  dropped, one that stays goes back into the grid when its slot emptied. Beta's own items stay in the grid as
  Beta puts them.
- **Reflection by name** (`Class.forName("pb")`) is not translated. FML's `ReflectionHelper` is, and so is a mod's own `Class.getDeclaredFields()` and `getDeclaredField(name)`, for the game classes the archive names as class constants (the array keeps 1.2.5's positions; a field Beta lacks is a static `Void` field of the bridge that reads null); a game object's class reached only through `getClass()` is read with its Beta fields.
- **Multiplayer is a Lazuria host's.** Beta's own server does not load 1.2.5 mods, and a 1.2.5
  mod on a client that joins Beta's server is told of no connection and receives no packets.
  Forge's own network id packets (`NetworkMod.onPacketData(connection, id, data)`) and ModLoader's
  server-side callbacks (`serverCustomPayload`) are not carried: the host runs the client builds,
  whose code answers only the client's side.
- **Forge's special armor** sees a generic damage source: Beta's damage carries none. A dispenser a
  mod handled clicks as an empty one. FML's render and menu ticks never run, and its world ticks run
  once per game tick after Beta's.
- **Biomes**: a 1.2.5 mod sees Beta's biomes under 1.2.5's ids where 1.2.5 has the biome, else
  under 23 to 28, and another Beta mod's biome from 29; writing a chunk's biome array stops the game. A biome 1.2.5 has
  answers 1.2.5's temperature and rainfall; one only Beta has, the place's where it was looked up last. Forge's dungeon loot (Beta's own dungeon items with
  Forge's weights, then the mods') is what `getRandomDungeonLoot` draws from; Beta's dungeons pick their
  chests' loot themselves and do not hand a mod's item out.
- **Minecarts**: Beta's minecart asks Forge's cart and rail hooks only while 1.2.5 mods are installed. A Forge
  cart's own speeds and drags apply, its 0.4 speed limit a float as Forge's (0.4000000059604645); Beta's
  three carts keep Beta's numbers exactly. A Forge cart's own `applyDragAndPushForces()` and
  `updatePushForces()` run where Beta's tick drags an empty cart and turns a furnace cart's push (Railcraft's
  tunnel bore drags without the furnace's 0.9, its steam cart pushes at 0.4). Its fuel burns by Forge's
  `updateFuel()`, one each tick, not by Beta's one in four: Railcraft puts its own cart in the furnace cart's
  place, and one coal drove it for good. A Forge cart saves and loads
  its push and fuel when it is powered and its items when its own class gives it an inventory, as Forge's cart
  does; Beta's own inventory size (27 for any cart) does not count for it.
  **A jar-mod's copy of the minecart takes the cart hooks too.** The end of the tick tells the minecart
  handlers the rail's place, which Beta's tick keeps in locals 1 to 3. A copy whose paths meet at its last
  return with other values there (a classic pack's cart fix jumps there from its interpolating branch, which keeps
  doubles in those locals) passes three new locals instead, which copy each int locals 1 to 3 take and start as
  `CartEvents.UNSET`; a tick that read no place tells no handler. Before, the copy failed verification as the
  first 1.2.5 mod touched the cart (Railcraft's ore handler, with a classic pack). Beta's own tick is
  patched as before.
- **1.2.5 game blocks beside other packs**: with several ecosystems, a 1.2.5-only block or item the bridge builds
  (`Block.VINE`, the cauldron, `Item.BLAZE_ROD`) on a number a classic or StationAPI mod holds moves to a free
  number, kept in `config/bridge-1.2.5.cfg`; the other mod keeps its own (rule `ids.era125-vanilla`, resolver/README.md
  "Ids"). Alone they keep 1.2.5's numbers.
- **Moved archives keep the game's folder**: a class moved under `era125/` (Forestry, Thaumcraft, Railcraft and
  Extra Bees carry BuildCraft's API, which a classic pack's BuildCraft also has) asks `getMinecraftDir()` and gets the
  game's folder, so Forestry's scan of `mods/` finds Extra Bees (resolver/README.md, "Class ownership").
- **A copy keeps its own files**: a 1.2.5 copy of a mod another ecosystem also has (BuildCraft and Logistics
  Pipes 1.2.5 beside the classic and StationAPI copies) gets `era125/` in the game's folder from
  `getMinecraftDir()` and `mcDataDir`, so it never reads its namesake's `buildcraft/config/buildcraft.cfg` (rule
  `mods.copy-files`, resolver/README.md "The same mod"). Alone, a 1.2.5 mod keeps the game's folder.
- **Shears** shear a mod's `IShearable` block as Beta's shears in hand start its break; on a host the guest's
  dig runs in the guest's player context, so the guest's shears shear there too.
- **Mob parts**: a 1.2.5 mob's body helper (`EntityBodyHelper`) is kept and read back, not run: Beta turns a
  mob's body itself. `ItemTree(id, block)` builds Beta's log item, whose sprite is the log's.
- **Block entity update packets** (packet 132) a block entity describes itself with reach a guest on the
  bridge's channel (`Lazuria125Tile`) behind the block entity's save data and are handed to its `onDataPacket`.
- **The player's own Beta ModLoader** also scans `mods/` for `mod_*` classes; a pack with both is
  not tested yet.

## Multiplayer

A Lazuria host (`Launch host`, docs/reference/host.md) is a client world with no window, so it runs the
same client builds of the 1.2.5 mods as its guests, and the host's rules hold for them
(docs/reference/host-contract.md): the host's world is the only world, a menu a mod opens for a guest
runs on the host and the guest replays the action that opened it, block entities reach guests as
their save data. A mod's block entity is built anew from that data on the guest, as a chunk load
builds it, but the one the guest's open menu shows: a Forge 1.2.5 block entity sets its parts up once from
its world (BuildCraft's pipe), and data re-read in place left a pipe's items without a world, which
stopped the guest as it drew them. On top of that, the 1.2.5 mods talk over 1.2.5's custom payload packet (250),
which Beta's protocol does not have; the host's side channel carries it ([custom
payloads](host-contract.md#custom-payloads)):

| Question | Answer |
| --- | --- |
| When? | Only when host and guest have the same 1.2.5 mod set: the resolver's agreement names each 1.2.5 archive by its SHA-256, and a guest whose agreement differs leaves (`ids.same-plan`). Without 1.2.5 mods nothing is carried, and a vanilla Beta client cannot join a Lazuria host anyway (`login.refusal`) |
| Host to guest | Each block entity's Forge `getDescriptionPacket()`, when it is a custom payload or a block entity update packet (132, on the bridge's `Lazuria125Tile` channel), right behind the block entity's save data: Iron Chests' facing and top stacks, an ender chest's frequency, Tube Stuff's retrievulator face |
| Guest to host | What a mod's client code sends: `NetClientHandler.addToSendQueue`, `ModLoader.sendPacket` |
| A mod's own packet | A class a mod gave a number of the packet table (`Packet.addIdClassMapping`: RedPower's 211 describes a block entity, its 212 is a click or a key in one of its screens) rides the bridge's `Lazuria125Packet` channel both ways (`api/ModPackets`): on the host it is handled as that guest's action; a block entity's description made of one follows its save data |
| Received on a guest | the channel's ModLoader mod (`receiveCustomPacket`, with a translated custom payload packet), then the channel's Forge handlers on the connection to the host |
| Received on the host | what the mod's patch lets a guest ask (`GuestMessages`: a setting in a Railcraft machine's screen the guest reaches, a click in a RedPower menu), run as that guest's action. Nothing else reaches the mod's own reader: a client build takes each message for its server's, and Forestry's laid any stack a guest named into any chest. `host.guest_channels` opens a channel for a mod whose one build answers both |
| What only a mod's server build reads | IC2's, EE2's and GraviSuite's guests tell of the keys they hold and of their clicks in messages the client build a host runs cannot read. Each mod's patch reads them (`mods/patches/ic2`, `ee2`, `gravisuite`) and the host acts as that guest (`api/guests/GuestActs`): the keys each guest holds answer the mod's questions about that player (`GuestKeys`), EE2's keys do what they do in single player, and GraviSuite's chestplate ticks for each guest. For worn items that measure a leap, compare heights only within one body and one world. A guest keeps its keys through respawn, but arriving higher up costs no jump (`GuestMotion`, `GuestReplayTests.testAChangeOfBodyOrWorldIsNotAJump`) |
| Fields an IC2 block entity names (`getNetworkedFields`: whether it works, a crop's size) | behind its save data on the bridge's `Lazuria125Fields` channel; the guest sets them and tells the block entity, `onNetworkUpdate` (`NetworkFields`) |
| Connections | Forge's `IConnectionHandler.onConnect` and `onLogin` (with no login packet) when a guest joins, on both sides; `onDisconnect` when it leaves; on a guest also ModLoader's `serverConnect` and `serverDisconnect`. After the callbacks, even if one throws, the bridge removes that connection and its remaining channels so the guest can be collected (`Era125PacketTests.testAClosedConnectionLosesItsChannels`) |
| Code | `api/Channels`, wired to the host's `hosting.payload`, `hosting.description`, `hosting.connected` and `hosting.disconnected` sites; the host's `Payloads` |

## Live check

`java -cp local/loader-deps/asm-9.10.1.jar src/playtest/probes/accept/Stops125Audit.java GAME_DIR/.lazuria/derived` reads
the classes a run with 1.2.5 mods translated and names each place where the game would stop in play for what Beta lacks
(`Stops125`) that a mod can reach, with the way there. One that never runs in Beta stands with its reason in
`src/playtest/resources/stops125.tsv`; any other fails.

Before a release, start the same mods twice with `-Dlazuria.bridge125.beta-audit=on`, the second time with
`-Dlazuria.bridge125.beta-only=off` too, and compare the two logs:
`java src/playtest/probes/accept/RecipesAudit.java LOG_BETA_ONLY LOG_WITH_ALL`. It names each recipe that asks for a
stand-in, makes less or is gone, and fails when one makes another thing than it did or when nothing was listed.

The tests run the fixture mods through the official Beta client classes. The single-player
acceptance runs them in a live headless client:

```text
java build/Build.java check
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-solo                 # the fixture mod plays a world
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-solo <1.2.5 mods>    # the game stops with the findings
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-solo <1.2.5 mods> plays place=54:0 use=item.woodIronUpgrade
#   the mods load; a chest is set beside the player and right-clicked with Iron Chests' upgrade
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-solo <1.2.5 mods> plays place=54:0 use=item.woodIronUpgrade,hand,mine:item.pickaxeIron
#   then clicked with an empty hand, and mined with an iron pickaxe: the run reports the ticks and the drops
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-solo <EnderStorage and CodeChickenCore> plays place=241:0 use=mine:item.pickaxeDiamond ticks=800
#   ticks=<n> plays longer, for a block that takes long to mine (an ender chest mines like obsidian)
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-host <Iron Chests, EnderStorage and CodeChickenCore>
#   a host and one guest: the guest places an iron chest and opens it from the host's container, puts
#   cobblestone in, places an ender chest, dyes its frequency and opens it; custom payloads cross on the
#   IronChest and EnderStorage channels, and the guest's view matches the host's
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-host <BuildCraft and RedPower> scene=machines
#   the guest places BuildCraft's Automatic Crafting Table and opens it from the host's container, then
#   places and right-clicks a RedPower lamp; the host keeps both, and the guest's view matches the host's
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-solo <IC2> plays place=246:0 beside=250:3 fill=1:263:8 use=hand
#   an IC2 generator with coal in its fuel slot and a macerator east of it; the generator's menu opens, and the
#   run prints both block entities' save data: the generator burns, the macerator holds its energy
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-host <IC2> scene=power
#   the guest places a generator and a BatBox, opens the generator from the host's container and puts coal
#   in; the host's BatBox stores the generator's energy. IC2 sends its machines' facing and activity only,
#   so the guest's block entities are compared by where they stand
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-solo <EE2> plays place=175:0 use=hand ticks=400
#   an EE2 energy collector opens its menu and gathers sunlight; place=179:0 opens the transmutation tablet
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-host <EE2> scene=exchange
#   the guest places a collector and a transmutation tablet and opens both from the host's containers; the
#   host's collector gathers sunlight
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-solo <Forestry> plays place=205:0 use=,,,hand,mine:item.pickaxeIron
#   a Forestry fermenter (machine block 205 in Forestry's base.conf, metadata 0) opens its menu once it ticked,
#   and mines back into itself
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-solo <RedPower Core, World, Wiring and Machine> plays place=150:0 use=hand,mine:item.pickaxeIron
#   a RedPower deployer opens its menu and mines back into itself
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-solo <Railcraft> plays place=1:0 beside=1:0 use=205#12,205#12@1:0:0,328@0:1:0,push@0:1:0
#   Railcraft's track is laid on the placed block and east of it, its cart set on the track and pushed east
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-host <Railcraft> scene=rails
#   a host and one guest: the guest lays a rail and a boarding track, places a cart and walks into it, and opens
#   an item loader from the host's container; the host saves the track and the cart
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-solo <Thaumcraft> plays place=241:0 use=hand
#   Thaumcraft makes a world (its monoliths and trees among it), and its condenser opens its menu and saves
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-host <Forestry> scene=forestry
#   the guest places a fermenter, opens it from the host's container and shift-clicks wheat in; scene=deployer
#   (RedPower Core, World, Wiring and Machine) does so with a deployer and cobblestone, scene=condenser
#   (Thaumcraft) opens a condenser, scene=buffer (Immibis Core and Tube Stuff) puts cobblestone in a buffer
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-solo <Dragon Mounts> plays place=122:0 away=6 clear=3 use=hand ticks=400
#   the dragon egg is set six blocks east in an emptied box and right-clicked: it hatches, and the run reports
#   the dragon (GUEST mob) and draws it once through Beta's entity renderer (GUEST drew)
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-solo <Forestry and Extra Bees> plays place=249:1 use=,,hand ticks=400
#   Extra Bees' acclimatiser opens its menu and saves
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-solo <Immibis Core and Tube Stuff> plays place=194:1 use=hand ticks=300
#   Tube Stuff's auto crafting table opens its menu and saves; place=194:5 does so with a retrievulator
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-solo <RedPower Core, World, Wiring, Machine and Control> plays place=149:1 use=hand ticks=300
#   RedPower Control's CPU opens its menu and saves; place=149:0 does so with a display
```

A host run compares the guest's view with the host's trace once the host held still around it: the guest
traces its world six times after the scene, and the first view that has host records unchanged from 10
ticks before it to the first record after it is compared with that record (`TraceRecord.settled`). A change
still on its way to the guest shows as host records that differ, and moves the comparison to a later view.

The oracle plays cases on the original game and on the bridge and compares them tick by tick:

```text
java src/playtest/probes/accept/MixedHostAcceptance.java oracle125 src/playtest/resources/oracle125
#   each case (src/playtest/resources/oracle125/*.case) runs twice on the player's own Minecraft 1.2.5 with ModLoader 1.2.5
#   and Forge 3.3.8.152 jar-modded in (pinned in $ORACLE125_HOME/pins.properties, never committed), and on Beta with the
#   bridge, with the original's configuration and wide block ids; a fact that differs between the original's own two
#   runs is its chance and is not compared; the verdict of each case goes to $ORACLE125_HOME/ledger; the run ends
#   in error when a case diverged, was flaky or could not play, and --report-only ends it without error
ORACLE125_TAG=mixed ORACLE125_BASE=<instance> ORACLE125_TOML='[mods.prefer]\nbuildcraft = "1.2.5"' ... oracle125 <cases>
#   the same cases with the bridge beside another pack (OracleBase: its game directory, mods, lazuria.toml lines,
#   libraries and Java), compared with the same original traces; verdicts go to the ledger as <case>@<tag>
java src/playtest/probes/accept/MixedHostAcceptance.java bridge125-host <BuildCraft and Forestry> scene=chain
#   a host and one guest: the guest lays a chest of saplings, BuildCraft pipes powered by a redstone engine and a
#   Forestry fermenter; the host's saved chest and fermenter must hold what the oracle case integ.mp-chain ends with
#   on the original 1.2.5 game
```

It needs the inputs `MixedHostAcceptance` lists (`LAZURIA_JAVA8`, `LAZURIA_HEADLESS_LWJGL`, `LAZURIA_JARMODS`), and
for mods that reach 1.2.5-only content, the player's 1.2.5 JAR in `LAZURIA_CLIENT125`.

## Where the code is

| Part | Path |
| --- | --- |
| Adapter, name mapping, reference check, member redirects, translation | `src/mods/bridge125/java/` |
| Relocated `BaseMod`, `ModLoader`, the Forge API, the helpers and the mod starter (built against the game) | `src/mods/bridge125/game/` |
| Test mod, written in 1.2.5 names against compile-only shapes | `src/playtest/probes/fixtures/mod125/` |
| Tests (the Forge fixture is written as bytecode) | `src/test/java/lazuria/mods/bridge125/` |
| Single-player acceptance | `src/playtest/probes/accept/runner/lazuria/tests/accept/Bridge125Solo.java` |
| Host and guest acceptance | `src/playtest/probes/accept/runner/lazuria/tests/accept/Bridge125Host.java` |
