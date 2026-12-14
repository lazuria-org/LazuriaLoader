package lazuli.loader.adapter.bridge125;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Game members a 1.2.5 mod reaches that Beta 1.7.3 lacks or declares differently, and what the
 * bridge does about each.
 *
 * <ul>
 *   <li>A <b>redirect</b> sends a call (or a field read or write) to a static method of the bridge's
 *       API that does what 1.2.5 or Forge 1.2.5 does there, receiver first. Keys are in the 1.2.5
 *       client's names as a mod is compiled against them: {@code <owner>.<name><descriptor>} for a
 *       method, {@code <owner>.<name> <descriptor>} for a field, with the owner the class that
 *       declares the member in 1.2.5.
 *   <li>A <b>Forge hook</b> is a method Forge 1.2.5 adds to a game class so that its patched game
 *       code calls a mod's override ({@code Block.getBlockDropped}, {@code Item.getTextureFile}).
 *       Beta's code never calls it; a mod class overriding one is refused until the bridge calls it.
 * </ul>
 */
final class Era125Members {
    /** Package of the bridge's static helpers. */
    static final String HELPERS = Api125.ROOT + "era/";

    /**
     * 1.2.5's model part ({@code ModelRenderer}), and the bridge's part that a 1.2.5 class builds and
     * extends in its place ({@link Redirects}): many boxes, any texture size, child parts.
     */
    static final String PART = "qp";
    static final String PIECE = HELPERS + "ModelPiece";

    private static final Map<String, String> REDIRECTS = new HashMap<>();

    /** Forge 1.2.5's added game methods a mod overrides for the game to call, by name and descriptor. */
    private static final Set<String> FORGE_HOOKS = new HashSet<>();

    static {
        // Tesselator.end(): 1.2.5 returns the int count of buffer bytes drawn, Beta returns nothing
        REDIRECTS.put("adz.a()I", "Tesselators.end");
        // Forge's EntityPlayer.openGui: the mod's IGuiHandler builds the screen and the client shows it
        REDIRECTS.put("yw.openGui(LBaseMod;ILxd;III)V", "Guis.openGui");
        // Container.mergeItemStack, and IInventory.openChest/closeChest Beta's interface lacks
        REDIRECTS.put("dd.a(Laan;IIZ)Z", "Menus.moveItem");
        REDIRECTS.put("io.e()V", "Inventories.onOpen");
        REDIRECTS.put("io.f()V", "Inventories.onClose");
        // the item stack tag (the loader adds the field to Beta's ItemStack: StackTags) and NBT copies
        REDIRECTS.put("aan.n()Z", "ItemStacks.hasNbt");
        REDIRECTS.put("aan.o()Lady;", "ItemStacks.getNbt");
        REDIRECTS.put("aan.d(Lady;)V", "ItemStacks.setNbt");
        REDIRECTS.put("aan.a(Lady;)Laan;", "ItemStacks.fromNbt");
        REDIRECTS.put("aan.d Lady;", "ItemStacks.nbt");
        REDIRECTS.put("gh.b()Lgh;", "Nbts.copy");
        REDIRECTS.put("at.a(Lady;)[B", "Nbts.compress");
        REDIRECTS.put("at.a([B)Lady;", "Nbts.decompress");
        // Forge's texture files: a block's or item's own, which Beta's renderers bind (TextureSites)
        REDIRECTS.put("pb.getTextureFile()Ljava/lang/String;", "Textures.block");
        REDIRECTS.put("yr.getTextureFile()Ljava/lang/String;", "Textures.item");
        REDIRECTS.put("pb.setTextureFile(Ljava/lang/String;)V", "Textures.setBlock");
        REDIRECTS.put("yr.setTextureFile(Ljava/lang/String;)V", "Textures.setItem");
        // Forge's creative inventory lists: Beta has no creative inventory, so an override is never
        // missed; a mod's own call gets Forge's defaults
        REDIRECTS.put("pb.addCreativeItems(Ljava/util/ArrayList;)V", "Creative.block");
        REDIRECTS.put("yr.addCreativeItems(Ljava/util/ArrayList;)V", "Creative.item");
        // Forge's solid sides and block entities by metadata: the mod block's override, else Forge's default
        REDIRECTS.put("xd.isBlockSolidOnSide(IIII)Z", "Blocks.solidOnSide");
        REDIRECTS.put("pb.isBlockSolidOnSide(Lxd;IIII)Z", "Blocks.solidOnSide");
        REDIRECTS.put("pb.getTileEntity(I)Lkw;", "Blocks.tileEntity");
        REDIRECTS.put("agy.getBlockEntity(I)Lkw;", "Blocks.blockEntity");
        REDIRECTS.put("yr.onItemUseFirst(Laan;Lyw;Lxd;IIII)Z", "Items.useFirst");
        // 1.2.5 members whose meaning Beta has under another shape
        REDIRECTS.put("aan.a(ILacq;)V", "ItemStacks.takeDamageAndBreak");
        REDIRECTS.put("ali.i(III)Z", "Blocks.isAir");
        REDIRECTS.put("pb.a(Lxd;IIIII)V", "Blocks.dropItems");
        REDIRECTS.put("pb.a(Lxd;IIIIFI)V", "Blocks.dropItems");
        REDIRECTS.put("yw.e(III)Z", "Players.canUseItemOn");
        // 1.2.5 block entity state Beta does not keep: its block cache, a chest's neighbours and viewers
        REDIRECTS.put("kw.b()V", "BlockEntities.forgetBlock");
        REDIRECTS.put("hb.g()V", "BlockEntities.findNeighbours");
        REDIRECTS.put("hb.h I", "BlockEntities.viewers");
        // 1.2.5 model part members, on the bridge's part (PIECE) a 1.2.5 class builds
        REDIRECTS.put("qp.b(II)Lqp;", "Pieces.setTextureSize");
        REDIRECTS.put("qp.a(II)Lqp;", "Pieces.setTextureOffset");
        REDIRECTS.put("qp.a(FFFIII)Lqp;", "Pieces.addBox");
        REDIRECTS.put("qp.a(Lqp;)V", "Pieces.addChild");
        // Forge's harvest levels, mining speed and drops (api/era/Harvest, Drops), which the patched
        // mining also asks (CallSites)
        REDIRECTS.put("pb.getHardness(I)F", "Harvest.hardness");
        REDIRECTS.put("pb.blockStrength(Lyw;I)F", "Harvest.blockStrength");
        REDIRECTS.put("pb.blockStrength(Lxd;Lyw;III)F", "Harvest.blockStrength");
        REDIRECTS.put("pb.canHarvestBlock(Lyw;I)Z", "Harvest.canHarvest");
        REDIRECTS.put("yr.getStrVsBlock(Laan;Lpb;I)F", "Harvest.itemSpeed");
        REDIRECTS.put("yw.getCurrentPlayerStrVsBlock(Lpb;I)F", "Harvest.playerSpeed");
        REDIRECTS.put("pb.getBlockDropped(Lxd;IIIII)Ljava/util/ArrayList;", "Drops.dropped");
        REDIRECTS.put("pb.quantityDropped(IILjava/util/Random;)I", "Drops.quantity");
        REDIRECTS.put("pb.removeBlockByPlayer(Lxd;Lyw;III)Z", "Drops.removeByPlayer");
        // 1.2.5's item display name and tooltip lines, which Beta's menu screens ask (CallSites)
        REDIRECTS.put("yr.d(Laan;)Ljava/lang/String;", "Tooltips.displayName");
        REDIRECTS.put("yr.a(Laan;Ljava/util/List;)V", "Tooltips.hoverText");
        // items drawn in passes, which Beta's item drawing asks (ItemModelSites, api/era/Layers)
        REDIRECTS.put("yr.c()Z", "Layers.layered");
        REDIRECTS.put("yr.getRenderPasses(I)I", "Layers.passes");
        REDIRECTS.put("yr.getIconIndex(Laan;ILyw;Laan;I)I", "Layers.icon");
        // 1.2.5 members BuildCraft's core reaches: a compound's element, the game mode, the crafted
        // stack's callback, text and lighting of screens, a menu item's depth, a slot taken quietly
        REDIRECTS.put("ady.b(Ljava/lang/String;)Lgh;", "Nbts.get");
        REDIRECTS.put("wq.q()I", "Players.gameMode");
        REDIRECTS.put("aan.a(Lxd;Lyw;I)V", "ItemStacks.onResult");
        REDIRECTS.put("nl.a(Ljava/lang/String;III)I", "Screens.drawWithShadow");
        REDIRECTS.put("tf.c()V", "Screens.turnOnGui");
        REDIRECTS.put("tw.b F", "Screens.zOffset");
        REDIRECTS.put("io.b(I)Laan;", "Inventories.takeQuietly");
        // a world's save storage, a block item's block, Forge's sub-hit of a hit result
        REDIRECTS.put("xd.A()Lakp;", "Worlds.storage");
        REDIRECTS.put("vd.d()I", "Worlds.block");
        REDIRECTS.put("pl.subHit I", "Worlds.subHit");
        // NetHandler.handleCustomPayload, which a translated custom payload packet calls on receipt
        REDIRECTS.put("oe.a(Lee;)V", "Packets.customPayload");
        // NetClientHandler.addToSendQueue: a custom payload rides the Lazuli host's side channel (api/Channels)
        REDIRECTS.put("adl.c(Labs;)V", "Packets.send");
        // Packet.addIdClassMapping: a packet number a classic mod holds stays its (api/era/Packets)
        REDIRECTS.put("abs.a(IZZLjava/lang/Class;)V", "Packets.register");
        // Minecraft.getMinecraftDir: a class moved under era125/ keeps its files apart (api/era/Worlds)
        REDIRECTS.put("net/minecraft/client/Minecraft.b()Ljava/io/File;", "Worlds.runDirectory");
        VanillaMembers.into(REDIRECTS);
        CartMembers.into(REDIRECTS);
        String[] hooks = {
            // Block
            "beginLeavesDecay(Lxd;III)V", "blockStrength(Lxd;Lyw;III)F",
            "blockStrength(Lyw;I)F", "canBeReplacedByLeaves(Lxd;III)Z", "canCreatureSpawn(Lacf;Lxd;III)Z",
            "canHarvestBlock(Lyw;I)Z", "canSilkHarvest(Lxd;Lyw;IIII)Z", "canSustainLeaves(Lxd;III)Z",
            "getBedDirection(Lali;III)I", "getBedSpawnPosition(Lxd;IIILyw;)Luh;",
            "getBlockDropped(Lxd;IIIII)Ljava/util/ArrayList;", "getFireSpreadSpeed(Lxd;IIIII)I",
            "getFlammability(Lali;IIIII)I", "getHardness(I)F", "getLightValue(Lali;III)I",
            "getTileEntity(I)Lkw;", "hasTileEntity(I)Z",
            "isAirBlock(Lxd;III)Z", "isBed(Lxd;IIILacq;)Z", "isBedFoot(Lali;III)Z", "isBlockBurning(Lxd;III)Z",
            "isBlockNormalCube(Lxd;III)Z", "isBlockReplaceable(Lxd;III)Z", "isBlockSolidOnSide(Lxd;IIII)Z",
            "isFireSource(Lxd;IIIII)Z", "isFlammable(Lali;IIIII)Z", "isGenMineableReplaceable(Lxd;III)Z",
            "isLadder(Lxd;III)Z", "isLeaves(Lxd;III)Z", "isWood(Lxd;III)Z", "quantityDropped(IILjava/util/Random;)I",
            "removeBlockByPlayer(Lxd;Lyw;III)Z", "setBedOccupied(Lxd;IIILyw;Z)V", "getBlockEntity(I)Lkw;",
            "isShearable(Laan;Lxd;III)Z", "onSheared(Laan;Lxd;IIII)Ljava/util/ArrayList;",
            "canBlockCatchFire(Lali;IIII)Z", "getChanceToEncourageFire(Lxd;IIIII)I",
            // Item (not isRepairable(): 1.2.5 asks it only to repair in the crafting grid, which Beta lacks)
            "getIconIndex(Laan;ILyw;Laan;I)I", "getRenderPasses(I)I", "getStrVsBlock(Laan;Lpb;I)F",
            "onBlockStartBreak(Laan;IIILyw;)Z", "onDroppedByPlayer(Laan;Lyw;)Z",
            "onItemUseFirst(Laan;Lyw;Lxd;IIII)Z", "onLeftClickEntity(Laan;Lyw;Lnn;)Z",
            "onUsingItemTick(Laan;Lyw;I)V", "canEnchantItem(Laan;)Z",
            // Entity, TileEntity, WorldProvider
            "shouldRiderSit()Z", "canUpdate()Z", "onChunkUnload()V", "onDataPacket(Llg;Lait;)V",
            "getDepartMessage()Ljava/lang/String;", "getMovementFactor()D", "getSaveFolder()Ljava/lang/String;",
            "getWelcomeMessage()Ljava/lang/String;",
            // rails and minecarts
            "canMakeSlopes(Lxd;III)Z", "getBasicRailMetadata(Lali;Lama;III)I", "getRailMaxSpeed(Lxd;Lama;III)F",
            "hasPowerBit(Lxd;III)Z", "isFlexibleRail(Lxd;III)Z", "onMinecartPass(Lxd;Lama;III)V",
            "canBeRidden()Z", "canUseRail()Z", "dropCartAsItem()V", "getCartItem()Laan;", "getItemsDropped()Ljava/util/List;",
            "getMinecartType()I", "isPoweredCart()Z", "isStorageCart()Z", "moveMinecartOnRail(III)V",
            "updateFuel()V"};
        FORGE_HOOKS.addAll(Arrays.asList(hooks));
    }

    private Era125Members() {
    }

    /** The redirect keys, for the report and the tests. */
    static Set<String> redirects() {
        return Collections.unmodifiableSet(REDIRECTS.keySet());
    }

    /**
     * The helper {@code {owner, name, declaring class}} a member reference (1.2.5 names) goes to,
     * found through the owner's parents, or {@code null} when the bridge has none. A {@code super}
     * call goes to the helper's {@code <name>Super}, which skips the receiver's own override.
     */
    static String[] redirect(Era125Names names, int opcode, String owner, String name, String desc) {
        boolean method = opcode >= org.objectweb.asm.Opcodes.INVOKEVIRTUAL;
        String found = declaringKey(names, owner, method ? name + desc : name + " " + desc, 0);
        if (found == null) {
            return null;
        }
        if (opcode == org.objectweb.asm.Opcodes.INVOKESPECIAL && found.equals(MODEL_RENDER)
                && throughGame(names, owner, "ho", 0)) {
            return null; // the super call would skip a Beta model's own drawing
        }
        String helper = REDIRECTS.get(found);
        int dot = helper.indexOf('.');
        String suffix = opcode == org.objectweb.asm.Opcodes.INVOKESPECIAL ? "Super" : "";
        return new String[] {HELPERS + helper.substring(0, dot), helper.substring(dot + 1) + suffix,
            found.substring(0, found.indexOf('.'))};
    }

    /**
     * 1.2.5's {@code ModelBase.render(entity, ...)}: its {@code super} helper draws nothing, as
     * {@code ModelBase}'s; a {@code super} call through a Beta model ({@code ModelBiped}) is refused.
     */
    private static final String MODEL_RENDER = "ho.a(Lnn;FFFFFF)V";

    /** Whether a game class stands between a mod class and {@code declaring}. */
    private static boolean throughGame(Era125Names names, String type, String declaring, int depth) {
        if (type.equals(declaring) || depth > 64) {
            return false;
        }
        if (!names.inArchive(type)) {
            return true;
        }
        for (String parent : names.parents(type)) {
            if (descends(names, parent, declaring, 0) && throughGame(names, parent, declaring, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    private static String declaringKey(Era125Names names, String owner, String member, int depth) {
        if (owner == null || depth > 64) {
            return null;
        }
        if (REDIRECTS.containsKey(owner + "." + member)) {
            return owner + "." + member;
        }
        if (names.inArchive(owner) && declares(names.archiveBytes(owner), member)) {
            return null; // the mod's own member, which hides the game's
        }
        for (String parent : names.parents(owner)) {
            String found = declaringKey(names, parent, member, depth + 1);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static boolean declares(byte[] bytes, String member) {
        boolean[] found = new boolean[1];
        new org.objectweb.asm.ClassReader(bytes).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
            @Override
            public org.objectweb.asm.MethodVisitor visitMethod(int a, String n, String d, String s, String[] e) {
                found[0] |= member.equals(n + d);
                return null;
            }

            @Override
            public org.objectweb.asm.FieldVisitor visitField(int a, String n, String d, String s, Object v) {
                found[0] |= member.equals(n + " " + d);
                return null;
            }
        }, org.objectweb.asm.ClassReader.SKIP_CODE);
        return found[0];
    }

    /**
     * {@link #helperDesc(String, String, int)} with each argument and the result of a class translated
     * from the 1.2.5 JAR taken as its nearest Beta parent ({@code CustomPayloadPacket} as {@code Packet}):
     * the bridge's helpers are built against Beta, where the translated class has no name. The call
     * site casts such a result back ({@link Redirects}).
     */
    static String helperDesc(Era125Names names, String declaring, String desc, int opcode) {
        org.objectweb.asm.Type type = org.objectweb.asm.Type.getMethodType(helperDesc(declaring, desc, opcode));
        org.objectweb.asm.Type[] args = type.getArgumentTypes();
        for (int i = 0; i < args.length; i++) {
            args[i] = lifted(names, args[i]);
        }
        return org.objectweb.asm.Type.getMethodDescriptor(lifted(names, type.getReturnType()), args);
    }

    /** A translated class as its nearest Beta parent; any other type as it is. */
    static org.objectweb.asm.Type lifted(Era125Names names, org.objectweb.asm.Type type) {
        String name = type.getSort() == org.objectweb.asm.Type.OBJECT ? type.getInternalName() : null;
        for (int depth = 0; name != null && names.isTranslated(name) && depth < 64; depth++) {
            name = new org.objectweb.asm.ClassReader(names.archiveBytes(name)).getSuperName();
            type = org.objectweb.asm.Type.getObjectType(name);
        }
        return type;
    }

    /**
     * The helper's descriptor in 1.2.5 names: the receiver ({@code declaring}) first for an instance
     * member; a field read returns the field, a write takes it.
     */
    static String helperDesc(String declaring, String desc, int opcode) {
        String receiver = "L" + declaring + ";";
        switch (opcode) {
            case org.objectweb.asm.Opcodes.INVOKESTATIC:
                return desc;
            case org.objectweb.asm.Opcodes.GETFIELD:
                return "(" + receiver + ")" + desc;
            case org.objectweb.asm.Opcodes.PUTFIELD:
                return "(" + receiver + desc + ")V";
            case org.objectweb.asm.Opcodes.GETSTATIC:
                return "()" + desc;
            case org.objectweb.asm.Opcodes.PUTSTATIC:
                return "(" + desc + ")V";
            default:
                return "(" + receiver + desc.substring(1);
        }
    }

    /** Whether a method a mod class declares overrides a Forge 1.2.5 hook (1.2.5 names). */
    static boolean forgeHook(String name, String desc) {
        return FORGE_HOOKS.contains(name + desc);
    }

    /** 1.2.5's {@code EntityLiving}. */
    static final String MOB = "acq";

    /** 1.2.5's TileEntity and its tick method, {@code updateEntity()}. */
    static final String TILE_ENTITY = "kw";
    static final String TICK = "n_";

    /**
     * Whether a mod class's TileEntity override of Forge's {@code canUpdate()} is bridged: Forge never
     * ticks a TileEntity that answers false, and the bridge's tick guard ({@link Redirects}) skips its
     * {@code updateEntity()} the same way.
     */
    static boolean tickGuarded(Era125Names names, String type, String name, String desc) {
        return name.equals("canUpdate") && desc.equals("()Z") && descends(names, type, TILE_ENTITY, 0);
    }

    /** Whether a mod class answers {@code canUpdate()} itself or through a parent of the 1.2.5 archives. */
    static boolean answersCanUpdate(Era125Names names, String type, int depth) {
        if (type == null || depth > 64 || !names.inArchive(type) || names.isTranslated(type)) {
            return false;
        }
        if (declares(names.archiveBytes(type), "canUpdate()Z")) {
            return true;
        }
        for (String parent : names.parents(type)) {
            if (answersCanUpdate(names, parent, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    static boolean descends(Era125Names names, String type, String ancestor, int depth) {
        if (type.equals(ancestor)) {
            return true;
        }
        for (String parent : depth > 64 ? java.util.Collections.<String>emptyList() : names.parents(type)) {
            if (descends(names, parent, ancestor, depth + 1)) {
                return true;
            }
        }
        return false;
    }
}
