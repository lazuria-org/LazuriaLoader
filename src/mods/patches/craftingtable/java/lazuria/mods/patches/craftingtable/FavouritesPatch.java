package lazuria.mods.patches.craftingtable;

import java.util.Map;
import java.util.WeakHashMap;
import lazuria.api.AdapterContext;
import lazuria.mods.patches.GuestMessages;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The offers are per menu. The recipes that go to the top belong to its player across menu opens. */
public final class FavouritesPatch extends HostedMod implements Opcodes {
    private static final String SHA = "42e1fa253de7ec9cd9f7f891910ffe754c7db6cf056317c91b2eb16407b7a820";
    private static final String OTHER = "2223abd9ac2029e6e52c881984f5f9a34acbbab445d54cfdf21534aba89d1333";
    private static final String SELF = "lazuria/mods/patches/craftingtable/FavouritesPatch";
    private static final Map<Object, Object[]> RECENT = new WeakHashMap<>();

    @Override
    public String id() {
        return "mod-patch.crafting-favourites";
    }

    @Override
    public void configure(AdapterContext context) {
        patch(context, GuestMessages.plays(context, OTHER) ? OTHER : SHA, FavouritesPatch::separate, CraftingTableCode.MENU);
    }

    public static synchronized Object[] recent(Object[] initial, Object player) {
        return RECENT.computeIfAbsent(player, p -> initial.clone());
    }

    static boolean separate(ClassNode node) {
        for (FieldNode f : node.fields) {
            if (f.name.equals("thePlayer")) {
                return history(node, f);
            }
        }
        return false;
    }

    /** Give the original static reorder routine its menu too. It can run after a different screen opened. */
    private static boolean history(ClassNode node, FieldNode user) {
        int calls = 0;
        int readers = 0;
        String menu = "(L" + node.name + ";";
        for (MethodNode m : node.methods) {
            boolean reorder = m.name.equals("addFavouriteRecipe");
            if (reorder) {
                if ((m.access & ACC_STATIC) == 0) {
                    return false;
                }
                m.desc = menu + m.desc.substring(1);
                m.localVariables = null;
            }
            boolean reads = false;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (reorder) {
                    shift(i, node.name);
                }
                if (i.getOpcode() == INVOKESTATIC && ((MethodInsnNode) i).name.equals("addFavouriteRecipe")) {
                    MethodInsnNode call = (MethodInsnNode) i;
                    m.instructions.insertBefore(i, new VarInsnNode(ALOAD, 0));
                    m.instructions.insertBefore(i, new InsnNode(SWAP));
                    call.desc = menu + call.desc.substring(1);
                    calls++;
                }
                if (i.getOpcode() == GETSTATIC && ((FieldInsnNode) i).name.equals("favouriteRecipes")) {
                    if (!reorder && (m.access & ACC_STATIC) != 0) {
                        return false;
                    }
                    InsnList own = new InsnList();
                    own.add(new VarInsnNode(ALOAD, 0));
                    own.add(new FieldInsnNode(GETFIELD, node.name, user.name, user.desc));
                    own.add(new MethodInsnNode(INVOKESTATIC, SELF, "recent",
                            "([Ljava/lang/Object;Ljava/lang/Object;)[Ljava/lang/Object;", false));
                    own.add(new TypeInsnNode(CHECKCAST, ((FieldInsnNode) i).desc));
                    m.instructions.insert(i, own);
                    reads = true;
                }
            }
            readers += reads ? 1 : 0;
        }
        return readers == 2 && calls == 2;
    }

    private static void shift(AbstractInsnNode i, String menu) {
        if (i instanceof VarInsnNode) {
            ((VarInsnNode) i).var++;
        } else if (i instanceof IincInsnNode) {
            ((IincInsnNode) i).var++;
        } else if (i instanceof FrameNode) {
            FrameNode frame = (FrameNode) i;
            if (frame.type == F_FULL || frame.type == F_NEW) {
                frame.local.add(0, menu);
            }
        }
    }
}
