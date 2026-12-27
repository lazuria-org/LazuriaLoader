package lazuria.mods.stationapi.compat.blocks;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * One block store per world (docs/resolver/worlds.md, "Block storage"), for a jar-mod's chunk generator that
 * fills a new chunk's own arrays: the game's {@code chunk.blocks} and a classic pack's {@code chunk.upperBlocks}
 * (NetherCraft's Nether). StationAPI makes each new chunk a flattened one, which has neither array, so the
 * copy's reads of them get the block array the copy made the chunk with ({@link #made}), as the game's chunk
 * keeps it, or else an array of the loader's for that chunk ({@link #blocks}, {@link #upper}), and when
 * the copy returns the chunk its blocks go into StationAPI's store ({@link #intoStore}): the low bytes as
 * StationAPI moves a legacy chunk's blocks, a wide id by its full number, which StationAPI's numbering
 * reserves for the classic block. A chunk that has its own arrays (no StationAPI) keeps them.
 */
public final class ChunkWrites {
    private static final String CHUNK = "net/minecraft/unmapped/C_14917579";
    private static final String SOURCE = "net/minecraft/unmapped/C_44627882";
    private static final String BLOCKS = "f_42859137";
    private static final String UPPER = "upperBlocks";
    private static final String MADE = "(Lnet/minecraft/unmapped/C_64041439;[BII)V";
    private static final String SELF = ChunkWrites.class.getName().replace('.', '/');
    private static final String FLATTENED = "net.modificationstation.stationapi.impl.world.chunk.FlattenedChunk";
    /** A b1.7.3 chunk's legacy block array: 16 by 16 columns of 128. */
    private static final int LEGACY = 32768;
    private static final Map<Object, byte[][]> PENDING = Collections.synchronizedMap(new WeakHashMap<>());

    private ChunkWrites() {
    }

    /** The chunk's own blocks, or the loader's array for a flattened chunk. */
    public static byte[] blocks(Object chunk, byte[] own) {
        return own != null || !flattened(chunk) ? own : pending(chunk)[0];
    }

    /** The chunk's own high bytes, or the loader's array for a flattened chunk. */
    public static byte[] upper(Object chunk, byte[] own) {
        return !flattened(chunk) ? own : pending(chunk)[1];
    }

    /** Gives a flattened chunk the block array the copy made it with, as the game's chunk keeps it. */
    public static void made(Object chunk, byte[] tiles) {
        if (chunk != null && tiles != null && flattened(chunk)) {
            PENDING.put(chunk, new byte[][] {tiles, new byte[tiles.length]});
        }
    }

    /**
     * Moves the blocks a copy wrote for a flattened chunk into StationAPI's store. Each wide id's low byte is
     * cleared in the array, so StationAPI's own move of the array (before or after this one) leaves it.
     */
    public static void intoStore(Object chunk) throws ReflectiveOperationException {
        byte[][] arrays = chunk == null ? null : PENDING.remove(chunk);
        if (arrays == null) {
            return;
        }
        byte[] low = arrays[0];
        byte[] high = arrays[1];
        int[] wide = new int[low.length];
        for (int i = 0; i < low.length; i++) {
            wide[i] = high[i] == 0 ? 0 : (high[i] & 255) << 8 | low[i] & 255;
            low[i] = high[i] == 0 ? low[i] : 0;
        }
        chunk.getClass().getMethod("fromLegacy", byte[].class).invoke(chunk, (Object) low);
        Method section = chunk.getClass().getMethod("getOrCreateSection", int.class, boolean.class);
        Object registry = Class.forName("net.modificationstation.stationapi.api.registry.BlockRegistry", true,
                chunk.getClass().getClassLoader()).getField("INSTANCE").get(null);
        Method byRaw = registry.getClass().getMethod("get", int.class);
        for (int i = 0; i < low.length; i++) {
            Object block = wide[i] == 0 ? null : byRaw.invoke(registry, wide[i]);
            Object at = block == null ? null : section.invoke(chunk, i & 127, false);
            if (at == null) {
                continue;
            }
            Object state = block.getClass().getMethod("getDefaultState").invoke(block);
            for (Method set : at.getClass().getMethods()) {
                if (set.getName().equals("setBlockState") && set.getParameterCount() == 4) {
                    set.invoke(at, i >> 11 & 15, i & 15, i >> 7 & 15, state);
                    break;
                }
            }
        }
    }

    /** After each {@code new Chunk(world, tiles, x, z)} whose tiles are a local: {@link #made}. */
    private static void made(String owner, MethodNode method) throws AnalyzerException {
        Frame<SourceValue>[] frames = null;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() != Opcodes.INVOKESPECIAL || !((MethodInsnNode) insn).owner.equals(CHUNK)
                    || !((MethodInsnNode) insn).desc.equals(MADE)) {
                continue;
            }
            frames = frames != null ? frames : new Analyzer<>(new SourceInterpreter()).analyze(owner, method);
            Frame<SourceValue> frame = frames[method.instructions.indexOf(insn)];
            SourceValue tiles = frame == null ? null : frame.getStack(frame.getStackSize() - 3);
            if (tiles != null && tiles.insns.size() == 1 && tiles.insns.iterator().next().getOpcode() == Opcodes.ALOAD) {
                InsnList call = new InsnList();
                call.add(new InsnNode(Opcodes.DUP));
                call.add(new VarInsnNode(Opcodes.ALOAD, ((VarInsnNode) tiles.insns.iterator().next()).var));
                call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "made", "(Ljava/lang/Object;[B)V", false));
                method.instructions.insert(insn, call);
            }
        }
    }

    private static boolean flattened(Object chunk) {
        for (Class<?> type = chunk.getClass(); type != null; type = type.getSuperclass()) {
            if (type.getName().equals(FLATTENED)) {
                return true;
            }
        }
        return false;
    }

    private static byte[][] pending(Object chunk) {
        return PENDING.computeIfAbsent(chunk, key -> new byte[][] {new byte[LEGACY], new byte[LEGACY]});
    }

    /**
     * Rewrites a jar-mod chunk generator's reads of a chunk's block arrays and stores each chunk it returns;
     * returns how many reads. A class that is no chunk source, or reads neither array, is left as it is.
     */
    public static int patch(ClassNode copy) throws AnalyzerException {
        if (!copy.interfaces.contains(SOURCE)) {
            return 0;
        }
        int reads = 0;
        for (MethodNode method : copy.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.GETFIELD && ((FieldInsnNode) insn).owner.equals(CHUNK)
                        && ((FieldInsnNode) insn).desc.equals("[B")) {
                    String name = ((FieldInsnNode) insn).name;
                    if (name.equals(BLOCKS) || name.equals(UPPER)) {
                        method.instructions.insertBefore(insn, new InsnNode(Opcodes.DUP));
                        method.instructions.insert(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, SELF,
                                name.equals(BLOCKS) ? "blocks" : "upper", "(Ljava/lang/Object;[B)[B", false));
                        reads++;
                    }
                }
            }
        }
        if (reads == 0) {
            return 0;
        }
        for (MethodNode method : copy.methods) {
            made(copy.name, method);
            if (!Type.getReturnType(method.desc).getDescriptor().equals("L" + CHUNK + ";")) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.ARETURN) {
                    InsnList store = new InsnList();
                    store.add(new InsnNode(Opcodes.DUP));
                    store.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "intoStore", "(Ljava/lang/Object;)V", false));
                    method.instructions.insertBefore(insn, store);
                }
            }
        }
        return reads;
    }
}
