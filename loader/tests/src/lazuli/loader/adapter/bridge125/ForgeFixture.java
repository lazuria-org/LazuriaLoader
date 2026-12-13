package lazuli.loader.adapter.bridge125;

import java.util.TreeMap;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * A Forge 1.2.5 mod written as bytecode in the 1.2.5 client's names (Java cannot name the
 * default-package game classes from Forge's package, so the fixture is not compiled from source).
 */
final class ForgeFixture {
    static final String MOD = "mod_LazuliForge";

    private ForgeFixture() {
    }

    /**
     * {@code mod_LazuliForge extends forge/NetworkMod}: {@code load()} checks the Forge version, reads
     * its configuration (the file named by {@code lazuli.test.config}), takes a block id that does not
     * fit Beta, writes the file back, builds the fixture's ruby block with that id and registers it in
     * the ore dictionary. {@code draw()} ends a 1.2.5 tesselation, a member Beta declares differently.
     */
    static TreeMap<String, byte[]> mod() {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, MOD, null, "forge/NetworkMod", null);
        w.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "block", "Lpb;", null, null).visitEnd();
        MethodVisitor init = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "forge/NetworkMod", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        MethodVisitor version = w.visitMethod(Opcodes.ACC_PUBLIC, "getVersion", "()Ljava/lang/String;", null, null);
        version.visitLdcInsn("1");
        version.visitInsn(Opcodes.ARETURN);
        version.visitMaxs(0, 0);
        load(w.visitMethod(Opcodes.ACC_PUBLIC, "load", "()V", null, null));
        MethodVisitor draw = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "draw", "()I", null, null);
        draw.visitFieldInsn(Opcodes.GETSTATIC, "adz", "a", "Ladz;");
        draw.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "adz", "a", "()I", false);
        draw.visitInsn(Opcodes.IRETURN);
        draw.visitMaxs(0, 0);
        w.visitEnd();
        TreeMap<String, byte[]> out = new TreeMap<>();
        out.put(MOD + ".class", w.toByteArray());
        return out;
    }

    private static void load(MethodVisitor m) {
        m.visitLdcInsn("LazuliForge");
        m.visitInsn(Opcodes.ICONST_3);
        m.visitInsn(Opcodes.ICONST_3);
        m.visitIntInsn(Opcodes.BIPUSH, 8);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "forge/MinecraftForge", "versionDetect", "(Ljava/lang/String;III)V",
                false);
        m.visitTypeInsn(Opcodes.NEW, "forge/Configuration");
        m.visitInsn(Opcodes.DUP);
        m.visitTypeInsn(Opcodes.NEW, "java/io/File");
        m.visitInsn(Opcodes.DUP);
        m.visitLdcInsn("lazuli.test.config");
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/System", "getProperty", "(Ljava/lang/String;)Ljava/lang/String;",
                false);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/io/File", "<init>", "(Ljava/lang/String;)V", false);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "forge/Configuration", "<init>", "(Ljava/io/File;)V", false);
        m.visitVarInsn(Opcodes.ASTORE, 1);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "forge/Configuration", "load", "()V", false);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitLdcInsn("copperBlock");
        m.visitIntInsn(Opcodes.SIPUSH, 300);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "forge/Configuration", "getOrCreateBlockIdProperty",
                "(Ljava/lang/String;I)Lforge/Property;", false);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "forge/Property", "getInt", "()I", false);
        m.visitVarInsn(Opcodes.ISTORE, 2);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitLdcInsn("glow");
        m.visitLdcInsn("general");
        m.visitInsn(Opcodes.ICONST_1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "forge/Configuration", "getOrCreateBooleanProperty",
                "(Ljava/lang/String;Ljava/lang/String;Z)Lforge/Property;", false);
        m.visitInsn(Opcodes.POP);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "forge/Configuration", "save", "()V", false);
        m.visitTypeInsn(Opcodes.NEW, "LazuliRubyBlock");
        m.visitInsn(Opcodes.DUP);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "LazuliRubyBlock", "<init>", "(I)V", false);
        m.visitFieldInsn(Opcodes.PUTSTATIC, MOD, "block", "Lpb;");
        m.visitLdcInsn("blockCopper");
        m.visitTypeInsn(Opcodes.NEW, "aan");
        m.visitInsn(Opcodes.DUP);
        m.visitFieldInsn(Opcodes.GETSTATIC, MOD, "block", "Lpb;");
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "aan", "<init>", "(Lpb;)V", false);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "forge/MinecraftForge", "registerOre", "(Ljava/lang/String;Laan;)V",
                false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
    }

    /**
     * {@code HookBlock extends pb} overriding Forge's {@code getBlockDropped}, which Beta never calls,
     * and {@code addCreativeItems}, which calls its parent's.
     */
    static TreeMap<String, byte[]> hook() {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "HookBlock", null, "pb", null);
        MethodVisitor drops = w.visitMethod(Opcodes.ACC_PUBLIC, "getBlockDropped", "(Lxd;IIIII)Ljava/util/ArrayList;",
                null, null);
        drops.visitInsn(Opcodes.ACONST_NULL);
        drops.visitInsn(Opcodes.ARETURN);
        drops.visitMaxs(0, 0);
        MethodVisitor creative = w.visitMethod(Opcodes.ACC_PUBLIC, "addCreativeItems", "(Ljava/util/ArrayList;)V", null,
                null);
        creative.visitVarInsn(Opcodes.ALOAD, 0);
        creative.visitVarInsn(Opcodes.ALOAD, 1);
        creative.visitMethodInsn(Opcodes.INVOKESPECIAL, "pb", "addCreativeItems", "(Ljava/util/ArrayList;)V", false);
        creative.visitInsn(Opcodes.RETURN);
        creative.visitMaxs(0, 0);
        w.visitEnd();
        TreeMap<String, byte[]> out = new TreeMap<>();
        out.put("HookBlock.class", w.toByteArray());
        return out;
    }

    /**
     * {@code PlainMenu extends dd} (1.2.5's {@code Container}): {@code merge} calls the 1.2.5-only
     * {@code mergeItemStack}, {@code open} calls {@code openChest()} on an {@code IInventory}; {@code PlainChest} implements it.
     */
    static TreeMap<String, byte[]> menu() {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "PlainMenu", null, "dd", null);
        MethodVisitor merge = w.visitMethod(Opcodes.ACC_PUBLIC, "merge", "(Laan;)Z", null, null);
        merge.visitVarInsn(Opcodes.ALOAD, 0);
        merge.visitVarInsn(Opcodes.ALOAD, 1);
        merge.visitInsn(Opcodes.ICONST_0);
        merge.visitIntInsn(Opcodes.BIPUSH, 27);
        merge.visitInsn(Opcodes.ICONST_0);
        merge.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "PlainMenu", "a", "(Laan;IIZ)Z", false);
        merge.visitInsn(Opcodes.IRETURN);
        merge.visitMaxs(0, 0);
        MethodVisitor open = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "open", "(Lio;)V", null, null);
        open.visitVarInsn(Opcodes.ALOAD, 0);
        open.visitMethodInsn(Opcodes.INVOKEINTERFACE, "io", "e", "()V", true);
        open.visitInsn(Opcodes.RETURN);
        open.visitMaxs(0, 0);
        w.visitEnd();
        TreeMap<String, byte[]> out = new TreeMap<>();
        out.put("PlainMenu.class", w.toByteArray());
        ClassWriter chest = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        chest.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "PlainChest", null, "java/lang/Object",
                new String[] {"io"});
        MethodVisitor opened = chest.visitMethod(Opcodes.ACC_PUBLIC, "e", "()V", null, null);
        opened.visitInsn(Opcodes.RETURN);
        opened.visitMaxs(0, 0);
        chest.visitEnd();
        out.put("PlainChest.class", chest.toByteArray());
        return out;
    }
    /**
     * {@code TagUser.use(stack, compound)}: the 1.2.5 item stack tag members, the tag field, an NBT
     * copy and the compressed byte array round trip, each once.
     */
    static TreeMap<String, byte[]> tags() {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "TagUser", null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "use", "(Laan;Lady;)V", null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "aan", "n", "()Z", false);
        m.visitInsn(Opcodes.POP);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "aan", "o", "()Lady;", false);
        m.visitInsn(Opcodes.POP);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "aan", "d", "(Lady;)V", false);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "aan", "a", "(Lady;)Laan;", false);
        m.visitInsn(Opcodes.POP);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, "aan", "d", "Lady;");
        m.visitInsn(Opcodes.POP);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitFieldInsn(Opcodes.PUTFIELD, "aan", "d", "Lady;");
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "ady", "b", "()Lgh;", false);
        m.visitInsn(Opcodes.POP);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "at", "a", "(Lady;)[B", false);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "at", "a", "([B)Lady;", false);
        m.visitInsn(Opcodes.POP);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        w.visitEnd();
        TreeMap<String, byte[]> out = new TreeMap<>();
        out.put("TagUser.class", w.toByteArray());
        return out;
    }

    /**
     * {@code TexItem extends Item implements ITextureProvider}, drawn from {@code /tex.png}, and
     * {@code TexUser}, which asks a block or item for its texture file and sets an item's.
     */
    static TreeMap<String, byte[]> textures() {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "TexItem", null, "yr", new String[] {"forge/ITextureProvider"});
        MethodVisitor init = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(I)V", null, null);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitVarInsn(Opcodes.ILOAD, 1);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "yr", "<init>", "(I)V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        MethodVisitor file = w.visitMethod(Opcodes.ACC_PUBLIC, "getTextureFile", "()Ljava/lang/String;", null, null);
        file.visitLdcInsn("/tex.png");
        file.visitInsn(Opcodes.ARETURN);
        file.visitMaxs(0, 0);
        w.visitEnd();
        TreeMap<String, byte[]> out = new TreeMap<>();
        out.put("TexItem.class", w.toByteArray());
        ClassWriter u = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        u.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "TexUser", null, "java/lang/Object", null);
        MethodVisitor item = u.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "item", "(Lyr;)Ljava/lang/String;",
                null, null);
        item.visitVarInsn(Opcodes.ALOAD, 0);
        item.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "yr", "getTextureFile", "()Ljava/lang/String;", false);
        item.visitInsn(Opcodes.ARETURN);
        item.visitMaxs(0, 0);
        MethodVisitor block = u.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "block", "(Lpb;)Ljava/lang/String;",
                null, null);
        block.visitVarInsn(Opcodes.ALOAD, 0);
        block.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "pb", "getTextureFile", "()Ljava/lang/String;", false);
        block.visitInsn(Opcodes.ARETURN);
        block.visitMaxs(0, 0);
        MethodVisitor set = u.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "set", "(Lyr;Ljava/lang/String;)V",
                null, null);
        set.visitVarInsn(Opcodes.ALOAD, 0);
        set.visitVarInsn(Opcodes.ALOAD, 1);
        set.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "yr", "setTextureFile", "(Ljava/lang/String;)V", false);
        set.visitInsn(Opcodes.RETURN);
        set.visitMaxs(0, 0);
        u.visitEnd();
        out.put("TexUser.class", u.toByteArray());
        return out;
    }

    /**
     * {@code ModelMod extends BaseMod}: draws its block model in the world (answering {@code true})
     * and keeps the metadata of the last item it drew in {@code drawn}.
     */
    static TreeMap<String, byte[]> models() {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "ModelMod", null, "BaseMod", null);
        w.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "drawn", "I", null, null).visitEnd();
        MethodVisitor init = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "BaseMod", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        MethodVisitor version = w.visitMethod(Opcodes.ACC_PUBLIC, "getVersion", "()Ljava/lang/String;", null, null);
        version.visitLdcInsn("1");
        version.visitInsn(Opcodes.ARETURN);
        version.visitMaxs(0, 0);
        MethodVisitor load = w.visitMethod(Opcodes.ACC_PUBLIC, "load", "()V", null, null);
        load.visitInsn(Opcodes.RETURN);
        load.visitMaxs(0, 0);
        MethodVisitor world = w.visitMethod(Opcodes.ACC_PUBLIC, "renderWorldBlock", "(Lvl;Lali;IIILpb;I)Z", null, null);
        world.visitInsn(Opcodes.ICONST_1);
        world.visitInsn(Opcodes.IRETURN);
        world.visitMaxs(0, 0);
        MethodVisitor inv = w.visitMethod(Opcodes.ACC_PUBLIC, "renderInvBlock", "(Lvl;Lpb;II)V", null, null);
        inv.visitVarInsn(Opcodes.ILOAD, 3);
        inv.visitFieldInsn(Opcodes.PUTSTATIC, "ModelMod", "drawn", "I");
        inv.visitInsn(Opcodes.RETURN);
        inv.visitMaxs(0, 0);
        w.visitEnd();
        TreeMap<String, byte[]> out = new TreeMap<>();
        out.put("ModelMod.class", w.toByteArray());
        return out;
    }
}
