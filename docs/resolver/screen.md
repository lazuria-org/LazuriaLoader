# Pictures, screens and sounds

## Textures

**With ModLoader and StationAPI installed, StationAPI's atlas owns the terrain
and item textures.** StationAPI answers `/terrain.png` and `/gui/items.png`
with its atlas and draws only the texture binders that name an atlas sprite.
A classic binder (ModLoader's `ModTextureStatic` and `ModTextureAnimation`, a
mod's own `TextureFX`) names none: it would size itself from the atlas as if it
were the terrain image, and be drawn over the atlas's corner.

Each class that extends the game's texture binder in a mod gets the name of
the atlas sprite of its index (`ClassicTextures`): the terrain's sprite, or
the items' when its image is 1. Where it measured the bound texture
(`glGetTexLevelParameteri` for the width or height), it reads 16 tiles of that
sprite's size, as it would read a texture pack's terrain. StationAPI then
draws the binder into that sprite. A binder whose index the atlas has no
sprite for is not added to the texture manager: a `textures.owner` line names
it, and it is never drawn into another sprite. A launch without ModLoader
changes no binder.

**The classic indices past the game's 256 get atlas sprites of their own
numbers.** InfSprites makes ModLoader's index tables longer than the game's 256
sprites of each image, and a classic pack's mods take indices from there (terrain to
396, items to 466: 226 binders, and the blocks and items that show them).
StationAPI numbers the sprites its mods add from 256 too, each time it builds
its atlases, so a classic index past 255 named some StationAPI mod's sprite.
With ModLoader and StationAPI installed and a table longer than 256, the
stationapi adapter listens first to StationAPI's texture registration
(`ClassicSprites`, rule `textures.classic-sprites`): each atlas, still holding
the game's 256 sprites, gets one sprite per index up to the highest ModLoader
handed out, in order, so the sprite's number is the classic index, and
StationAPI's mods' sprites come after. The places of the game's own sheets
the game leaves free (93 of the terrain's, 133 of the items') are the first
ModLoader hands out, and StationAPI names no sprite there: they get one too,
with or without InfSprites. StationAPI draws every sprite without a source at
one place, its missing texture, where the binders drew over each other and
every NetherCraft item had one icon. Its reader of the atlas's sources
(`AtlasLoader`) so gets the game's two sheets cut into their 256 places, which
keeps what a jar-mod's sheet has there, and a blank sprite per index past them
(`ClassicCells`, rule `textures.classic-cells`). Each such binder is then added and
drawn into its sprite (`textures.classic-sprites: StationAPI's terrain atlas
holds the classic indices 256 to 396`); none is left undrawn. An atlas that
already holds more than the game's sprites at that point gets none, logged.

**The game's renderers stay in place.** InfSprites draws indices past 256 by
putting a subclass of its own for each renderer (world, chunks, blocks, items,
particles, texture manager), whose methods are copies of the game's. With one
atlas they have nothing left to do, and they hide each mixin StationAPI and its
mods apply to the game's methods: items showed pieces of the atlas, and
UniTweaks' render distance never reached the world renderer, which laid the
world out again in each frame (no terrain, 4 frames a second, and a crash as
the inventory drew the player before a world was ever drawn). The subclasses
lose their copies and are not put in place (`AtlasRenderers`, rule
`textures.atlas-renderers`); the long index tables stay.

A mod made for InfSprites asks it for the image or the tessellator of an
index's sheet (Portal Gun's blocks, ziplines, items in BuildCraft's pipes).
Nobody draws those tessellators here, so portals, grids and panels were
invisible. Such a mod gets the game's tessellator and the atlas, and the loader
keeps the sheet it asked for: the coordinates it gives next name sprites of
that sheet, until the next block or the next sheet asked for.

**A binder of its own image draws there.** A binder class that replaces the
game's `bind` draws into its mod's sheet (Forestry's and Railcraft's liquids).
StationAPI's tick binds nothing, so such a binder was drawn over the atlas
sprites of the same numbers: stone, dirt, gravel and glass. It binds its sheet
first, and the atlas is bound again after it (`OwnImages`, rule
`textures.own-image`).

**A mod's own sheet keeps its coordinates.** Forge 1.0.6 and 1.2.5 give a
block or item a texture file of 16 by 16 sprites, and a mod's renderer binds
one itself. StationAPI's renderer turns each index into atlas coordinates,
whatever is bound. The loader notes each texture the game and the mods bind;
while it is not the atlas, StationAPI's handlers give the game's coordinate
back, and StationAPI's item renderers bind the item's file and draw its index
there (`OwnSheets` and `SheetSites`, rule `textures.own-sheet`).

**A classic mod's own quads on the terrain find their sprite.** RedPower's
covers and BuildCraft's entities work a quad's coordinates out of an index,
for a sheet of 16 by 16 sprites. With the atlas bound those coordinates show
other sprites, so once a classic mod's class has given the fourth vertex the
quad moves to the atlas sprite of that index (`SheetPlaces` and `SheetQuad`,
rule `textures.sheet-places`). A quad over several sprites stays, as do the
display lists a mod compiles before StationAPI has built its atlas.

StationAPI asks its resource packs first for each texture pack resource, and
refuses a path that is no resource name (Xie's `orange juice.png` has a
space) with an exception. A path StationAPI cannot name is no resource of its
packs, so with ModLoader installed it is asked as one they do not hold, and
the texture pack serves it as before (`ResourceNames`).

## Screens

Two packs' mods add buttons to one screen without knowing of each other. The
resolver leaves their layouts alone but on two screens. The first is the one that
makes a world. A classic pack's world settings move "Create New World" and "Cancel" to the
bottom edge, Hardcore puts its button where that is free on the game's layout,
and on a window of 480 pixels the second lies over the first two. The game hands
a click to each button under it, so the world started, Hardcore's action then
ran on the screen already left, where Aether's copy takes the player away, and
the game ended. Before the screen draws, a button that covers an earlier one
moves beside another one, as half a row when a whole one has no room
(`CoveredButtons`, rule `screens.new-world-buttons`).

The second is the pause menu in a world of one's own. BetaLAN halves "Options"
for its "Open to LAN", a whole row on the game's layout; a classic pack's photo mode
has "Options" on half a row already, and neither text fitted its quarter.
"Options" gets its half back and "Open to LAN" a row under the last one (rule
`screens.halved-button`).

Each tick Aether puts its own inventory, with the accessory slots, in the place
of the game's. BHCreative's creative list is part of the game's screen, so a
creative world had no list. A ModLoader mod's tick that looks for the game's
screen does not find it while the creative list is open in it (`CreativeInventory`, rule `screens.creative-inventory`). The
list's inventory tab closes the list, and Aether's inventory comes as before.

The Aether lore key gives a book only with no screen open
(`LorePatch`). ModLoader still polls bindings while a note or search
box leaves world time running. A letter typed there must stay a letter.
Other mods can still bind actions meant for their screens.

A ridden Horse Head polls the jump key itself. In a local game a
screen takes that key, so typing spaces cannot lift the mount
(`MountKeyPatch`). Check the screen even if the joined client's input patch has
already redirected the key poll (`testTypingASpaceTakesTheSamePathAsJumpReleased`).
The host keeps using the rider's keys. Its own
screen says nothing about what a guest is doing.

## Sounds

The game fetches its sounds from an index that is gone, then registers each
name. A classic pack's copy of the download thread fetches nothing and registers what
the index names; alone it finds no index and takes the files on disk. A mod of a
StationAPI pack answers for the index, so beside it the copy registered names
without files (`random.explode`), and the game's sound library never comes back
from such a file: the first explosion stopped the game. The sound manager takes
no file that is not there (`MissingSounds`, rule `resources.missing-sounds`).
