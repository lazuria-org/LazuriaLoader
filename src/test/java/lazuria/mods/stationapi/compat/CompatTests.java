package lazuria.mods.stationapi.compat;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import lazuria.mods.stationapi.compat.blocks.ChunkWrites;
import lazuria.mods.stationapi.compat.blocks.ClassicAir;
import lazuria.mods.stationapi.compat.blocks.ForgeMining;
import lazuria.mods.stationapi.compat.blocks.StationBlocks;
import lazuria.mods.stationapi.compat.blocks.WidthSites;
import lazuria.mods.stationapi.compat.shape.ClassShape;
import lazuria.mods.stationapi.compat.shape.ForgeTessellator;
import lazuria.mods.stationapi.compat.shape.IntLocals;
import lazuria.mods.stationapi.compat.shape.LocalLayout;
import lazuria.mods.stationapi.compat.shape.StaticAccessors;
import lazuria.mods.stationapi.compat.start.ModLoaderEarly;
import lazuria.mods.stationapi.compat.start.ModLoaderTiming;
import lazuria.mods.stationapi.compat.start.StartEnd;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The loader's StationAPI and jar-mod patches on small classes built here: a recompiled method takes
 * the original's local slots, and keeps its own when the renaming would change what a load reads; a
 * folded int local is unfolded with the same results; a Java 8 copy takes the game's shape unless its code
 * needs Java 8; Forge's tessellator gets the game's buffer size
 * field and sized constructor; Forge's mining calls get the game's call and the per-block choice; a widened
 * table size takes the game's constant back where StationAPI replaces it.
 */
public final class CompatTests {
    private CompatTests() {
    }

    public static void testRecompiledLocalsTakeTheOriginalSlots() throws Exception {
        MethodNode original = method(Opcodes.ACC_STATIC, "(I)I", 7, new VarInsnNode(Opcodes.ILOAD, 0),
                new InsnNode(Opcodes.ICONST_2), new InsnNode(Opcodes.IMUL), new VarInsnNode(Opcodes.ISTORE, 5),
                new VarInsnNode(Opcodes.ILOAD, 5), new InsnNode(Opcodes.IRETURN));
        MethodNode copy = method(Opcodes.ACC_STATIC, "(I)I", 3, new InsnNode(Opcodes.ICONST_3),
                new VarInsnNode(Opcodes.ISTORE, 2), new VarInsnNode(Opcodes.ILOAD, 0), new InsnNode(Opcodes.ICONST_2),
                new InsnNode(Opcodes.IMUL), new VarInsnNode(Opcodes.ISTORE, 1), new VarInsnNode(Opcodes.ILOAD, 1),
                new VarInsnNode(Opcodes.ILOAD, 2), new InsnNode(Opcodes.IADD), new InsnNode(Opcodes.IRETURN));
        check(LocalLayout.align("T", original, copy), "the copy was not renumbered");
        check(slots(copy).equals(Arrays.asList(7, 0, 5, 5, 7)), "slots " + slots(copy));
        check((Integer) run(copy, 10) == 23, "the renumbered method computes " + run(copy, 10));
    }

    public static void testRenamingThatChangesAReadIsUndone() throws Exception {
        MethodNode original = method(Opcodes.ACC_STATIC, "()I", 3, new InsnNode(Opcodes.ICONST_1),
                new VarInsnNode(Opcodes.ISTORE, 2), new VarInsnNode(Opcodes.ILOAD, 2), new InsnNode(Opcodes.POP),
                new InsnNode(Opcodes.ICONST_2), new VarInsnNode(Opcodes.ISTORE, 2), new VarInsnNode(Opcodes.ILOAD, 2),
                new InsnNode(Opcodes.IRETURN));
        MethodNode copy = method(Opcodes.ACC_STATIC, "()I", 2, new InsnNode(Opcodes.ICONST_1),
                new VarInsnNode(Opcodes.ISTORE, 0), new InsnNode(Opcodes.ICONST_2), new VarInsnNode(Opcodes.ISTORE, 1),
                new VarInsnNode(Opcodes.ILOAD, 0), new InsnNode(Opcodes.POP), new VarInsnNode(Opcodes.ILOAD, 1),
                new InsnNode(Opcodes.IRETURN));
        check(!LocalLayout.align("T", original, copy), "two live locals were put in one slot");
        check(slots(copy).equals(Arrays.asList(0, 1, 0, 1)), "slots " + slots(copy));
    }

    public static void testFoldedIntLocalIsUnfoldedExactly() throws Exception {
        MethodNode folded = method(Opcodes.ACC_STATIC, "(I)D", 3, new VarInsnNode(Opcodes.ILOAD, 0),
                new IntInsnNode(Opcodes.SIPUSH, 240), new InsnNode(Opcodes.IAND), new InsnNode(Opcodes.I2D),
                new VarInsnNode(Opcodes.DSTORE, 1), new VarInsnNode(Opcodes.DLOAD, 1), new LdcInsnNode(16.0),
                new InsnNode(Opcodes.DADD), new InsnNode(Opcodes.DRETURN));
        MethodNode unfolded = method(Opcodes.ACC_STATIC, "(I)D", 3);
        folded.accept(unfolded);
        unfolded.name = "g";
        check(IntLocals.apply("T", unfolded), "nothing was unfolded");
        List<Integer> ops = new ArrayList<>();
        for (AbstractInsnNode insn : unfolded.instructions) {
            ops.add(insn.getOpcode());
        }
        check(ops.contains(Opcodes.ISTORE) && ops.contains(Opcodes.BIPUSH) && ops.contains(Opcodes.IADD),
                "opcodes " + ops);
        for (int id = -300; id < 70000; id += 7) {
            check(run(folded, id).equals(run(unfolded, id)), "differs at " + id);
        }
    }

    public static void testForgeTessellatorGetsTheGameMembers() throws Exception {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, ForgeTessellator.CLASS, null, "java/lang/Object", null);
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, "f_96386002", "[I", null, null));
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, "rawBufferSize", "I", null, null));
        MethodNode init = method(Opcodes.ACC_PUBLIC, "()V", 1, new VarInsnNode(Opcodes.ALOAD, 0),
                new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false),
                new VarInsnNode(Opcodes.ALOAD, 0), new InsnNode(Opcodes.ACONST_NULL),
                new FieldInsnNode(Opcodes.PUTFIELD, ForgeTessellator.CLASS, "f_96386002", "[I"),
                new VarInsnNode(Opcodes.ALOAD, 0), new InsnNode(Opcodes.ICONST_0),
                new FieldInsnNode(Opcodes.PUTFIELD, ForgeTessellator.CLASS, "rawBufferSize", "I"),
                new InsnNode(Opcodes.RETURN));
        init.name = "<init>";
        node.methods.add(init);
        check(ForgeTessellator.applies(node), "Forge's tessellator not recognised");
        ForgeTessellator.patch(node);
        Class<?> type = define(node);
        Constructor<?> sized = type.getConstructor(int.class);
        check(buffer(sized.newInstance(48)).length == 48, "the sized constructor's buffer");
        Object plain = type.getConstructor().newInstance();
        check(buffer(plain).length == 65536 && size(plain) == 65536, "Forge's dropped buffer was not allocated again");
    }

    /** A shaders copy of Forge's tessellator keeps a static native size under the game's size name. */
    public static void testAStaticSizeUnderTheGamesNameMakesWayForForges() throws Exception {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, ForgeTessellator.CLASS, null, "java/lang/Object", null);
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, "f_96386002", "[I", null, null));
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, "rawBufferSize", "I", null, null));
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "f_30381173", "I", null, null));
        MethodNode init = method(Opcodes.ACC_PUBLIC, "()V", 1, new VarInsnNode(Opcodes.ALOAD, 0),
                new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false),
                new LdcInsnNode(7), new FieldInsnNode(Opcodes.PUTSTATIC, ForgeTessellator.CLASS, "f_30381173", "I"),
                new VarInsnNode(Opcodes.ALOAD, 0), new InsnNode(Opcodes.ACONST_NULL),
                new FieldInsnNode(Opcodes.PUTFIELD, ForgeTessellator.CLASS, "f_96386002", "[I"),
                new InsnNode(Opcodes.RETURN));
        init.name = "<init>";
        node.methods.add(init);
        check(ForgeTessellator.applies(node), "a copy with a static size under the game's name not recognised");
        ForgeTessellator.patch(node);
        Class<?> type = define(node);
        Object plain = type.getConstructor().newInstance();
        check(buffer(plain).length == 65536 && size(plain) == 65536, "the size field is not Forge's buffer size");
        java.lang.reflect.Field moved = type.getDeclaredField("f_30381173$static");
        moved.setAccessible(true);
        check(moved.getInt(null) == 7, "the copy's static size lost its value");
    }

    public static void testAJava8CopyTakesTheShapeUnlessItsCodeNeedsJava8() throws Exception {
        ClassNode copy = new ClassNode();
        copy.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "T", null, "java/lang/Object", null);
        copy.methods.add(method(Opcodes.ACC_STATIC, "()I", 0, new InsnNode(Opcodes.ICONST_1), new InsnNode(Opcodes.IRETURN)));
        check(ClassShape.reshapes(copy), "a Java 8 copy whose code runs as Java 6 keeps its frames");
        copy.methods.add(method(Opcodes.ACC_STATIC, "()Ljava/util/List;", 0, new MethodInsnNode(Opcodes.INVOKESTATIC,
                "java/util/Collections", "emptyList", "()Ljava/util/List;", false), new InsnNode(Opcodes.ARETURN)));
        check(ClassShape.reshapes(copy), "a static call of a class method needs no Java 8");
        copy.methods.add(method(Opcodes.ACC_STATIC, "()Ljava/util/Comparator;", 0, new MethodInsnNode(
                Opcodes.INVOKESTATIC, "java/util/Comparator", "naturalOrder", "()Ljava/util/Comparator;", true),
                new InsnNode(Opcodes.ARETURN)));
        check(!ClassShape.reshapes(copy), "a static call of an interface method needs Java 8");
    }

    public static void testACopyLosesItsLocalNamesWhereTheGameHasNone() throws Exception {
        ClassNode game = new ClassNode();
        game.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, "T", null, "java/lang/Object", null);
        game.methods.add(method(Opcodes.ACC_STATIC, "(D)D", 4, new VarInsnNode(Opcodes.DLOAD, 0),
                new VarInsnNode(Opcodes.DSTORE, 2), new VarInsnNode(Opcodes.DLOAD, 2), new InsnNode(Opcodes.DRETURN)));
        ClassNode copy = new ClassNode();
        game.accept(copy);
        MethodNode named = copy.methods.get(0);
        org.objectweb.asm.tree.LabelNode start = new org.objectweb.asm.tree.LabelNode();
        org.objectweb.asm.tree.LabelNode end = new org.objectweb.asm.tree.LabelNode();
        named.instructions.insert(start);
        named.instructions.add(end);
        named.localVariables = new ArrayList<>(Arrays.asList(
                new org.objectweb.asm.tree.LocalVariableNode("d", "D", null, start, end, 0)));
        ClassShape.reshape(copy, game);
        check(named.localVariables == null, "the copy keeps a name table the game's method does not have: "
                + "Mixin would not name slot 2 var2");
    }

    public static void testForgeMiningKeepsBothCalls() throws Exception {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, ForgeMining.CLASSES.get(0), null, "java/lang/Object", null);
        String block = "net/minecraft/unmapped/C_81592558";
        MethodNode mine = method(0, "(L" + block + ";Lnet/minecraft/unmapped/C_64041439;Lnet/minecraft/unmapped/"
                + "C_40996800;)F", 4, new VarInsnNode(Opcodes.ALOAD, 1), new VarInsnNode(Opcodes.ALOAD, 2),
                new VarInsnNode(Opcodes.ALOAD, 3), new InsnNode(Opcodes.ICONST_0), new InsnNode(Opcodes.ICONST_1),
                new InsnNode(Opcodes.ICONST_2), new MethodInsnNode(Opcodes.INVOKEVIRTUAL, block, "blockStrength",
                "(Lnet/minecraft/unmapped/C_64041439;Lnet/minecraft/unmapped/C_40996800;III)F", false),
                new InsnNode(Opcodes.FRETURN));
        node.methods.add(mine);
        check(ForgeMining.patch(node) == 1, "the Forge call was not rewritten");
        List<String> calls = new ArrayList<>();
        for (AbstractInsnNode insn : mine.instructions) {
            if (insn instanceof MethodInsnNode) {
                calls.add(((MethodInsnNode) insn).name);
            }
        }
        check(calls.equals(Arrays.asList("m_04780401", "decides", "blockStrength")), "calls " + calls);
        StationBlocks.classic(new HashSet<>(Arrays.asList(StringBuilder.class.getName())));
        check(!StationBlocks.decides(new StringBuilder()), "a classic mod's block does not decide");
        check(StationBlocks.decides(new ArrayList<Object>()) && !StationBlocks.decides(null), "a mod's block decides");
    }

    public static void testStaticAccessorSetterStoresItsArgument() throws Exception {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "S", null, "java/lang/Object", null);
        node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "s", "Ljava/lang/String;", null, null));
        node.methods.add(method(0, "()V", 1, new VarInsnNode(Opcodes.ALOAD, 0),
                new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false),
                new InsnNode(Opcodes.RETURN)));
        node.methods.get(0).name = "<init>";
        MethodNode setter = method(0, "(Ljava/lang/String;)V", 2, new VarInsnNode(Opcodes.ALOAD, 0),
                new FieldInsnNode(Opcodes.PUTSTATIC, "S", "s", "Ljava/lang/String;"), new InsnNode(Opcodes.RETURN));
        node.methods.add(setter);
        check(StaticAccessors.fix("S", setter), "the setter was not fixed");
        check(!StaticAccessors.fix("S", setter), "a fixed setter was fixed again");
        Class<?> type = define(node);
        type.getMethod("f", String.class).invoke(type.getConstructor().newInstance(), "set");
        check("set".equals(type.getField("s").get(null)), "the field holds " + type.getField("s").get(null));
    }

    /** Forge's shared native buffer draws a part as large as itself: a smaller one offered must not replace it. */
    public static void testASharedNativeBufferKeepsTheLargerBuffer() throws Exception {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "B", null, "java/lang/Object", null);
        node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "b", "Ljava/nio/IntBuffer;", null, null));
        node.methods.add(method(0, "()V", 1, new VarInsnNode(Opcodes.ALOAD, 0),
                new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false),
                new InsnNode(Opcodes.RETURN)));
        node.methods.get(0).name = "<init>";
        MethodNode setter = method(0, "(Ljava/nio/IntBuffer;)V", 2, new VarInsnNode(Opcodes.ALOAD, 0),
                new FieldInsnNode(Opcodes.PUTSTATIC, "B", "b", "Ljava/nio/IntBuffer;"), new InsnNode(Opcodes.RETURN));
        node.methods.add(setter);
        check(StaticAccessors.fix("B", setter), "the setter was not fixed");
        Class<?> type = define(node);
        Object instance = type.getConstructor().newInstance();
        java.lang.reflect.Method set = type.getMethod("f", java.nio.IntBuffer.class);
        java.nio.IntBuffer large = java.nio.IntBuffer.allocate(64);
        set.invoke(instance, large);
        set.invoke(instance, java.nio.IntBuffer.allocate(16));
        check(type.getField("b").get(null) == large, "a smaller buffer replaced the larger one");
        java.nio.IntBuffer larger = java.nio.IntBuffer.allocate(128);
        set.invoke(instance, larger);
        check(type.getField("b").get(null) == larger, "a larger buffer was not stored");
    }

    public static void testModLoaderStartsRightAfterTheTextures() throws Exception {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, ModLoaderTiming.MINECRAFT, null, "java/lang/Object", null);
        MethodNode start = method(0, "()V", 1, new VarInsnNode(Opcodes.ALOAD, 0), new InsnNode(Opcodes.ACONST_NULL),
                new FieldInsnNode(Opcodes.PUTFIELD, ModLoaderTiming.MINECRAFT, "f_45465196", "Ljava/lang/Object;"),
                new VarInsnNode(Opcodes.ALOAD, 0), new InsnNode(Opcodes.ACONST_NULL),
                new FieldInsnNode(Opcodes.PUTFIELD, ModLoaderTiming.MINECRAFT, ModLoaderTiming.RENDERER,
                        "Ljava/lang/Object;"), new InsnNode(Opcodes.RETURN));
        start.name = "m_81815981";
        node.methods.add(start);
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        ClassNode patched = new ClassNode();
        new org.objectweb.asm.ClassReader(ModLoaderTiming.patch(writer.toByteArray())).accept(patched, 0);
        List<String> order = new ArrayList<>();
        for (AbstractInsnNode insn : patched.methods.get(0).instructions) {
            if (insn instanceof FieldInsnNode || insn instanceof MethodInsnNode) {
                order.add(insn instanceof FieldInsnNode ? ((FieldInsnNode) insn).name : ((MethodInsnNode) insn).name);
            }
        }
        check(order.equals(Arrays.asList("f_45465196", "start", ModLoaderTiming.RENDERER, "keepRenderer")),
                "order " + order);
        start.instructions.remove(start.instructions.get(4));
        start.instructions.remove(start.instructions.get(3));
        start.instructions.remove(start.instructions.get(3));
        ClassWriter partial = new ClassWriter(0);
        node.accept(partial);
        check(ModLoaderTiming.patch(partial.toByteArray()) == null, "a start without the renderer was patched");
    }

    public static void testTheRendererAModLeftIsTheOneSetAgain() throws Exception {
        Object[] game = {"the game"};
        Object kept = new ModsRenderer(new Object[0]);
        Object again = ModLoaderEarly.again(kept, Object[].class, game);
        check(again instanceof ModsRenderer && again != kept && ((ModsRenderer) again).game == game, "again " + again);
        Object plain = new Object();
        check(ModLoaderEarly.again(plain, Object[].class, game) == plain, "a renderer without the constructor was lost");
    }

    /** A mod's renderer over ModLoader's, made with the game as the game's own is. */
    private static final class ModsRenderer {
        private final Object[] game;

        ModsRenderer(Object[] game) {
            this.game = game;
        }
    }

    public static void testTheStartsEndWorkRunsBeforeTheTitleScreenOpens() throws Exception {
        String ci = "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V";
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, StartEnd.MINECRAFT, null, "java/lang/Object", null);
        // the start: the title screen opens, then a mixin callback at its tail and the loader's own hook
        MethodNode start = method(0, "()V", 1, new VarInsnNode(Opcodes.ALOAD, 0), new InsnNode(Opcodes.ACONST_NULL),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, StartEnd.MINECRAFT, "m_52715402", "(Ljava/lang/Object;)V"),
                new VarInsnNode(Opcodes.ALOAD, 0), new InsnNode(Opcodes.ACONST_NULL),
                new MethodInsnNode(Opcodes.INVOKESPECIAL, StartEnd.MINECRAFT, "handler$a$dims", ci),
                new VarInsnNode(Opcodes.ALOAD, 0),
                new MethodInsnNode(Opcodes.INVOKESTATIC, "lazuria/hooks/Sites", "started", "(Ljava/lang/Object;)V"),
                new InsnNode(Opcodes.RETURN));
        start.name = "m_81815981";
        MethodNode run = method(0, "()V", 1, new VarInsnNode(Opcodes.ALOAD, 0),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, StartEnd.MINECRAFT, "m_81815981", "()V"),
                new VarInsnNode(Opcodes.ALOAD, 0), new InsnNode(Opcodes.ACONST_NULL),
                new MethodInsnNode(Opcodes.INVOKESPECIAL, StartEnd.MINECRAFT, "handler$b$finished", ci),
                new InsnNode(Opcodes.RETURN));
        run.name = "run";
        node.methods.add(start);
        node.methods.add(run);
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        ClassNode patched = new ClassNode();
        new org.objectweb.asm.ClassReader(StartEnd.patch(writer.toByteArray())).accept(patched, 0);
        check(calls(patched.methods.get(0)).equals(Arrays.asList("handler$a$dims", "handler$b$finished", "ended",
                "m_52715402", "started")), "start " + calls(patched.methods.get(0)));
        check(calls(patched.methods.get(1)).equals(Arrays.asList("m_81815981")), "run " + calls(patched.methods.get(1)));
        start.instructions.remove(start.instructions.get(2));
        ClassWriter none = new ClassWriter(0);
        node.accept(none);
        check(StartEnd.patch(none.toByteArray()) == null, "a start without a title screen was patched");
        String wrapper = "(L" + StartEnd.MINECRAFT + ";Lnet/minecraft/unmapped/C_85740840;"
                + "Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;)V";
        start.instructions.insert(start.instructions.get(1), new MethodInsnNode(Opcodes.INVOKESPECIAL,
                StartEnd.MINECRAFT, "wrapOperation$c$tweaks$title", wrapper));
        start.instructions.insert(start.instructions.get(1), new InsnNode(Opcodes.ACONST_NULL));
        start.instructions.insert(start.instructions.get(0), new VarInsnNode(Opcodes.ALOAD, 0));
        ClassWriter wrapped = new ClassWriter(0);
        node.accept(wrapped);
        ClassNode moved = new ClassNode();
        new org.objectweb.asm.ClassReader(StartEnd.patch(wrapped.toByteArray())).accept(moved, 0);
        check(calls(moved.methods.get(0)).equals(Arrays.asList("handler$a$dims", "handler$b$finished", "ended",
                "wrapOperation$c$tweaks$title", "started")), "a wrapped opening: " + calls(moved.methods.get(0)));
    }

    public static void testAGeneratorsChunkArraysGoToTheStationStore() throws Exception {
        String chunk = "net/minecraft/unmapped/C_14917579";
        String world = "net/minecraft/unmapped/C_64041439";
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "Gen", null, "java/lang/Object",
                new String[] {"net/minecraft/unmapped/C_44627882"});
        // getChunk: tiles = new byte[32768]; c = new Chunk(null, tiles, x, z); fill(c); return c
        MethodNode get = method(0, "(II)L" + chunk + ";", 5, new IntInsnNode(Opcodes.SIPUSH, 32767),
                new IntInsnNode(Opcodes.NEWARRAY, Opcodes.T_BYTE), new VarInsnNode(Opcodes.ASTORE, 3),
                new org.objectweb.asm.tree.TypeInsnNode(Opcodes.NEW, chunk), new InsnNode(Opcodes.DUP),
                new InsnNode(Opcodes.ACONST_NULL), new VarInsnNode(Opcodes.ALOAD, 3), new VarInsnNode(Opcodes.ILOAD, 1),
                new VarInsnNode(Opcodes.ILOAD, 2),
                new MethodInsnNode(Opcodes.INVOKESPECIAL, chunk, "<init>", "(L" + world + ";[BII)V", false),
                new VarInsnNode(Opcodes.ASTORE, 4), new VarInsnNode(Opcodes.ALOAD, 4),
                new FieldInsnNode(Opcodes.GETFIELD, chunk, "f_42859137", "[B"), new InsnNode(Opcodes.POP),
                new VarInsnNode(Opcodes.ALOAD, 4), new FieldInsnNode(Opcodes.GETFIELD, chunk, "upperBlocks", "[B"),
                new InsnNode(Opcodes.POP), new VarInsnNode(Opcodes.ALOAD, 4), new InsnNode(Opcodes.ARETURN));
        get.name = "b";
        node.methods.add(get);
        check(ChunkWrites.patch(node) == 2, "two array reads");
        check(calls(get).equals(Arrays.asList("<init>", "made", "blocks", "upper", "intoStore")), "calls " + calls(get));
        byte[] own = new byte[1];
        check(ChunkWrites.blocks(new Object(), own) == own && ChunkWrites.upper("x", own) == own,
                "a chunk that is not StationAPI's kept its arrays");
        ClassNode plain = new ClassNode();
        plain.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "Plain", null, "java/lang/Object", null);
        plain.methods.add(get);
        check(ChunkWrites.patch(plain) == 0, "a class that is no chunk source was patched");
    }

    public static void testAClassicModLeavesStationsAirInTheBlockTable() throws Exception {
        String block = "net/minecraft/unmapped/C_81592558";
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "PlayerHelper", null, "java/lang/Object", null);
        // Block.BY_ID[0] = null; Block.BY_ID[1] = null
        MethodNode init = method(0, "()V", 1,
                new FieldInsnNode(Opcodes.GETSTATIC, block, "f_44428008", "[L" + block + ";"),
                new InsnNode(Opcodes.ICONST_0), new InsnNode(Opcodes.ACONST_NULL), new InsnNode(Opcodes.AASTORE),
                new FieldInsnNode(Opcodes.GETSTATIC, block, "f_44428008", "[L" + block + ";"),
                new InsnNode(Opcodes.ICONST_1), new InsnNode(Opcodes.ACONST_NULL), new InsnNode(Opcodes.AASTORE),
                new InsnNode(Opcodes.RETURN));
        node.methods.add(init);
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        byte[] bytes = writer.toByteArray();
        check(ClassicAir.applies(bytes), "the class names the block table");
        ClassNode patched = new ClassNode();
        new org.objectweb.asm.ClassReader(ClassicAir.patch(bytes)).accept(patched, 0);
        List<Integer> ops = new ArrayList<>();
        for (AbstractInsnNode insn : patched.methods.get(0).instructions) {
            ops.add(insn.getOpcode());
        }
        check(ops.equals(Arrays.asList(Opcodes.GETSTATIC, Opcodes.ICONST_1, Opcodes.ACONST_NULL, Opcodes.AASTORE,
                Opcodes.RETURN)), "ops " + ops);
        check(ClassicAir.patch(ClassicAir.patch(bytes)) == null, "a class without the store was patched");
    }

    private static List<String> calls(MethodNode method) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof MethodInsnNode) {
                out.add(((MethodInsnNode) insn).name);
            }
        }
        return out;
    }

    public static void testWidenedTableSizesGetTheGameConstantBack() throws Exception {
        WidthSites sites = new WidthSites();
        sites.add("T", "f", 256);
        // the game: new int[256].length + 256; the copy: new int[32000].length + T.table.length, then a 7 it added
        MethodNode game = method(Opcodes.ACC_STATIC, "(I)I", 1, new IntInsnNode(Opcodes.SIPUSH, 256),
                new IntInsnNode(Opcodes.NEWARRAY, Opcodes.T_INT), new InsnNode(Opcodes.ARRAYLENGTH),
                new IntInsnNode(Opcodes.SIPUSH, 256), new InsnNode(Opcodes.IADD), new InsnNode(Opcodes.IRETURN));
        MethodNode copy = method(Opcodes.ACC_STATIC, "(I)I", 1, new IntInsnNode(Opcodes.SIPUSH, 32000),
                new IntInsnNode(Opcodes.NEWARRAY, Opcodes.T_INT), new InsnNode(Opcodes.ARRAYLENGTH),
                new FieldInsnNode(Opcodes.GETSTATIC, "T", "table", "[I"), new InsnNode(Opcodes.ARRAYLENGTH),
                new InsnNode(Opcodes.IADD), new IntInsnNode(Opcodes.BIPUSH, 7), new InsnNode(Opcodes.IADD),
                new InsnNode(Opcodes.IRETURN));
        ClassNode gameClass = new ClassNode();
        gameClass.name = "T";
        gameClass.methods.add(game);
        ClassNode copyClass = new ClassNode();
        copyClass.name = "T";
        copyClass.methods.add(copy);
        check(sites.restore(copyClass, gameClass) == 2, "restored " + constants(copy));
        List<Object> ints = constants(copy);
        check(ints.equals(Arrays.asList(256, 256, 7)), "constants " + ints);
        ClassNode other = new ClassNode();
        other.name = "U";
        other.methods.add(copy);
        check(sites.restore(other, gameClass) == 0, "a class StationAPI does not change kept its widths");
    }

    /** The int constants a method pushes, in order. */
    private static List<Object> constants(MethodNode method) {
        List<Object> out = new ArrayList<>();
        for (AbstractInsnNode insn : method.instructions) {
            Integer value = WidthSites.intValue(insn);
            if (value != null) {
                out.add(value);
            }
        }
        return out;
    }

    private static MethodNode method(int access, String desc, int maxLocals, AbstractInsnNode... insns) {
        MethodNode method = new MethodNode(Opcodes.ASM9, access | Opcodes.ACC_PUBLIC, "f", desc, null, null);
        for (AbstractInsnNode insn : insns) {
            method.instructions.add(insn);
        }
        method.maxLocals = maxLocals;
        method.maxStack = 8;
        return method;
    }

    private static List<Integer> slots(MethodNode method) {
        List<Integer> out = new ArrayList<>();
        for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof VarInsnNode) {
                out.add(((VarInsnNode) insn).var);
            }
        }
        return out;
    }

    private static Object run(MethodNode method, int argument) throws Exception {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, "lazuria/test/Run" + method.name, null, "java/lang/Object", null);
        node.methods.add(method);
        Class<?> type = define(node);
        Method run = type.getMethod(method.name, method.desc.startsWith("(I") ? new Class<?>[] {int.class}
                : new Class<?>[0]);
        node.methods.remove(method);
        return method.desc.startsWith("(I") ? run.invoke(null, argument) : run.invoke(null);
    }

    private static Class<?> define(ClassNode node) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        byte[] bytes = writer.toByteArray();
        return new ClassLoader(CompatTests.class.getClassLoader()) {
            Class<?> define() {
                return defineClass(node.name.replace('/', '.'), bytes, 0, bytes.length);
            }
        }.define();
    }

    private static int[] buffer(Object tessellator) throws Exception {
        Field field = tessellator.getClass().getDeclaredField("f_96386002");
        field.setAccessible(true);
        return (int[]) field.get(tessellator);
    }

    private static int size(Object tessellator) throws Exception {
        Field field = tessellator.getClass().getDeclaredField("f_30381173");
        field.setAccessible(true);
        return field.getInt(tessellator);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
