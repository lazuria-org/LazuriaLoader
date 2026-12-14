package lazuli.loader.host.ornithe;

import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.game.minecraft.Hooks;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Fabric's start of its mods, for a game class a jar-mod replaced. Fabric writes the start into the game's
 * constructor before Mixin ({@code Hooks.startClient}); the jar-mod's copy (MangoPack's {@code Minecraft})
 * replaces the class after that, so Fabric's mods never start and its game instance stays unset. When several
 * ecosystems share the game (the resolver's id record is on), the copy's constructor ends with the same start
 * ({@link #start}), on a host, a guest and a player's client alike. A single-ecosystem launch is unchanged.
 */
public final class FabricStart {
    private static final String RECORD = "lazuli.loader.resolve.ids";
    private static final String SELF = FabricStart.class.getName().replace('.', '/');

    private FabricStart() {
    }

    /** Starts Fabric's client mods for the game, unless Fabric has its game already. */
    public static void start(Object game) {
        FabricLoaderImpl fabric = FabricLoaderImpl.INSTANCE;
        if (fabric.getGameInstance() == null) {
            Hooks.startClient(fabric.getGameDir().toFile(), game);
        }
    }

    /**
     * The replaced class with the start at each constructor's end when Fabric wrote its start into the game's
     * class of that name; the bytes as they were otherwise.
     */
    static byte[] patch(String internalName, byte[] bytes) {
        if (System.getProperty(RECORD) == null || !startsFabric(FabricLoaderImpl.INSTANCE.getGameProvider()
                .getEntrypointTransformer().transform(internalName.replace('/', '.')))) {
            return bytes;
        }
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (!method.name.equals("<init>")) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.RETURN) {
                    InsnList call = new InsnList();
                    call.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "start", "(Ljava/lang/Object;)V", false));
                    method.instructions.insertBefore(insn, call);
                }
            }
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** Whether Fabric's patched game class calls its client start (its branding patch changes other classes). */
    private static boolean startsFabric(byte[] patched) {
        if (patched == null) {
            return false;
        }
        ClassNode node = new ClassNode();
        new ClassReader(patched).accept(node, ClassReader.SKIP_FRAMES);
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("startClient")
                        && ((MethodInsnNode) insn).owner.endsWith("/Hooks")) {
                    return true;
                }
            }
        }
        return false;
    }
}
