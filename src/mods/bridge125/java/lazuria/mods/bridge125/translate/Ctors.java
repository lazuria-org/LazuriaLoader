package lazuria.mods.bridge125.translate;

import java.util.HashMap;
import java.util.Map;
import lazuria.mods.bridge125.sites.PlacementSites;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 1.2.5 constructors of a game class both versions share whose Beta form takes other arguments. The
 * call builds the Beta object with Beta's constructor: before it, a bridge helper takes the argument
 * Beta has no place for and checks that leaving it out keeps 1.2.5's meaning, or stops the game
 * naming it. Keys are in the 1.2.5 client's names, as {@link Era125Members}.
 *
 * <ul>
 *   <li>{@code ItemFood(id, heal, saturation, wolfFood)}: Beta's {@code (id, heal, wolfFood)}, as its own
 *       {@code (id, heal, wolfFood)}; Beta has no hunger, so no saturation ({@code Items.saturation}), and its
 *       food stacks alone, where 1.2.5's stacks as any item ({@code Items.stacked});
 *   <li>{@code ItemSeeds(id, crop, soil)}: Beta's {@code (id, crop)}, whose seeds go on farmland only;
 *       seeds for another soil are kept with their crop and soil ({@code Items.seedSoil}, {@code seeded}),
 *       which Beta's seeds then plant on ({@code PlacementSites});
 *   <li>{@code ItemArmor(id, material, sprite, slot)}: Beta's {@code (id, material, sprite, slot)}, whose
 *       material is a number ({@code Items.armorMaterial}); a mod material's armor then takes the material's
 *       durability and protection ({@code ArmorTiers.built});
 *   <li>{@code TexturedQuad(corners, u1, v1, u2, v2, width, height)}: Beta's {@code Polygon(corners, u1, v1, u2,
 *       v2)}, whose corners take a 64x32 texture, then scaled to the texture size ({@code Pieces.quadSize},
 *       {@code quadMade});
 *   <li>{@code ItemTree(id, block)}: Beta's {@code LogItem(id)}, which places the block of its id with the
 *       stack's metadata and draws Beta's log sprite for it ({@code Items.treeBlock});
 *   <li>{@code BiomeGenBase(id)}: Beta's {@code ()}, then the number is kept for the built biome
 *       ({@code Biomes.taking}, {@code numbered});
 *   <li>{@code BlockFence(id, sprite, material)} (the nether brick fence): Beta's {@code (id, sprite)}, a wooden
 *       fence, then the material is set on the built fence ({@code Materials.taking}, {@code fenced});
 *   <li>{@code GuiTextField(font, x, y, width, height)}: Beta's {@code (screen, font, x, y, width, height, text)}
 *       with no screen and no text; the arguments wait in {@code Screens.fieldTaking} while the two are added;
 *   <li>a tree feature's {@code (updates)} (birch, spruce, oak, large oak): Beta's {@code ()}, whose trees are
 *       placed without telling the neighbours, as Beta's saplings grow them ({@code Worlds.treeUpdates});
 *   <li>{@code ChunkPosition(vec)}: Beta's {@code (x, y, z)}, each the vector's coordinate rounded
 *       down, as 1.2.5 rounds it ({@code Worlds.floorX}, {@code floorY}, {@code floorZ});
 *   <li>{@code GuiContainer(menu)}: Beta's {@code (menu)}, with an empty stand-in menu for a null one
 *       ({@code Guis.standIn}), which a screen that sets its menu after its super constructor passes;
 *   <li>{@code EntityArrow(world, shooter, target, speed, spread)} (a skeleton's shot, 1.2.5's
 *       {@code EntityAIArrowAttack}): Beta's {@code (world, shooter)}, then the built arrow is placed and aimed at the
 *       target as 1.2.5 aims it ({@code Arrows.aimTaking}, {@code aimed});
 *   <li>an NBT element's {@code (name, value)} and {@code (name)}: Beta's {@code (value)} and
 *       {@code ()}, then the name is set on the built element ({@code Nbts.name}, {@code named}),
 *       as Beta's {@code NbtString(value)} would otherwise take a 1.2.5 name for its value.
 * </ul>
 */
public final class Ctors {
    /** 1.2.5 owner and descriptor to {Beta descriptor, helper, how the argument is reached}. */
    private static final Map<String, String[]> SHAPES = new HashMap<>();

    static {
        SHAPES.put("amm(IIFZ)V", new String[] {"(IIZ)V", "Items.saturation(F)V", "under"});
        SHAPES.put("amm(IIZ)V", new String[] {"(IIZ)V", "Items.wolfFood(Z)Z", "top"});
        SHAPES.put("mt(III)V", new String[] {"(II)V", "Items.seedSoil(II)V", "seeds"});
        SHAPES.put("qo(Lbo;)V", new String[] {"(III)V", "Worlds.floorX(Lbo;)I", "vector"});
        SHAPES.put("abn(I)V", new String[] {"()V", "Biomes.taking(I)V", "top"});
        SHAPES.put("on([Lzw;IIIIFF)V", new String[] {"([Lzw;IIII)V", "Pieces.quadSize(FF)V", "top"});
        SHAPES.put("aba(ILpb;)V", new String[] {"(I)V", "Items.treeBlock(Lpb;)V", "top"});
        SHAPES.put("ql(ILcg;II)V", new String[] {"(IIII)V", "Items.armorMaterial(Ljava/lang/Object;)I", "third"});
        SHAPES.put("abg(IILacn;)V", new String[] {"(II)V", "Materials.taking(Lacn;)V", "top"});
        SHAPES.put("qk(IILacn;)V", new String[] {"(II)V", "Materials.taking(Lacn;)V", "top"});
        SHAPES.put("gb(Ldd;)V", new String[] {"(Ldd;)V", "Guis.standIn(Ldd;)Ldd;", "top"});
        SHAPES.put("nm(Lxd;Lacq;Lacq;FF)V", new String[] {"(Lxd;Lacq;)V", "Arrows.aimTaking(Lacq;FF)V", "top"});
        SHAPES.put("agu(Lnl;IIII)V", new String[] {"(Lvp;Lnl;IIIILjava/lang/String;)V",
            "Screens.fieldTaking(Lnl;IIII)V", "field"});
        for (String tree : new String[] {"i", "rb", "sb", "zz", "li"}) { // birch, spruce, oak, large oak, any feature
            SHAPES.put(tree + "(Z)V", new String[] {"()V", "Worlds.treeUpdates(Z)V", "top"});
        }
        String[][] named = {{"ahl", "D", "wide"}, {"adb", "J", "wide"}, {"m", "F", "under"}, {"afn", "I", "under"},
            {"mf", "B", "under"}, {"ow", "S", "under"}, {"zl", "[B", "under"}, {"ald", "Ljava/lang/String;", "under"}};
        for (String[] row : named) {
            SHAPES.put(row[0] + "(Ljava/lang/String;" + row[1] + ")V",
                    new String[] {"(" + row[1] + ")V", "Nbts.name(Ljava/lang/String;)V", row[2]});
        }
        for (String owner : new String[] {"ahl", "adb", "m", "afn", "mf", "ow", "zl", "ald", "ady", "no"}) {
            SHAPES.put(owner + "(Ljava/lang/String;)V", new String[] {"()V", "Nbts.name(Ljava/lang/String;)V", "top"});
        }
    }

    private Ctors() {
    }

    /** Whether the bridge builds this 1.2.5 constructor call with Beta's constructor. */
    static boolean shaped(String owner, String desc) {
        return SHAPES.containsKey(owner + desc);
    }

    /**
     * Writes the helper call that takes the argument Beta lacks, right before the constructor call,
     * and answers Beta's descriptor for it. The argument is on top of the stack, or just under the
     * top ({@code under}, both one slot wide, or {@code wide}, under a two-slot value); a
     * {@code vector} on top becomes its three coordinates.
     */
    static String emit(MethodVisitor out, String owner, String desc) {
        String kind = SHAPES.get(owner + desc)[2];
        String[] helper = helper(owner, desc);
        if (kind.equals("vector")) {
            String axis = helper[1].substring(0, helper[1].length() - 1);
            out.visitInsn(Opcodes.DUP);
            out.visitMethodInsn(Opcodes.INVOKESTATIC, helper[0], axis + "X", helper[2], false);
            out.visitInsn(Opcodes.SWAP);
            out.visitInsn(Opcodes.DUP);
            out.visitMethodInsn(Opcodes.INVOKESTATIC, helper[0], axis + "Y", helper[2], false);
            out.visitInsn(Opcodes.SWAP);
            out.visitMethodInsn(Opcodes.INVOKESTATIC, helper[0], axis + "Z", helper[2], false);
            return helper[3];
        }
        if (kind.equals("field")) { // font, x, y, width, height: Beta's takes a screen first and the text last
            out.visitMethodInsn(Opcodes.INVOKESTATIC, helper[0], helper[1], helper[2], false);
            out.visitInsn(Opcodes.ACONST_NULL);
            out.visitMethodInsn(Opcodes.INVOKESTATIC, helper[0], "fieldFont", "()Lnl;", false);
            for (int i = 0; i < 4; i++) {
                out.visitIntInsn(Opcodes.BIPUSH, i);
                out.visitMethodInsn(Opcodes.INVOKESTATIC, helper[0], "fieldPlace", "(I)I", false);
            }
            out.visitLdcInsn("");
            return helper[3];
        }
        if (kind.equals("third")) { // id, material, sprite, slot: the material, third from the top, becomes a number
            out.visitInsn(Opcodes.DUP2_X1);
            out.visitInsn(Opcodes.POP2);
            out.visitMethodInsn(Opcodes.INVOKESTATIC, helper[0], helper[1], helper[2], false);
            out.visitInsn(Opcodes.DUP_X2);
            out.visitInsn(Opcodes.POP);
            return helper[3];
        }
        if (kind.equals("seeds")) { // id, crop, soil: the helper keeps crop and soil, Beta takes id and crop
            out.visitInsn(Opcodes.DUP2);
            out.visitMethodInsn(Opcodes.INVOKESTATIC, helper[0], helper[1], helper[2], false);
            out.visitInsn(Opcodes.POP);
            return helper[3];
        }
        if (kind.equals("under")) {
            out.visitInsn(Opcodes.SWAP);
        } else if (kind.equals("wide")) {
            out.visitInsn(Opcodes.DUP2_X1);
            out.visitInsn(Opcodes.POP2);
        }
        out.visitMethodInsn(Opcodes.INVOKESTATIC, helper[0], helper[1], helper[2], false);
        return helper[3];
    }

    /**
     * After the Beta constructor, gives the built object to the helper that took what Beta has no place for:
     * a named NBT element its name, seeds their soil, a biome its number, a food its stack size. The object is the copy {@code new}
     * left ({@code made}), else the {@code this} a constructor's {@code super(...)} call built.
     */
    static void after(MethodVisitor out, String owner, String desc, boolean made) {
        String[] shape = SHAPES.get(owner + desc);
        String[] to = shape[1].startsWith("Nbts.name(") ? new String[] {"Nbts", "named", "(Lgh;)V"}
                : shape[2].equals("seeds") ? new String[] {"Items", "seeded", "(Ljava/lang/Object;)V"}
                : owner.equals("amm") ? new String[] {"Items", "stacked", "(Ljava/lang/Object;)V"}
                : shape[1].startsWith("Biomes.") ? new String[] {"Biomes", "numbered", "(Ljava/lang/Object;)V"}
                : shape[1].startsWith("Materials.") ? new String[] {"Materials", "fenced", "(Ljava/lang/Object;)V"}
                : shape[1].startsWith("Pieces.quad") ? new String[] {"Pieces", "quadMade", "(Ljava/lang/Object;)V"}
                : shape[1].startsWith("Items.armorMaterial") ? new String[] {"ArmorTiers", "built", "(Ljava/lang/Object;)V"}
                : shape[1].startsWith("Arrows.aim") ? new String[] {"Arrows", "aimed", "(Ljava/lang/Object;)V"}
                : null;
        if (to != null) {
            if (made) {
                out.visitInsn(Opcodes.DUP);
            } else {
                out.visitVarInsn(Opcodes.ALOAD, 0);
            }
            out.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + to[0], to[1], to[2], false);
        }
    }

    /** The helper class and method a shaped constructor calls, for the reference check. */
    static String[] helper(String owner, String desc) {
        String[] shape = SHAPES.get(owner + desc);
        int paren = shape[1].indexOf('(');
        int dot = shape[1].indexOf('.');
        return new String[] {Era125Members.HELPERS + shape[1].substring(0, dot), shape[1].substring(dot + 1, paren),
            shape[1].substring(paren), shape[0]};
    }
}
