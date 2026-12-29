package lazuria.mods.stationapi.compat.textures;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import lazuria.mods.stationapi.compat.shape.ClassShape;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Where the game, the mods and StationAPI's renderer ask {@link OwnSheets} what a mod's texture file changes. */
public final class SheetSites {
    /** The game's block renderer, with StationAPI's handlers merged in, and its chunk. */
    public static final String BLOCKS = "net/minecraft/unmapped/C_03670941";
    public static final String CHUNK = "net/minecraft/unmapped/C_68333747";
    /** The game's classes that bind a texture themselves. */
    private static final String[] BINDERS = {
            "C_03140863", "C_11625250", "C_15723796", "C_16190149", "C_23014920", "C_24384787", "C_35412243",
            "C_54686545", "C_55615542", "C_62408525", "C_76575783", "C_82920792", "C_85125467", "C_85740840",
            "C_95462098", "C_96459994", "C_97866173"
    };
    private static final String REBUILD = "m_09308913";
    /** The block renderer's drawing of one block of the world. */
    private static final String BLOCK = "m_99270071";
    private static final String RENDERER = "net/modificationstation/stationapi/impl/client/arsenic/renderer/render/Arsenic";
    private static final String TEXTURES = "net/modificationstation/stationapi/api/client/texture/";
    private static final String ATLASES = TEXTURES + "AbstractTexture";
    /** StationAPI's atlases, and its renderers of a dropped or shown item and of a held one. */
    public static final Set<String> STATION = new TreeSet<>(Arrays.asList(ATLASES, RENDERER + "ItemRenderer",
            RENDERER + "OverlayRenderer"));
    private static final String HANDLERS = "net.modificationstation.stationapi.mixin.arsenic.client.block.";
    private static final String MERGED = "Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;";
    private static final String GL = "org/lwjgl/opengl/GL11";
    private static final String BIND = "glBindTexture";
    private static final byte[] NAME = BIND.getBytes(StandardCharsets.UTF_8);
    private static final String TESSELLATOR = "net/minecraft/unmapped/C_96603444";
    private static final byte[] TESSELLATOR_NAME = TESSELLATOR.getBytes(StandardCharsets.UTF_8);
    private static final String LOAD = "m_33729172";
    private static final String PLACES = SheetPlaces.class.getName().replace('.', '/');
    private static final String SELF = OwnSheets.class.getName().replace('.', '/');

    private SheetSites() {
    }

    /** The game classes that bind a texture, or may in the jar-mods' copies of them. */
    public static Set<String> binders(Set<String> replaced) {
        Set<String> targets = new TreeSet<>(replaced);
        targets.add("net/minecraft/client/Minecraft");
        for (String binder : BINDERS) {
            targets.add("net/minecraft/unmapped/" + binder);
        }
        return targets;
    }

    /** The class with each texture it binds told to {@link OwnSheets}; null when it binds none itself. */
    public static byte[] binds(byte[] bytes) {
        if (!holds(bytes, NAME)) {
            return null;
        }
        ClassNode node = read(bytes);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (node.name.equals(ClassicTextures.MANAGER) && method.name.equals(LOAD)) {
                method.instructions.insert(ask("requested", "(Ljava/lang/String;)V"));
                method.instructions.insert(new VarInsnNode(Opcodes.ALOAD, 1));
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (call(insn, GL, BIND)) {
                    method.instructions.insertBefore(insn, new InsnNode(Opcodes.DUP2));
                    method.instructions.insertBefore(insn, ask("bound", "(II)V"));
                    changed = true;
                }
            }
        }
        return changed ? write(node) : null;
    }

    private static boolean holds(byte[] bytes, byte[] name) {
        for (int at = 0; at <= bytes.length - name.length; at++) {
            int same = 0;
            while (same < name.length && bytes[at + same] == name[same]) {
                same++;
            }
            if (same == name.length) {
                return true;
            }
        }
        return false;
    }

    /** A classic mod's class with its vertices placed by {@link SheetPlaces}; null when it draws none. */
    public static byte[] vertices(byte[] bytes) {
        if (!holds(bytes, TESSELLATOR_NAME)) {
            return null;
        }
        ClassNode node = read(bytes);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && (call(insn, TESSELLATOR, "m_75942980")
                        || call(insn, TESSELLATOR, "m_51994127"))) {
                    method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, PLACES, "vertex",
                            "(Ljava/lang/Object;" + ((MethodInsnNode) insn).desc.substring(1), false));
                    changed = true;
                }
            }
        }
        return changed ? write(node) : null;
    }

    /** The chunk telling {@link OwnSheets} it starts drawing. */
    public static byte[] chunk(byte[] bytes) {
        ClassNode node = read(bytes);
        for (MethodNode method : node.methods) {
            if (method.name.equals(REBUILD) && method.desc.equals("()V")) {
                method.instructions.insert(ask("chunk", "()V"));
            }
        }
        return write(node);
    }

    /**
     * The block renderer with StationAPI's handlers leaving a mod's file alone: one that places a coordinate in the
     * atlas gives back the game's, its first argument, and one that looks the atlas sprite up does not. Each block of
     * the world starts on the game's own sheet.
     */
    public static byte[] blocks(byte[] bytes) {
        ClassNode node = read(bytes);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (method.name.equals(BLOCK) && method.desc.endsWith("III)Z")) {
                method.instructions.insert(ask("furtherSheet", "(I)V"));
                method.instructions.insert(new InsnNode(Opcodes.ICONST_0));
                changed = true;
            }
            Type back = Type.getReturnType(method.desc);
            Type[] arguments = Type.getArgumentTypes(method.desc);
            boolean value = back != Type.VOID_TYPE && arguments.length > 0 && arguments[0].equals(back);
            if (!merged(method) || !value && !looksUp(method)) {
                continue;
            }
            InsnList head = new InsnList();
            LabelNode atlas = new LabelNode();
            head.add(ask("sheet", "()Z"));
            head.add(new JumpInsnNode(Opcodes.IFEQ, atlas));
            if (value) {
                head.add(new VarInsnNode(back.getOpcode(Opcodes.ILOAD), (method.access & Opcodes.ACC_STATIC) == 0 ? 1 : 0));
            }
            head.add(new InsnNode(back.getOpcode(Opcodes.IRETURN)));
            head.add(atlas);
            ClassShape.frame(node, head, new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            method.instructions.insert(head);
            changed = true;
        }
        return changed ? write(node) : null;
    }

    /** Whether the handler looks the atlas sprite up, or works its coordinates out, for the ones that place them. */
    private static boolean looksUp(MethodNode method) {
        return method.name.contains("_capture") || method.desc.contains("Lcom/llamalad7/mixinextras/sugar/ref/");
    }

    private static boolean merged(MethodNode method) {
        List<AnnotationNode> annotations = method.visibleAnnotations;
        for (int i = 0; annotations != null && i < annotations.size(); i++) {
            AnnotationNode annotation = annotations.get(i);
            int mixin = annotation.desc.equals(MERGED) ? annotation.values.indexOf("mixin") : -1;
            if (mixin >= 0 && annotation.values.get(mixin + 1).toString().startsWith(HANDLERS)) {
                return true;
            }
        }
        return false;
    }

    /** StationAPI's atlases telling what they bind, and its renderers drawing an item from its own file. */
    public static byte[] station(String name, byte[] bytes) {
        return name.equals(ATLASES) ? binds(bytes) : items(bytes);
    }

    private static byte[] items(byte[] bytes) {
        ClassNode node = read(bytes);
        for (MethodNode method : node.methods) {
            Type[] arguments = Type.getArgumentTypes(method.desc);
            int item = 0;
            if (method.name.equals("render") || method.name.equals("renderItem3D")) {
                item = arguments.length == 2 ? 2 : 1;
            } else if (method.name.equals("renderItemOnGui") && arguments.length > 2 && arguments[2] == Type.INT_TYPE) {
                item = 3;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (item > 0 && insn.getOpcode() == Opcodes.RETURN) {
                    method.instructions.insertBefore(insn, ask("done", "()V"));
                } else if (call(insn, TEXTURES + "SpriteAtlasTexture", "bindTexture")) {
                    method.instructions.insert(insn, ask("rebind", "()V"));
                } else if (call(insn, TEXTURES + "atlas/Atlas", "getTexture")) {
                    method.instructions.insertBefore(insn, new InsnNode(Opcodes.DUP));
                    method.instructions.insertBefore(insn, ask("index", "(I)V"));
                } else if (call(insn, TEXTURES + "SpriteAtlasTexture", "getSprite")) {
                    method.instructions.insert(insn, new TypeInsnNode(Opcodes.CHECKCAST, TEXTURES + "Sprite"));
                    method.instructions.insert(insn, ask("sprite", "(Ljava/lang/Object;)Ljava/lang/Object;"));
                }
            }
            if (item > 0) {
                boolean id = item == 3;
                method.instructions.insert(ask("item", id ? "(I)V" : "(Ljava/lang/Object;)V"));
                method.instructions.insert(new VarInsnNode(id ? Opcodes.ILOAD : Opcodes.ALOAD, item));
            }
        }
        return write(node);
    }

    private static boolean call(AbstractInsnNode insn, String owner, String name) {
        return insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals(owner)
                && ((MethodInsnNode) insn).name.equals(name);
    }

    private static MethodInsnNode ask(String name, String desc) {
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
