package lazuria.mods.patches.thaumcraft;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lazuria.api.AdapterContext;
import lazuria.api.ClassTransform;
import lazuria.api.Severity;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The places of Thaumcraft's code that mean one player, or the game's own, where a host has several. */
final class ThaumcraftCode {
    private static final String HERE = "lazuria/mods/patches/thaumcraft/";
    /** The class, then its fields that are the player's own. */
    private static final String[][] OWN = {
        {"thaumcraft/arcana/ItemCharmLife", "timing"}, {"thaumcraft/arcana/ItemCharmVigor", "timing"},
        {"thaumcraft/arcana/ItemCharmNecro", "timing"}, {"thaumcraft/arcana/ItemCharmCleansing", "timing"},
        {"thaumcraft/arcana/ItemWandFire", "soundDelay"}, {"thaumcraft/arcana/ItemWandWater", "soundDelay"},
        {"thaumcraft/arcana/ItemElementalSwordAir", "lastJump"},
        {"thaumcraft/arcana/ItemWandEqualTrade", "targetbi", "targetmd"},
    };
    /** The mod's files, which are the host's. */
    private static final List<String> FILES = Arrays.asList("SaveResearchData", "LoadResearchData", "SaveAuraData",
            "LoadAuraData", "SaveSpecialTileData", "LoadSpecialTileData");

    private ThaumcraftCode() {
    }

    interface Edit {
        /** Changes the class and answers how many places it found. */
        int of(ClassNode node);
    }

    static void patch(AdapterContext context) {
        Map<String, Edit> edits = new HashMap<>();
        edits.put(Thaumcraft.MOD, ThaumcraftCode::mod);
        edits.put(Thaumcraft.CORE, ThaumcraftCode::dimension);
        edits.put("thaumcraft/PortalRenderer", ThaumcraftCode::view);
        for (String worker : new String[] {"Trader", "Chopper", "Tiller"}) {
            edits.put("thaumcraft/arcana/EntityHidden" + worker, ThaumcraftCode::worker);
        }
        edits.put("thaumcraft/arcana/TileSeal", ThaumcraftCode::place);
        edits.put("thaumcraft/arcana/TileVoidInterface", ThaumcraftCode::place);
        for (String[] own : OWN) {
            edits.put(own[0], node -> numbers(node, Arrays.asList(own).subList(1, own.length)));
        }
        for (String wand : new String[] {"Fire", "Water", "Lightning"}) {
            edits.merge("thaumcraft/arcana/ItemWand" + wand, ThaumcraftCode::uses, (first, then) -> node ->
                    first.of(node) + then.of(node));
        }
        edits.forEach((type, edit) -> context.transforms().register("thaumcraft-" + type.substring(type.lastIndexOf('/') + 1),
                ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD, Arrays.asList(type, "era125/" + type),
                (name, bytes) -> {
                    int[] found = new int[1];
                    byte[] out = edit(bytes, edit, found);
                    context.diagnostics().log(found[0] > 0 ? Severity.INFO : Severity.WARNING, name + ": " + found[0]
                            + " places mean each player");
                    return out;
                }));
    }

    static byte[] edit(byte[] bytes, Edit edit, int[] found) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        found[0] = edit.of(node);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** The tick's test for a network's world goes through the client's side, and a guest reads and writes no file. */
    static int mod(ClassNode node) {
        int found = 0;
        for (MethodNode method : node.methods) {
            if (method.name.equals("onTickInGame")) {
                for (AbstractInsnNode insn : method.instructions.toArray()) {
                    if (insn.getOpcode() == Opcodes.GETFIELD && ((FieldInsnNode) insn).desc.equals("Z")
                            && !((FieldInsnNode) insn).owner.equals(node.name)) {
                        InsnList asks = new InsnList();
                        asks.add(new VarInsnNode(Opcodes.ALOAD, 0));
                        asks.add(call("ThaumcraftClient", "tick", "(ZLjava/lang/Object;)Z"));
                        method.instructions.insert(insn, asks);
                        found++;
                        break;
                    }
                }
            } else if (FILES.contains(method.name)) {
                LabelNode own = new LabelNode();
                InsnList opens = new InsnList();
                opens.add(call("ThaumcraftClient", "joined", "()Z"));
                opens.add(new JumpInsnNode(Opcodes.IFEQ, own));
                opens.add(new InsnNode(Opcodes.RETURN));
                opens.add(own);
                if ((node.version & 0xFFFF) >= Opcodes.V1_6) {
                    opens.add(new org.objectweb.asm.tree.FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                }
                method.instructions.insert(opens);
                found++;
            }
        }
        return found;
    }

    /** {@code getDimension(world)} answered with the dimension of the game's player, which is in one world of a host's. */
    static int dimension(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (method.name.equals("getDimension")) {
                method.instructions.clear();
                method.tryCatchBlocks.clear();
                method.localVariables = null;
                method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
                method.instructions.add(call("ThaumcraftOwn", "dimension", "(Ljava/lang/Object;)B"));
                method.instructions.add(new InsnNode(Opcodes.IRETURN));
                return 1;
            }
        }
        return 0;
    }

    /**
     * A portal draws its far side with a renderer of the mod's own, which the mod gives a world where a guest's tick has
     * ended: a guest that came near two portals lost its game. It has the world before each view.
     */
    static int view(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (method.name.equals("createPortalView")) {
                method.instructions.insert(call("ThaumcraftClient", "view", "()V"));
                return 1;
            }
        }
        return 0;
    }

    private static final String WORK = "lazuria$work";

    /**
     * The hidden workers of the wand of equal trade, of the axe that fells and of the hoe that tills go from block to
     * block: each starts others, for the game's player. A guest's stopped after the first blocks, as the others looked
     * for its tool at the host's own player. A worker's tick runs as the player it works for.
     */
    static int worker(ClassNode node) {
        String player = node.fields.stream().filter(field -> field.name.equals("player")).findFirst()
                .map(field -> field.desc).orElse(null);
        for (MethodNode method : node.methods) {
            if (player == null || !method.desc.equals("()V") || method.name.startsWith("<") || !starts(method, node.name)) {
                continue;
            }
            MethodNode work = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, WORK, "()V", null, null);
            work.instructions = method.instructions;
            work.tryCatchBlocks = method.tryCatchBlocks;
            work.maxLocals = method.maxLocals;
            method.instructions = new InsnList();
            method.tryCatchBlocks = new java.util.ArrayList<>();
            method.localVariables = null;
            method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            method.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "player", player));
            method.instructions.add(call("ThaumcraftOwn", "work", "(Ljava/lang/Object;Ljava/lang/Object;)V"));
            method.instructions.add(new InsnNode(Opcodes.RETURN));
            node.methods.add(work);
            return 1;
        }
        return 0;
    }

    /** Whether the method starts another of its class. */
    private static boolean starts(MethodNode method, String type) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.NEW && ((org.objectweb.asm.tree.TypeInsnNode) insn).desc.equals(type)) {
                return true;
            }
        }
        return false;
    }

    /**
     * A seal and a void interface list their place under the dimension of the game's player, as that of
     * {@code getMinecraftInstance()}: on a host the seals of all its worlds came under the one its own player is in, and
     * a portal took those of another world for gone. Each lists it under its own world's.
     */
    static int place(ClassNode node) {
        int found = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                AbstractInsnNode player = insn.getOpcode() == Opcodes.INVOKESTATIC
                        && ((MethodInsnNode) insn).name.equals("getMinecraftInstance") ? insn.getNext() : null;
                AbstractInsnNode number = player != null && player.getOpcode() == Opcodes.GETFIELD ? player.getNext() : null;
                while (number != null && (number.getOpcode() == Opcodes.ALOAD || number.getOpcode() == Opcodes.INVOKESTATIC
                        || number.getOpcode() == Opcodes.CHECKCAST)) { // the host asks for the nearest player instead
                    number = number.getNext();
                }
                if (number != null && number.getOpcode() == Opcodes.GETFIELD && ((FieldInsnNode) number).desc.equals("I")) {
                    InsnList own = new InsnList();
                    own.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    own.add(call("ThaumcraftOwn", "dimensionOf", "(Ljava/lang/Object;)I"));
                    method.instructions.insertBefore(insn, own);
                    for (AbstractInsnNode read = insn; read != null;) {
                        AbstractInsnNode next = read == number ? null : read.getNext();
                        method.instructions.remove(read);
                        read = next;
                    }
                    found++;
                }
            }
        }
        return found;
    }

    /** The work of a wand, at each tick it is held or at a click, tells of itself first ({@link ThaumcraftSights}). */
    static int uses(ClassNode node) {
        MethodNode held = null;
        MethodNode clicked = null;
        for (MethodNode method : node.methods) {
            org.objectweb.asm.Type[] takes = org.objectweb.asm.Type.getArgumentTypes(method.desc);
            held = method.name.equals("onUsingItemTick") ? method : held;
            clicked = takes.length == 3 && takes[0].equals(org.objectweb.asm.Type.getReturnType(method.desc)) ? method : clicked;
        }
        MethodNode work = held == null ? clicked : held;
        if (work == null) {
            return 0;
        }
        InsnList tells = new InsnList();
        tells.add(new VarInsnNode(Opcodes.ALOAD, 0));
        tells.add(new VarInsnNode(Opcodes.ALOAD, held == null ? 3 : 2));
        tells.add(call("ThaumcraftSights", held == null ? "clicked" : "held", "(Ljava/lang/Object;Ljava/lang/Object;)V"));
        work.instructions.insert(tells);
        return 1;
    }

    /** Each read and write of the fields asks for the number of the player whose turn it is. */
    static int numbers(ClassNode node, List<String> names) {
        int found = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.name.startsWith("<") ? new AbstractInsnNode[0] : method.instructions.toArray()) {
                if (!(insn instanceof FieldInsnNode) || !((FieldInsnNode) insn).owner.equals(node.name)
                        || !names.contains(((FieldInsnNode) insn).name)) {
                    continue;
                }
                FieldInsnNode field = (FieldInsnNode) insn;
                boolean wide = field.desc.equals("J");
                boolean reads = field.getOpcode() == Opcodes.GETFIELD || field.getOpcode() == Opcodes.GETSTATIC;
                boolean of = field.getOpcode() == Opcodes.GETFIELD || field.getOpcode() == Opcodes.PUTFIELD;
                InsnList asks = new InsnList();
                if (reads && of) {
                    asks.add(new InsnNode(Opcodes.POP));
                } else if (!reads && !wide) {
                    asks.add(new InsnNode(Opcodes.I2L));
                }
                asks.add(new LdcInsnNode(node.name + "." + field.name));
                asks.add(call("ThaumcraftOwn", "number", reads ? "(Ljava/lang/String;)J" : "(JLjava/lang/String;)V"));
                if (reads && !wide) {
                    asks.add(new InsnNode(Opcodes.L2I));
                } else if (!reads && of) {
                    asks.add(new InsnNode(Opcodes.POP));
                }
                method.instructions.insertBefore(insn, asks);
                method.instructions.remove(insn);
                found++;
            }
        }
        return found;
    }

    private static MethodInsnNode call(String type, String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, HERE + type, name, desc, false);
    }
}
