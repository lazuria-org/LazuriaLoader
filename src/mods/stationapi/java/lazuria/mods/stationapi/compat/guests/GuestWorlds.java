package lazuria.mods.stationapi.compat.guests;

import java.lang.ref.WeakReference;
import java.util.Map;
import lazuria.api.EventBus;
import lazuria.mods.stationapi.compat.shape.ClassShape;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A guest's world is StationAPI's, as on StationAPI's own server (docs/resolver/worlds.md, "Guest worlds").
 * StationAPI takes a server that does not greet it for one without it and gives such a world the game's chunks, which
 * hold no block state and pass none of the mixins StationAPI's mods put on its own chunk. Once the guest took the
 * host's StationAPI numbering ({@link StationSync}), the host's worlds get StationAPI's chunks, filled from the host's
 * packets ({@link GuestChunks}), and a broken block's event is read with StationAPI's id and metadata widths, in
 * which this process and the host write it. The mods of the server at the other end, which StationAPI knows from a
 * server's greeting alone, read as none for such a host instead of not at all (rule {@code packets.host-mods}).
 */
public final class GuestWorlds {
    public static final String WORLD = "net/minecraft/unmapped/C_34399650";
    public static final String RENDERER = "net/minecraft/unmapped/C_24384787";
    public static final String CHUNK = "net/minecraft/unmapped/C_14917579";
    public static final String FLATTENED = "net/modificationstation/stationapi/impl/world/chunk/FlattenedChunk";
    /** The game's packet handler, on which StationAPI keeps the mods of the other end. */
    public static final String PACKETS = "net/minecraft/unmapped/C_10918870";
    private static final String HANDLER = "net/minecraft/unmapped/C_88014908";
    private static final String HANDLER_FIELD = "f_58713388";
    private static final String UNPACK = "m_75107034";
    private static final String SET = "m_09335939";
    private static final String SET_PLAIN = "m_94848226";
    private static final String MODDED = "isModded";
    private static final String SELF = GuestWorlds.class.getName().replace('.', '/');
    /** The loader's events, set as the adapter starts. */
    static EventBus events;
    /** The connection to a host whose StationAPI numbering this client took. */
    private static volatile WeakReference<Object> joined = new WeakReference<>(null);

    private GuestWorlds() {
    }

    /** This client took the StationAPI numbering of the host at the other end of {@code handler}. */
    public static void joined(Object handler) {
        joined = new WeakReference<>(handler);
    }

    /** StationAPI's "is the server StationAPI's", or whether {@code handler} leads to a joined host. */
    public static boolean modded(boolean own, Object handler) {
        return own || handler != null && joined.get() == handler;
    }

    /**
     * The mods of the server behind {@code handler}. Release Tweaks asks them at each use of a block, whether the
     * server takes its own placement packet, and stopped the guest's game on StationAPI's null. A joined host has
     * none: it runs the client game, without the server half a mod's packet goes to, so the game's packet is sent.
     */
    public static Map<?, ?> hostMods(Map<?, ?> own, Object handler) {
        return own == null && modded(false, handler) ? java.util.Collections.emptyMap() : own;
    }

    /**
     * The id a block packet writes into one of StationAPI's chunks: the full id waiting for its low byte, or -1 for
     * an id with no block here, which is left out, as the wide-ids adapter does for the game's chunk.
     */
    public static int arriving(Object chunk, int x, int y, int z, int id) {
        if (id <= 0 || id > 255 || joined.get() == null) {
            return id;
        }
        int[] at = GuestChunks.corner(chunk);
        Object full = events.fire("wide-ids.arriving", at[0] + x, y, at[1] + z, id).result();
        int shown = full == null ? id : (Integer) full;
        return GuestChunks.block(chunk, shown) == null ? -1 : shown;
    }

    /** The network world: StationAPI's question answered for a joined host too. */
    public static byte[] world(byte[] bytes) {
        ClassNode node = read(bytes);
        for (MethodNode method : node.methods) {
            if (!method.name.equals("stationAPI$" + MODDED)) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.IRETURN) {
                    InsnList ask = new InsnList();
                    ask.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    ask.add(new FieldInsnNode(Opcodes.GETFIELD, WORLD, HANDLER_FIELD, "L" + HANDLER + ";"));
                    ask.add(call("modded", "(ZLjava/lang/Object;)Z"));
                    method.instructions.insertBefore(insn, ask);
                }
            }
        }
        return write(node);
    }

    /** The game's packet handler: StationAPI's answer about the other end's mods goes through {@link #hostMods}. */
    public static byte[] handler(byte[] bytes) {
        ClassNode node = read(bytes);
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.name.equals("getMods") ? method.instructions.toArray()
                    : new AbstractInsnNode[0]) {
                if (insn.getOpcode() == Opcodes.ARETURN) {
                    InsnList ask = new InsnList();
                    ask.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    ask.add(call("hostMods", "(Ljava/util/Map;Ljava/lang/Object;)Ljava/util/Map;"));
                    method.instructions.insertBefore(insn, ask);
                }
            }
        }
        return write(node);
    }

    /** The world renderer's event widths: its {@code handler.isModded()} tests answer for a joined host too. */
    public static byte[] renderer(byte[] bytes) {
        ClassNode node = read(bytes);
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.INVOKEINTERFACE && ((MethodInsnNode) insn).name.equals(MODDED)) {
                    method.instructions.insertBefore(insn, new InsnNode(Opcodes.DUP));
                    InsnList ask = new InsnList();
                    ask.add(new InsnNode(Opcodes.SWAP));
                    ask.add(call("modded", "(ZLjava/lang/Object;)Z"));
                    method.instructions.insert(insn, ask);
                }
            }
        }
        return write(node);
    }

    /** The game's chunk: a chunk packet's bytes go through {@link GuestChunks#unpack} when the chunk is StationAPI's. */
    public static byte[] chunk(byte[] bytes) {
        ClassNode node = read(bytes);
        for (MethodNode method : node.methods) {
            if (method.name.equals(UNPACK) && method.desc.equals("([BIIIIIII)I")) {
                LabelNode own = new LabelNode();
                InsnList head = new InsnList();
                head.add(new VarInsnNode(Opcodes.ALOAD, 0));
                head.add(new VarInsnNode(Opcodes.ALOAD, 1));
                for (int local = 2; local <= 8; local++) {
                    head.add(new VarInsnNode(Opcodes.ILOAD, local));
                }
                head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, GuestChunks.class.getName().replace('.', '/'), "unpack",
                        "(Ljava/lang/Object;[BIIIIIII)I", false));
                head.add(new InsnNode(Opcodes.DUP));
                head.add(new JumpInsnNode(Opcodes.IFLT, own));
                head.add(new InsnNode(Opcodes.IRETURN));
                head.add(own);
                ClassShape.frame(node, head, new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] {Opcodes.INTEGER}));
                head.add(new InsnNode(Opcodes.POP));
                method.instructions.insert(head);
            }
        }
        return write(node);
    }

    /** StationAPI's chunk: the two setters by number take {@link #arriving}'s id, and nothing for -1. */
    public static byte[] flattened(byte[] bytes) {
        ClassNode node = read(bytes);
        for (MethodNode method : node.methods) {
            if (method.name.equals(SET) && method.desc.equals("(IIIII)Z")
                    || method.name.equals(SET_PLAIN) && method.desc.equals("(IIII)Z")) {
                LabelNode set = new LabelNode();
                InsnList head = new InsnList();
                head.add(new VarInsnNode(Opcodes.ALOAD, 0));
                for (int local = 1; local <= 4; local++) {
                    head.add(new VarInsnNode(Opcodes.ILOAD, local));
                }
                head.add(call("arriving", "(Ljava/lang/Object;IIII)I"));
                head.add(new InsnNode(Opcodes.DUP));
                head.add(new VarInsnNode(Opcodes.ISTORE, 4));
                head.add(new JumpInsnNode(Opcodes.IFGE, set));
                head.add(new InsnNode(Opcodes.ICONST_0));
                head.add(new InsnNode(Opcodes.IRETURN));
                head.add(set);
                ClassShape.frame(node, head, new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                method.instructions.insert(head);
            }
        }
        return write(node);
    }

    private static MethodInsnNode call(String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, name, desc, false);
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    private static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }
}
