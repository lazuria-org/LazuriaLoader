package lazuria.mods.stationapi.compat.blocks;

import java.util.Arrays;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forge's interaction managers, where a block is mined, with both owners' answer. Forge asks the
 * block for its strength and harvest with the world and the block's metadata
 * ({@code Block.blockStrength(World, EntityPlayer, x, y, z)}, {@code Block.canHarvestBlock(EntityPlayer,
 * meta)}); StationAPI redirects the game's own calls ({@code Block.blockStrength(EntityPlayer)},
 * {@code EntityPlayerSP.canHarvestBlock(Block)}) to its block states and hooks its item event before
 * the first. At each Forge call the game's call is made again, for StationAPI to redirect, and the
 * answer is StationAPI's for a block a StationAPI mod defines and Forge's for every other block
 * ({@link StationBlocks}): each block is mined as the loader it was written for computes it.
 */
public final class ForgeMining {
    /** The singleplayer and multiplayer interaction managers in intermediary names. */
    public static final List<String> CLASSES = Arrays.asList("net/minecraft/unmapped/C_54765678",
            "net/minecraft/unmapped/C_45175654");
    private static final String BLOCK = "net/minecraft/unmapped/C_81592558";
    private static final String PLAYER = "Lnet/minecraft/unmapped/C_40996800;";
    private static final String CLIENT_PLAYER = "net/minecraft/unmapped/C_57778754";
    private static final String STRENGTH_FORGE = "(Lnet/minecraft/unmapped/C_64041439;" + PLAYER + "III)F";
    private static final String HARVEST_FORGE = "(" + PLAYER + "I)Z";
    private static final String DECIDES = StationBlocks.class.getName().replace('.', '/');

    private ForgeMining() {
    }

    /** Rewrites Forge's calls; returns how many it rewrote. */
    public static int patch(ClassNode node) {
        int count = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode) || !((MethodInsnNode) insn).owner.equals(BLOCK)) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) insn;
                if (call.name.equals("blockStrength") && call.desc.equals(STRENGTH_FORGE)) {
                    InsnList game = new InsnList();
                    game.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, BLOCK, "m_04780401", "(" + PLAYER + ")F", false));
                    replace(method, call, new int[] {0, 2}, null, game);
                    count++;
                } else if (call.name.equals("canHarvestBlock") && call.desc.equals(HARVEST_FORGE)) {
                    InsnList game = new InsnList();
                    game.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, CLIENT_PLAYER, "m_32006461", "(L" + BLOCK + ";)Z",
                            false));
                    replace(method, call, new int[] {1, 0}, CLIENT_PLAYER, game);
                    count++;
                }
            }
        }
        return count;
    }

    /**
     * Replaces Forge's call with: its arguments kept in new locals; the game's call on the arguments
     * {@code gameArgs} (indexes into receiver and arguments, the first cast to {@code castFirst} when it
     * is set) followed by {@code game}; then the game
     * call's answer when {@link StationBlocks#decides} the receiver block, else Forge's call.
     */
    private static void replace(MethodNode method, MethodInsnNode call, int[] gameArgs, String castFirst,
            InsnList game) {
        Type[] args = Type.getArgumentTypes(call.desc);
        Type[] all = new Type[args.length + 1];
        all[0] = Type.getObjectType(BLOCK);
        System.arraycopy(args, 0, all, 1, args.length);
        int[] slot = new int[all.length];
        int next = method.maxLocals;
        for (int i = 0; i < all.length; i++) {
            slot[i] = next;
            next += all[i].getSize();
        }
        Type answer = Type.getReturnType(call.desc);
        int kept = next;
        method.maxLocals = next + answer.getSize();
        InsnList out = new InsnList();
        for (int i = all.length - 1; i >= 0; i--) {
            out.add(new VarInsnNode(all[i].getOpcode(Opcodes.ISTORE), slot[i]));
        }
        for (int i : gameArgs) {
            out.add(new VarInsnNode(all[i].getOpcode(Opcodes.ILOAD), slot[i]));
            if (castFirst != null && i == gameArgs[0]) {
                out.add(new TypeInsnNode(Opcodes.CHECKCAST, castFirst));
            }
        }
        out.add(game);
        out.add(new VarInsnNode(answer.getOpcode(Opcodes.ISTORE), kept));
        LabelNode forge = new LabelNode();
        LabelNode end = new LabelNode();
        out.add(new VarInsnNode(Opcodes.ALOAD, slot[0]));
        out.add(new MethodInsnNode(Opcodes.INVOKESTATIC, DECIDES, "decides", "(Ljava/lang/Object;)Z", false));
        out.add(new JumpInsnNode(Opcodes.IFEQ, forge));
        out.add(new VarInsnNode(answer.getOpcode(Opcodes.ILOAD), kept));
        out.add(new JumpInsnNode(Opcodes.GOTO, end));
        out.add(forge);
        for (int i = 0; i < all.length; i++) {
            out.add(new VarInsnNode(all[i].getOpcode(Opcodes.ILOAD), slot[i]));
        }
        out.add(new MethodInsnNode(call.getOpcode(), call.owner, call.name, call.desc, call.itf));
        out.add(end);
        method.instructions.insert(call, out);
        method.instructions.remove(call);
        method.maxStack = Math.max(method.maxStack, all.length + 1);
    }
}
