package lazuria.mods.stationapi.compat.blocks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * One block store per world (docs/resolver/worlds.md, "Block storage"): with StationAPI installed its
 * flattened chunks hold every block id, the classic mods' wide ids included (they are reserved in its
 * numbering). A jar-mod's own wide-id read of a chunk (a classic pack's {@code MangoBlockIds.blockId(chunk,
 * index)}: the chunk's byte plus a high byte of its own) is put back to the game's read, {@code
 * chunk.blocks[index] & 255}, where StationAPI's mixins look for it; StationAPI then answers the read with
 * the full id from its store. The jar-mod's high bytes are never filled in such a world.
 */
public final class ChunkReads {
    private static final String CHUNK = "net/minecraft/unmapped/C_14917579";
    private static final String BLOCKS = "f_42859137";
    /** The jar-mods' wide-id reads: owner, name and descriptor. */
    private static final List<String> READS = Arrays.asList("MangoBlockIds.blockId(L" + CHUNK + ";I)I");

    private ChunkReads() {
    }

    /** Rewrites the copy's wide-id reads; returns how many. */
    public static int patch(ClassNode copy) throws AnalyzerException {
        int count = 0;
        for (MethodNode method : copy.methods) {
            List<MethodInsnNode> calls = new ArrayList<>();
            for (AbstractInsnNode insn : method.instructions) {
                if (insn.getOpcode() == Opcodes.INVOKESTATIC && READS.contains(((MethodInsnNode) insn).owner + "."
                        + ((MethodInsnNode) insn).name + ((MethodInsnNode) insn).desc)) {
                    calls.add((MethodInsnNode) insn);
                }
            }
            if (calls.isEmpty()) {
                continue;
            }
            Frame<SourceValue>[] frames = new Analyzer<>(new SourceInterpreter()).analyze(copy.name, method);
            List<AbstractInsnNode[]> edits = new ArrayList<>();
            for (MethodInsnNode call : calls) {
                Frame<SourceValue> frame = frames[method.instructions.indexOf(call)];
                if (frame == null) {
                    continue;
                }
                SourceValue chunk = frame.getStack(frame.getStackSize() - 2);
                if (chunk.insns.size() == 1 && chunk.insns.iterator().next().getOpcode() == Opcodes.ALOAD) {
                    edits.add(new AbstractInsnNode[] {chunk.insns.iterator().next(), call});
                }
            }
            for (AbstractInsnNode[] edit : edits) {
                method.instructions.insert(edit[0], new FieldInsnNode(Opcodes.GETFIELD, CHUNK, BLOCKS, "[B"));
                InsnList game = new InsnList();
                game.add(new InsnNode(Opcodes.BALOAD));
                game.add(new IntInsnNode(Opcodes.SIPUSH, 255));
                game.add(new InsnNode(Opcodes.IAND));
                method.instructions.insert(edit[1], game);
                method.instructions.remove(edit[1]);
                count++;
            }
        }
        return count;
    }
}
