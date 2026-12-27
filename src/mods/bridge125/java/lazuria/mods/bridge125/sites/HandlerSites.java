package lazuria.mods.bridge125.sites;

import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Era125Members;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Where Forge 1.2.5's patched game code tells the handlers mods register with {@code MinecraftForge},
 * Beta's code tells {@code api/era/ForgeEvents}, as a {@code PATCH} registered only while 1.2.5 mods
 * are installed:
 *
 * <ul>
 *   <li>{@code BucketItem.startUsing} first asks the bucket handlers
 *       ({@code registerCustomBucketHandler}) for the full bucket an empty one becomes, and answers
 *       it when one does;
 *   <li>{@code WorldChunk.unload} tells the save handlers ({@code registerSaveHandler}) that the
 *       chunk unloads, and {@code AlphaChunkStorage}'s writing and reading of a chunk's compound tell
 *       them of the compound (world loads and saves and chunk loads come through the loader's own
 *       sites {@code client.world-set}, {@code world.saved} and {@code world.chunk-loaded});
 *   <li>{@code PlayerEntity.clearItemInHand}, where a used up tool leaves the hand, tells the destroy
 *       tool handlers ({@code registerDestroyToolHandler}) of the stack once it left;
 *   <li>{@code ItemEntity.onPlayerCollision}, a player touching an item, first asks the pickup
 *       handlers ({@code registerPickupHandler}), and returns when one keeps the item on the ground; a
 *       pickup Beta made calls each mod's ModLoader {@code onItemPickup}.
 * </ul>
 */
public final class HandlerSites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private final String bucket;
    private final String use;
    private final String stack;
    private final String world;
    private final String player;
    private final String item;
    private final String chunk;
    private final String unload;
    private final String storage;
    private final String save;
    private final String load;
    private final String nbt;
    private final String clear;
    private final String dropped;
    private final String touch;
    private final String pickUp;

    public HandlerSites(Mappings mappings) {
        clear = method(mappings, U + "C_40996800", "m_59400529", "()V");
        dropped = mappings.mapClass("intermediary", U + "C_06774341");
        touch = method(mappings, U + "C_42232651", "m_37734789", "(L" + U + "C_40996800;)V");
        pickUp = method(mappings, U + "C_40996800", "m_44124769", "(L" + U + "C_42232651;I)V");
        bucket = mappings.mapClass("intermediary", U + "C_90901456");
        String useDesc = "(L" + U + "C_88708284;L" + U + "C_64041439;L" + U + "C_40996800;)L" + U + "C_88708284;";
        use = method(mappings, U + "C_98888256", "m_94551825", useDesc);
        stack = mappings.mapClass("intermediary", U + "C_88708284");
        world = mappings.mapClass("intermediary", U + "C_64041439");
        player = mappings.mapClass("intermediary", U + "C_40996800");
        item = mappings.mapClass("intermediary", U + "C_98888256");
        chunk = mappings.mapClass("intermediary", U + "C_14917579");
        unload = method(mappings, U + "C_14917579", "m_89451805", "()V");
        storage = mappings.mapClass("intermediary", U + "C_72739095");
        nbt = mappings.mapClass("intermediary", U + "C_74087615");
        save = method(mappings, U + "C_72739095", "m_58338808",
                "(L" + U + "C_14917579;L" + U + "C_64041439;L" + U + "C_74087615;)V");
        load = method(mappings, U + "C_72739095", "m_60349170",
                "(L" + U + "C_64041439;L" + U + "C_74087615;)L" + U + "C_14917579;");
    }

    private static String method(Mappings mappings, String owner, String name, String desc) {
        return mappings.mapMethod("intermediary", owner, name, desc) + mappings.mapDescriptor("intermediary", desc);
    }

    /** The runtime names of the patched classes. */
    public Set<String> targets() {
        return new java.util.HashSet<>(java.util.Arrays.asList(bucket, chunk, storage, player, dropped));
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        int version = reader.readInt(4);
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                MethodVisitor next = super.visitMethod(access, n, d, sig, ex);
                String method = n + d;
                String both = "(L" + chunk + ";L" + world + ";L" + nbt + ";)V";
                String one = "(L" + player + ";)V";
                if (name.equals(chunk) && method.equals(unload)) {
                    return call(copied(next), "chunkUnloaded", "(L" + chunk + ";)V", new int[] {0}, HEAD);
                } else if (name.equals(storage) && method.equals(save)) {
                    return call(next, "chunkSaved", both, new int[] {0, 1, 2}, HEAD);
                } else if (name.equals(storage) && method.equals(load)) {
                    return call(next, "chunkRead", both, new int[] {0, 1}, RESULT);
                } else if (name.equals(player) && method.equals(clear)) {
                    return call(call(next, "toolDestroyed", one, new int[] {0}, RETURN), "toolDestroying", one,
                            new int[] {0}, HEAD);
                }
                if (name.equals(dropped) && method.equals(touch)) {
                    return pickupFirst(next, version);
                }
                return name.equals(bucket) && method.equals(use) ? bucketFirst(next, version) : next;
            }
        }, 0);
        return writer.toByteArray();
    }

    /**
     * The unload goes over a copy of the chunk's block entities ({@code ForgeEvents.unloading}): it tells each that it
     * is removed, and a 1.2.5 machine then asks for its neighbours, which takes those told before it out of the chunk.
     */
    private static MethodVisitor copied(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                super.visitMethodInsn(opcode, owner, name, desc, itf);
                if (name.equals("values") && owner.equals("java/util/Map")) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "ForgeEvents", "unloading",
                            "(Ljava/util/Collection;)Ljava/util/Collection;", false);
                }
            }
        };
    }

    private static final int HEAD = 0;
    private static final int RESULT = 1;
    private static final int RETURN = 2;

    /**
     * Calls {@code ForgeEvents.<helper>} with the arguments at {@code locals}: at the head
     * ({@link #HEAD}), before each return of a void method ({@link #RETURN}), or before each return
     * of the object the method answers, which goes first ({@link #RESULT}).
     */
    private static MethodVisitor call(MethodVisitor next, String helper, String desc, int[] locals, int where) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitCode() {
                super.visitCode();
                if (where == HEAD) {
                    emit();
                }
            }

            @Override
            public void visitInsn(int opcode) {
                if (where == RESULT && opcode == Opcodes.ARETURN) {
                    super.visitInsn(Opcodes.DUP);
                    emit();
                } else if (where == RETURN && opcode == Opcodes.RETURN) {
                    emit();
                }
                super.visitInsn(opcode);
            }

            private void emit() {
                for (int local : locals) {
                    super.visitVarInsn(Opcodes.ALOAD, local);
                }
                super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "ForgeEvents", helper, desc, false);
            }

            @Override
            public void visitMaxs(int stackSize, int maxLocals) {
                super.visitMaxs(stackSize + 4, maxLocals);
            }
        };
    }

    /**
     * Opens with {@code if (!ForgeEvents.pickup(this, player)) return;}; a pickup Beta made tells the mods
     * ({@code ForgeEvents.pickedUp(this, player)}) before the player's {@code pickUp(item, count)}.
     */
    private MethodVisitor pickupFirst(MethodVisitor next, int version) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitCode() {
                super.visitCode();
                Label beta = new Label();
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitVarInsn(Opcodes.ALOAD, 1);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "ForgeEvents", "pickup",
                        "(L" + dropped + ";L" + player + ";)Z", false);
                super.visitJumpInsn(Opcodes.IFNE, beta);
                super.visitInsn(Opcodes.RETURN);
                super.visitLabel(beta);
                if ((version & 0xFFFF) >= Opcodes.V1_6) {
                    super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                }
            }

            @Override
            public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                if (opcode == Opcodes.INVOKEVIRTUAL && pickUp.equals(name + desc)) {
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    super.visitVarInsn(Opcodes.ALOAD, 1);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "ForgeEvents", "pickedUp",
                            "(L" + dropped + ";L" + player + ";)V", false);
                }
                super.visitMethodInsn(opcode, owner, name, desc, itf);
            }

            @Override
            public void visitMaxs(int stackSize, int locals) {
                super.visitMaxs(Math.max(stackSize, 2) + 2, locals);
            }
        };
    }

    /** Opens with {@code ItemStack filled = ForgeEvents.bucket(this, stack, world, player); if (filled != null) return filled;}. */
    private MethodVisitor bucketFirst(MethodVisitor next, int version) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitCode() {
                super.visitCode();
                Label beta = new Label();
                for (int local = 0; local <= 3; local++) {
                    super.visitVarInsn(Opcodes.ALOAD, local);
                }
                super.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "ForgeEvents", "bucket",
                        "(L" + item + ";L" + stack + ";L" + world + ";L" + player + ";)L" + stack + ";", false);
                super.visitInsn(Opcodes.DUP);
                super.visitJumpInsn(Opcodes.IFNULL, beta);
                super.visitInsn(Opcodes.ARETURN);
                super.visitLabel(beta);
                if ((version & 0xFFFF) >= Opcodes.V1_6) {
                    super.visitFrame(Opcodes.F_SAME1, 0, null, 1, new Object[] {stack});
                }
                super.visitInsn(Opcodes.POP);
            }

            @Override
            public void visitMaxs(int stackSize, int locals) {
                super.visitMaxs(Math.max(stackSize, 4), locals);
            }
        };
    }
}
