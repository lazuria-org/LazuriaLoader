package lazuria.mods.bridge125.sites;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Era125Members;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Game calls Beta's code makes where Forge 1.2.5's patched code asks a Forge hook, sent to a bridge
 * helper instead, as a {@code PATCH} registered only while 1.2.5 mods are installed. Each site names
 * the game method it patches and the call in it; the call becomes a static call of the helper with
 * the receiver first, its own arguments, then the method's arguments (by local, {@code a<n>} for an
 * object) or the block metadata the method read last ({@code meta}):
 *
 * <ul>
 *   <li>single player's mining speed and drop test ({@code SurvivalInteractionManager}) ask
 *       {@code api/era/Harvest}: Forge's harvest levels and the block's {@code blockStrength},
 *       {@code canHarvestBlock}, {@code getHardness} and the item's {@code getStrVsBlock};
 *   <li>a mined block is removed through {@code api/era/Drops.removed}, which asks the block's
 *       {@code removeBlockByPlayer};
 *   <li>a menu screen's item tooltip ({@code InventoryMenuScreen.render}) asks {@code api/era/Tooltips}
 *       for a 1.2.5 item's name and hover lines;
 *   <li>a dropped item's and a held item's sprite come from {@code api/era/Layers}, the pass's sprite
 *       while a 1.2.5 item is drawn in passes;
 *   <li>the path finder's test of a block's material asks {@code api/era/Mobs} whether a 1.2.5 block
 *       lets a mob walk through it ({@code getBlocksMovement}: an open fence gate does);
 *   <li>a dispenser takes the stack it throws through {@code api/era/ForgeEvents.dispense}, which asks
 *       the mods' ModLoader {@code dispenseEntity} first;
 *   <li>a chunk asked for a missing block entity calls the block's {@code onAdded} through
 *       {@code api/era/Blocks.chunkAdded}, which makes it through the mod block's
 *       {@code getBlockEntity(metadata)} when the block's own {@code onAdded} makes none, as Forge's chunk does;
 *   <li>a chunk tells a block it was replaced through {@code api/era/Blocks.chunkRemoved}, which then removes a 1.2.5
 *       block's block entity, as Forge's chunk does whatever the block's own {@code onRemoved} did;
 *   <li>the achievement toast and the achievements screen read an achievement's name through
 *       {@code api/era/Tooltips.achievement}, which asks a 1.2.5 achievement's own {@code getName()};
 *   <li>a crafting result slot puts a used up ingredient's container item back through
 *       {@code api/era/Menus.remainder} with the used ingredient, which asks whether the container leaves the grid;
 *   <li>fire's tick reads the block under it through {@code api/era/Blocks.fireBase}, which asks a 1.2.5 block's
 *       Forge {@code isFireSource} whether the fire burns on for ever, as on netherrack.
 * </ul>
 */
public final class CallSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String WORLD = "L" + U + "C_64041439;";
    private static final String BLOCK = "L" + U + "C_81592558;";
    private static final String PLAYER = "L" + U + "C_40996800;";
    private static final String MINER = U + "C_34267874";
    private final Mappings mappings;
    /**
     * Runtime class to its sites: {method key, call key (the call's owner, name and descriptor), helper
     * owner, helper name, helper desc, extra loads}.
     */
    private final Map<String, List<String[]>> sites = new HashMap<>();
    private final String metadata;

    public CallSites(Mappings mappings) {
        this.mappings = mappings;
        metadata = call(U + "C_64041439", "m_06541281", "(III)I");
        String survival = U + "C_54765678";
        for (String mining : new String[] {"m_60676490", "m_16761237"}) {
            site(survival, MINER, mining, "(IIII)V", U + "C_81592558", "m_04780401", "(" + PLAYER + ")F", "Harvest",
                    "mined", "(" + BLOCK + PLAYER + "III)F", "1 2 3");
        }
        site(survival, MINER, "m_30410395", "(IIII)Z", U + "C_57778754@" + U + "C_40996800", "m_32006461", "(" + BLOCK + ")Z", "Harvest",
                "canHarvest", "(" + PLAYER + BLOCK + "I)Z", "meta");
        site(MINER, MINER, "m_30410395", "(IIII)Z", U + "C_64041439", "m_41448427", "(IIII)Z", "Drops", "removed",
                "(" + WORLD + "IIII)Z", "");
        String screen = U + "C_87711245";
        String render = "m_93956703";
        site(screen, U + "C_85740840", render, "(IIF)V", U + "C_88708284", "m_27822537", "()Ljava/lang/String;",
                "Tooltips", "key", "(L" + U + "C_88708284;)Ljava/lang/String;", "");
        site(screen, U + "C_85740840", render, "(IIF)V", U + "C_16154270", "m_36441695",
                "(Ljava/lang/String;)Ljava/lang/String;", "Tooltips", "name",
                "(L" + U + "C_16154270;Ljava/lang/String;)Ljava/lang/String;", "");
        site(screen, U + "C_85740840", render, "(IIF)V", U + "C_23014920", "m_27673420", "(Ljava/lang/String;III)V",
                "Tooltips", "draw", "(L" + U + "C_23014920;Ljava/lang/String;III)V", "");
        String finder = U + "C_48441102";
        String material = U + "C_89604096";
        site(finder, finder, "m_23042962", "(L" + U + "C_42232651;IIIL" + U + "C_03498964;)I", material, "m_99009358",
                "()Z", "Mobs", "blocked", "(L" + material + ";IIII)Z", "6 7 8 9");
        String dispenser = U + "C_63102660";
        site(U + "C_75648698", U + "C_75648698", "m_94478966", "(" + WORLD + "IIILjava/util/Random;)V", dispenser,
                "m_55480268", "()L" + U + "C_88708284;", "ForgeEvents", "dispense",
                "(L" + dispenser + ";" + WORLD + "III)L" + U + "C_88708284;", "a1 2 3 4");
        String withEntity = U + "C_73452336";
        site(U + "C_14917579", U + "C_14917579", "m_88099179", "(III)L" + U + "C_40735137;", withEntity + "@" + U + "C_81592558", "m_69334720",
                "(" + WORLD + "III)V", "Blocks", "chunkAdded", "(L" + withEntity + ";" + WORLD + "III)V", "");
        for (String[] set : new String[][] {{"m_09335939", "(IIIII)Z"}, {"m_94848226", "(IIII)Z"}}) {
            site(U + "C_14917579", U + "C_14917579", set[0], set[1], U + "C_81592558", "m_13356966",
                    "(" + WORLD + "III)V", "Blocks", "chunkRemoved", "(" + BLOCK + WORLD + "III)V", "");
        }
        site(U + "C_03670941", U + "C_03670941", "m_55394588", "(" + BLOCK + "III)Z", U + "C_46108969", "m_33234383",
                "(III)I", "Blocks", "fenceNeighbor", "(L" + U + "C_46108969;III" + BLOCK + ")I", "a1");
        String fire = U + "C_32290952";
        site(fire, U + "C_81592558", "m_56075420", "(" + WORLD + "IIILjava/util/Random;)V", U + "C_64041439",
                "m_33234383", "(III)I", "Blocks", "fireBase", "(" + WORLD + "III)I", "");
        String achievement = U + "C_90931970";
        String[][] named = {{U + "C_15723796", "m_25745051", "(L" + achievement + ";)V"},
            {U + "C_15723796", "m_24905263", "(L" + achievement + ";)V"}, {U + "C_15891356", "m_91083575", "(IIF)V"}};
        for (String[] where : named) {
            String read = mappings.mapClass("intermediary", achievement) + "." + mappings.mapField("intermediary",
                    U + "C_62649600", "f_88525248", "Ljava/lang/String;") + " Ljava/lang/String;";
            sites.computeIfAbsent(mappings.mapClass("intermediary", where[0]), t -> new ArrayList<>()).add(new String[] {
                key(where[0], where[1], where[2]), read, Era125Members.HELPERS + "Tooltips", "achievement",
                mappings.mapDescriptor("intermediary", "(L" + achievement + ";)Ljava/lang/String;"), ""});
        }
        String stack = "L" + U + "C_88708284;";
        String grid = U + "C_43616774";
        site(U + "C_53724168", U + "C_12356698", "m_04379969", "(" + stack + ")V", grid, "m_33431716",
                "(I" + stack + ")V", "Menus", "remainder", "(L" + grid + ";I" + stack + "L" + U + "C_53724168;" + stack + ")V",
                "a0 a3");
        site(U + "C_84615110", U + "C_84615110", "m_23040289", "(L" + U + "C_06774341;DDDFF)V", U + "C_88708284",
                "m_98662398", "()I", "Layers", "sprite", "(" + stack + ")I", "");
        site(U + "C_35412243", U + "C_35412243", "m_36303312", "(L" + U + "C_74425583;" + stack + ")V",
                U + "C_74425583", "m_75043345", "(" + stack + ")I", "Layers", "sprite",
                "(L" + U + "C_74425583;" + stack + ")I", "");
    }

    private String key(String owner, String name, String desc) {
        return mappings.mapMethod("intermediary", owner, name, desc) + mappings.mapDescriptor("intermediary", desc);
    }

    /** {@code <owner>.<name><desc>} of a call; {@code owner@declaring} names the call's owner and the member's. */
    private String call(String owner, String name, String desc) {
        int at = owner.indexOf('@');
        String declaring = at < 0 ? owner : owner.substring(at + 1);
        return mappings.mapClass("intermediary", at < 0 ? owner : owner.substring(0, at)) + "." + key(declaring, name,
                desc);
    }

    private void site(String type, String declaring, String method, String desc, String calledOwner, String called,
            String calledDesc, String helper, String helperName, String helperDesc, String loads) {
        sites.computeIfAbsent(mappings.mapClass("intermediary", type), t -> new ArrayList<>()).add(new String[] {
            key(declaring, method, desc), call(calledOwner, called, calledDesc), Era125Members.HELPERS + helper,
            helperName, mappings.mapDescriptor("intermediary", helperDesc), loads});
    }

    /** The runtime names of the patched classes. */
    public Set<String> targets() {
        return sites.keySet();
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        List<String[]> here = sites.get(name);
        if (here == null) {
            return bytes;
        }
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                List<String[]> mine = new ArrayList<>();
                for (String[] site : here) {
                    if (site[0].equals(n + d)) {
                        mine.add(site);
                    }
                }
                return mine.isEmpty() ? next : calls(next, mine);
            }
        }, 0);
        return writer.toByteArray();
    }

    private MethodVisitor calls(MethodVisitor next, List<String[]> mine) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            private boolean readMetadata;
            private int meta = -1;

            @Override
            public void visitVarInsn(int opcode, int local) {
                if (readMetadata && opcode == Opcodes.ISTORE) {
                    meta = local;
                }
                readMetadata = false;
                super.visitVarInsn(opcode, local);
            }

            @Override
            public void visitMethodInsn(int opcode, String owner, String member, String desc, boolean itf) {
                readMetadata = (owner + "." + member + desc).equals(metadata);
                for (String[] site : mine) {
                    if ((opcode == Opcodes.INVOKEVIRTUAL || opcode == Opcodes.INVOKEINTERFACE) && site[1].equals(owner + "." + member + desc)) {
                        for (String load : site[5].split(" ")) {
                            if (load.equals("meta")) {
                                if (meta < 0) {
                                    throw new IllegalStateException("1.2.5 bridge: no metadata read before " + member);
                                }
                                super.visitVarInsn(Opcodes.ILOAD, meta);
                            } else if (load.startsWith("a")) {
                                super.visitVarInsn(Opcodes.ALOAD, Integer.parseInt(load.substring(1)));
                            } else if (!load.isEmpty()) {
                                super.visitVarInsn(Opcodes.ILOAD, Integer.parseInt(load));
                            }
                        }
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, site[2], site[3], site[4], false);
                        return;
                    }
                }
                super.visitMethodInsn(opcode, owner, member, desc, itf);
            }

            /** A site whose call key is a field ({@code owner.name desc}): its read becomes the helper's call. */
            @Override
            public void visitFieldInsn(int opcode, String owner, String name, String desc) {
                for (String[] site : mine) {
                    if (opcode == Opcodes.GETFIELD && site[1].equals(owner + "." + name + " " + desc)) {
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, site[2], site[3], site[4], false);
                        return;
                    }
                }
                super.visitFieldInsn(opcode, owner, name, desc);
            }

            @Override
            public void visitMaxs(int stackSize, int locals) {
                super.visitMaxs(stackSize + 4, locals);
            }
        };
    }
}
