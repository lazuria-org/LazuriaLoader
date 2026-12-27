package lazuria.mods.stationapi.compat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import lazuria.mods.stationapi.compat.recipes.FurnaceCounts;
import lazuria.mods.stationapi.compat.shape.GameCalls;
import lazuria.mods.stationapi.compat.shape.Members;
import lazuria.mods.stationapi.compat.textures.ClassicTextures;
import lazuria.mods.stationapi.compat.textures.ResourceNames;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A jar-mod copy's members, calls and tests given back in the game's shape: a renamed and narrowed
 * private field, an enum constructor that repeats the name and ordinal, ItemNBT's stack constructor,
 * ID Resolver's block item tests in the two methods StationAPI redirects, and a Forge-form furnace's output
 * count.
 */
public final class GameShapeTests {
    private static final String STACK = "net/minecraft/unmapped/C_88708284";
    private static final String NBT = "net/minecraft/unmapped/C_74087615";
    private static final String ITEM = "net/minecraft/unmapped/C_98888256";
    private static final java.util.Map<Integer, String> NAMES = new java.util.HashMap<>();

    static {
        for (java.lang.reflect.Field field : Opcodes.class.getFields()) {
            String name = field.getName();
            boolean opcode = field.getType() == int.class && !name.startsWith("ACC_") && !name.startsWith("ASM")
                    && !name.startsWith("V") && !name.startsWith("T_") && !name.startsWith("H_")
                    && !name.startsWith("F_") && !name.startsWith("SOURCE_");
            try {
                if (opcode && !NAMES.containsKey(field.getInt(null))) {
                    NAMES.put(field.getInt(null), name);
                }
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            }
        }
    }

    private GameShapeTests() {
    }

    public static void testARenamedFieldAndARepeatingEnumConstructorGetTheGamesShape() {
        ClassNode game = node(NBT, 0);
        game.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, "f_94231650", "Ljava/util/Map;", null, null));
        ClassNode copy = node(NBT, 0);
        copy.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, "tagMap", "Ljava/util/HashMap;", null, null));
        MethodNode size = new MethodNode(Opcodes.ACC_PUBLIC, "size", "()I", null, null);
        size.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        size.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, NBT, "tagMap", "Ljava/util/HashMap;"));
        size.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/util/HashMap", "size", "()I", false));
        size.instructions.add(new InsnNode(Opcodes.IRETURN));
        copy.methods.add(size);
        check(Members.patch(copy, game) == 1, "the field was not renamed");
        check(copy.fields.get(0).name.equals("f_94231650") && copy.fields.get(0).desc.equals("Ljava/util/Map;"),
                "field " + copy.fields.get(0).name);
        check(ops(size).equals(Arrays.asList("ALOAD", "GETFIELD f_94231650", "CHECKCAST java/util/HashMap", "INVOKEVIRTUAL size",
                "IRETURN")), "reads " + ops(size));
        String material = "net/minecraft/unmapped/C_74597326";
        ClassNode gameEnum = node(material, Opcodes.ACC_ENUM);
        gameEnum.methods.add(new MethodNode(Opcodes.ACC_PRIVATE, "<init>", "(Ljava/lang/String;IIIFI)V", null, null));
        ClassNode copyEnum = node(material, Opcodes.ACC_ENUM);
        copyEnum.methods.add(new MethodNode(Opcodes.ACC_PRIVATE, "<init>", "(Ljava/lang/String;ILjava/lang/String;IIIFI)V",
                null, null));
        check(Members.patch(copyEnum, gameEnum) == 1, "the enum constructor was not added");
        MethodNode added = copyEnum.methods.get(1);
        check(added.desc.equals("(Ljava/lang/String;IIIFI)V") && ops(added).equals(Arrays.asList("ALOAD", "ALOAD", "ILOAD",
                "ALOAD", "ILOAD", "ILOAD", "ILOAD", "FLOAD", "ILOAD", "INVOKESPECIAL <init>", "RETURN")),
                "constructor " + ops(added));
    }

    public static void testItemNbtsStackAndIdResolversTestTakeTheGamesForm() {
        ClassNode copy = node("net/minecraft/unmapped/C_34859172", 0);
        MethodNode held = new MethodNode(Opcodes.ACC_PUBLIC, "m_52625690", "(Ljava/lang/Object;)V", null, null);
        LabelNode skip = new LabelNode();
        held.instructions.add(new TypeInsnNode(Opcodes.NEW, STACK));
        held.instructions.add(new InsnNode(Opcodes.DUP));
        held.instructions.add(new InsnNode(Opcodes.ICONST_1));
        held.instructions.add(new InsnNode(Opcodes.ICONST_2));
        held.instructions.add(new InsnNode(Opcodes.ICONST_3));
        held.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        held.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, STACK, "<init>", "(IIIL" + NBT + ";)V", false));
        held.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, STACK, "m_23235460", "()L" + ITEM + ";", false));
        held.instructions.add(new TypeInsnNode(Opcodes.INSTANCEOF, "net/minecraft/unmapped/C_71827890"));
        held.instructions.add(new JumpInsnNode(Opcodes.IFEQ, skip));
        held.instructions.add(skip);
        held.instructions.add(new InsnNode(Opcodes.RETURN));
        held.maxLocals = 2;
        copy.methods.add(held);
        ClassNode game = node(copy.name, 0);
        MethodNode original = new MethodNode(Opcodes.ACC_PUBLIC, "m_52625690", held.desc, null, null);
        LabelNode gameSkip = new LabelNode();
        original.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        original.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, STACK, "f_59294634", "I"));
        original.instructions.add(new IntInsnNode(Opcodes.SIPUSH, 256));
        original.instructions.add(new JumpInsnNode(Opcodes.IF_ICMPGE, gameSkip));
        original.instructions.add(gameSkip);
        original.instructions.add(new InsnNode(Opcodes.RETURN));
        game.methods.add(original);
        check(GameCalls.patch(copy, game) == 2, "the stack and the test were not both rewritten");
        check(ops(held).equals(Arrays.asList("NEW", "DUP", "ICONST_1", "ICONST_2", "ICONST_3", "ACONST_NULL", "ASTORE",
                "INVOKESPECIAL <init>", "DUP", "ALOAD", "PUTFIELD itemData", "GETFIELD f_59294634", "SIPUSH",
                "IF_ICMPGE", "RETURN")), "code " + ops(held));
    }

    public static void testAForgeFurnacesOutputCountAddsTheGamesOne() {
        ClassNode game = node(FurnaceCounts.FURNACE, 0);
        game.methods.add(smelt(false));
        ClassNode copy = node(FurnaceCounts.FURNACE, 0);
        MethodNode smelt = smelt(true);
        copy.methods.add(smelt);
        check(FurnaceCounts.patch(copy, game) == 1, "the output count was not rewritten");
        check(ops(smelt).equals(Arrays.asList("INVOKEVIRTUAL m_22042144", "ASTORE", "ALOAD", "DUP",
                "GETFIELD f_60602012", "ICONST_1", "IADD", "PUTFIELD f_60602012", "RETURN")), "code " + ops(smelt));
        check(FurnaceCounts.patch(copy, game) == 0, "the game's form was rewritten again");
    }

    /** A smelt that stores the result in local 1 and adds one, or the result's count, to the output. */
    private static MethodNode smelt(boolean forge) {
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, "m_33368128", "()V", null, null);
        String count = "f_60602012";
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/unmapped/C_13858042",
                "m_22042144", "(I)L" + STACK + ";", false));
        method.instructions.add(new VarInsnNode(Opcodes.ASTORE, 1));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
        method.instructions.add(new InsnNode(Opcodes.DUP));
        method.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, STACK, count, "I"));
        if (forge) {
            method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
            method.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, STACK, count, "I"));
        } else {
            method.instructions.add(new InsnNode(Opcodes.ICONST_1));
        }
        method.instructions.add(new InsnNode(Opcodes.IADD));
        method.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, STACK, count, "I"));
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        return method;
    }

    public static void testAClassicTextureBinderNamesItsAtlasSpriteAndMeasuresIt() {
        ClassNode binder = node("ModTextureStatic", 0);
        binder.superName = ClassicTextures.BINDER;
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        for (int pname : new int[] {4096, 4097, 4098}) {
            init.instructions.add(new IntInsnNode(Opcodes.SIPUSH, 3553));
            init.instructions.add(new InsnNode(Opcodes.ICONST_0));
            init.instructions.add(new IntInsnNode(Opcodes.SIPUSH, pname));
            init.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "org/lwjgl/opengl/GL11",
                    "glGetTexLevelParameteri", "(III)I", false));
            init.instructions.add(new InsnNode(Opcodes.POP));
        }
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        binder.methods.add(init);
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        binder.accept(writer);
        byte[] bytes = writer.toByteArray();
        check(ClassicTextures.applies(bytes), "a binder subclass was not seen");
        ClassNode out = new ClassNode();
        new org.objectweb.asm.ClassReader(ClassicTextures.patch(bytes)).accept(out, 0);
        check(out.interfaces.contains("net/modificationstation/stationapi/api/client/texture/binder/"
                + "StaticReferenceProvider"), "interfaces " + out.interfaces);
        List<String> code = ops(out.methods.get(0));
        check(code.subList(0, 10).equals(Arrays.asList("SIPUSH", "ICONST_0", "SIPUSH", "ALOAD", "INVOKESTATIC level",
                "POP", "SIPUSH", "ICONST_0", "SIPUSH", "ALOAD")) && code.get(14).equals("SIPUSH")
                && code.get(15).equals("INVOKESTATIC glGetTexLevelParameteri"), "measures " + code);
        check(ops(out.methods.get(1)).equals(Arrays.asList("ALOAD", "INVOKESTATIC sprite",
                "CHECKCAST net/modificationstation/stationapi/api/client/texture/atlas/Atlas$Sprite", "ARETURN")),
                "reference " + ops(out.methods.get(1)));
        writer = new org.objectweb.asm.ClassWriter(0);
        out.accept(writer);
        check(ClassicTextures.patch(writer.toByteArray()) == null, "a binder naming its sprite was patched again");
        ClassNode manager = node(ClassicTextures.MANAGER, 0);
        MethodNode add = new MethodNode(Opcodes.ACC_PUBLIC, "m_15195964", "(L" + ClassicTextures.BINDER + ";)V", null,
                null);
        add.instructions.add(new InsnNode(Opcodes.RETURN));
        manager.methods.add(add);
        writer = new org.objectweb.asm.ClassWriter(0);
        manager.accept(writer);
        ClassNode guarded = new ClassNode();
        new org.objectweb.asm.ClassReader(ClassicTextures.patchManager(writer.toByteArray())).accept(guarded, 0);
        check(ops(guarded.methods.get(0)).equals(Arrays.asList("ALOAD", "INVOKESTATIC placed", "IFNE", "RETURN",
                "RETURN")), "adding " + ops(guarded.methods.get(0)));
    }

    public static void testAPathStationApiCannotNameIsAskedAsOneItDoesNotHold() {
        ClassNode pack = node("net/minecraft/unmapped/C_55615542", 0);
        MethodNode stream = new MethodNode(Opcodes.ACC_PUBLIC, "m_26802260", "(Ljava/lang/String;)Ljava/io/InputStream;",
                null, null);
        stream.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        stream.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        stream.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        stream.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, pack.name,
                "handler$zna001$station-resource-loader-v0$stationapi_getFromResourceManager",
                "(Ljava/lang/String;Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V", false));
        stream.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        stream.instructions.add(new InsnNode(Opcodes.ARETURN));
        pack.methods.add(stream);
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        pack.accept(writer);
        ClassNode out = new ClassNode();
        new org.objectweb.asm.ClassReader(ResourceNames.patch(writer.toByteArray())).accept(out, 0);
        check(ops(out.methods.get(0)).equals(Arrays.asList("ALOAD", "ALOAD", "ACONST_NULL", "SWAP", "INVOKESTATIC named",
                "SWAP", "INVOKESPECIAL handler$zna001$station-resource-loader-v0$stationapi_getFromResourceManager",
                "ACONST_NULL", "ARETURN")), "asks " + ops(out.methods.get(0)));
        check(ResourceNames.named("lazuria") == "lazuria", "a path without a slash was changed");
    }

    private static ClassNode node(String name, int access) {
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC | access, name, null, "java/lang/Object", null);
        return node;
    }

    /** Opcode names, with the member name for calls and field accesses and the type for casts. */
    private static List<String> ops(MethodNode method) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode insn : method.instructions) {
            if (insn.getOpcode() < 0) {
                continue;
            }
            String op = NAMES.get(insn.getOpcode());
            if (insn instanceof MethodInsnNode) {
                op += " " + ((MethodInsnNode) insn).name;
            } else if (insn instanceof FieldInsnNode) {
                op += " " + ((FieldInsnNode) insn).name;
            } else if (insn.getOpcode() == Opcodes.CHECKCAST) {
                op += " " + ((TypeInsnNode) insn).desc;
            }
            out.add(op);
        }
        return out;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
