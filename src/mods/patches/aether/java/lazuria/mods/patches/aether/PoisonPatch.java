package lazuria.mods.patches.aether;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;
import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A dart strikes outside its victim's tick. The antidote is used outside the tick too. */
public final class PoisonPatch extends HostedMod implements Opcodes {
    private static final String SHA = "e5262b6e8a8e06d9e97a6b93858ec239345308088b2daf6f2cd0310e196bb955";
    private static final String SELF = "lazuria/mods/patches/aether/PoisonPatch";
    private static final String POISON = "AetherPoison";
    private static final String GAME = "net/minecraft/client/Minecraft";
    private static final Map<Object, Effect> EFFECTS = new WeakHashMap<>();

    public static final class Effect {
        public int poisonTime;
        private WeakReference<Object> world = new WeakReference<>(null);

        public Object world() {
            return world.get();
        }

        public void world(Object in) {
            world = new WeakReference<>(in);
        }
    }

    public static Effect effect(Object player) {
        return EFFECTS.computeIfAbsent(player, p -> new Effect());
    }

    @Override
    public String id() {
        return "mod-patch.aether-poison";
    }

    @Override
    public void configure(AdapterContext context) {
        patch(context, SHA, n -> target(n, context.mappings()), POISON, "EntityDartPoison", "EntityPoisonNeedle");
    }

    static boolean target(ClassNode node, Mappings names) {
        String entity = names.mapClass("official", "sn");
        String hit = "(L" + entity + ";)Z";
        int changed = 0;
        MethodNode struck = node.name.equals(POISON) ? strikes(node, hit) : null;
        for (MethodNode m : node.methods) {
            boolean strike = m == struck;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (m.name.equals("onHitTarget") && m.desc.equals(hit) && i.getOpcode() == INVOKESTATIC) {
                    MethodInsnNode call = (MethodInsnNode) i;
                    if (call.owner.equals(POISON) && call.name.equals("afflictPoison")) {
                        m.instructions.insertBefore(call, new VarInsnNode(ALOAD, 1));
                        call.desc = hit;
                        changed++;
                    }
                }
                if (!node.name.equals(POISON) || m.name.startsWith("<") || !(i instanceof FieldInsnNode)) {
                    continue;
                }
                FieldInsnNode f = (FieldInsnNode) i;
                if (strike && f.getOpcode() == GETFIELD && f.owner.equals(names.mapClass("official", GAME))
                        && f.desc.equals(names.mapDescriptor("official", "Lfd;"))) {
                    m.instructions.set(i.getPrevious(), new VarInsnNode(ALOAD, 0));
                    f.owner = entity;
                    f.name = names.mapField("official", "sn", "aI", "Lfd;");
                }
                if (f.owner.equals(POISON) && (f.name.equals("poisonTime") || f.name.equals("world"))) {
                    personalize(m, f, strike, names);
                    changed++;
                }
            }
        }
        return node.name.equals(POISON) ? changed > 0 : changed == 1;
    }

    /** The method that is told whom it strikes. The mod's own stays beside it: a bucket of poison has its drinker take it. */
    private static MethodNode strikes(ClassNode node, String hit) {
        for (MethodNode m : node.methods) {
            if (m.name.equals("afflictPoison") && m.desc.equals("()Z")) {
                MethodNode own = new MethodNode(ASM9, m.access, m.name, m.desc, m.signature, null);
                m.accept(own);
                node.methods.add(own);
                m.desc = hit;
                return m;
            }
        }
        return null;
    }

    private static void personalize(MethodNode m, FieldInsnNode f, boolean strike, Mappings names) {
        InsnList select = new InsnList();
        if (strike) {
            select.add(new VarInsnNode(ALOAD, 0));
        } else {
            String game = names.mapClass("official", GAME);
            select.add(new FieldInsnNode(GETSTATIC, POISON, "mc", "L" + game + ";"));
            select.add(new FieldInsnNode(GETFIELD, game, names.mapField("official", GAME, "h", "Ldc;"),
                    names.mapDescriptor("official", "Ldc;")));
        }
        String state = SELF + "$Effect";
        select.add(new MethodInsnNode(INVOKESTATIC, SELF, "effect", "(Ljava/lang/Object;)L" + state + ";", false));
        boolean put = f.getOpcode() == PUTSTATIC;
        if (put) {
            select.add(new org.objectweb.asm.tree.InsnNode(SWAP));
        }
        m.instructions.insertBefore(f, select);
        if (f.name.equals("world")) {
            if (!put) {
                m.instructions.insert(f, new TypeInsnNode(CHECKCAST, Type.getType(f.desc).getInternalName()));
            }
            m.instructions.set(f, new MethodInsnNode(INVOKEVIRTUAL, state, "world",
                    put ? "(Ljava/lang/Object;)V" : "()Ljava/lang/Object;", false));
        } else {
            f.owner = state;
            f.setOpcode(put ? PUTFIELD : GETFIELD);
        }
    }
}
