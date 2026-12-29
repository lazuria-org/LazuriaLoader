package lazuria.mods.patches.teleporter;

import java.util.Map;
import java.util.WeakHashMap;
import lazuria.api.AdapterContext;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** TF2's pads count contacts and lock the traveller who just arrived out of the return journey. */
public final class TravellerPatch extends HostedMod {
    private static final String SHA = "6a4eb25c01f9d55ece2b532a5961081cc053d87f9b35a705b3086d39a9cf9205";
    private static final String BLOCK = "BlockTF2Teleporter";
    private static final String TILE = "TileEntityTF2Teleporter";
    private static final String SELF = "lazuria/mods/patches/teleporter/TravellerPatch";
    private static final Map<Object, Pads> WORLDS = new WeakHashMap<>();

    @Override
    public String id() {
        return "mod-patch.teleporter-travellers";
    }

    @Override
    public void configure(AdapterContext context) {
        String collision = context.mappings().mapDescriptor("official", "(Lfd;IIILsn;)V");
        String display = context.mappings().mapDescriptor("official", "(Lfd;IIILjava/util/Random;)V");
        patch(context, SHA, node -> separate(node, collision, display), BLOCK, TILE);
    }

    private static final class Pads {
        int displays;
        final Map<Object, Wait> waits = new WeakHashMap<>();
    }

    public static final class Wait {
        public int standOnCount;
        public boolean playerMoved;
        int last;
    }

    public static void displayed(Object world) {
        WORLDS.computeIfAbsent(world, w -> new Pads()).displays++;
    }

    /** The original reset comes after eleven display calls with no contact, even for a linked pair. */
    public static Wait touch(Object world, Object entity) {
        Pads pads = WORLDS.computeIfAbsent(world, w -> new Pads());
        Wait wait = pads.waits.computeIfAbsent(entity, e -> new Wait());
        if (pads.displays - wait.last > 10) {
            wait.standOnCount = 0;
            wait.playerMoved = true;
        }
        wait.last = pads.displays;
        return wait;
    }

    static boolean separate(ClassNode node, String collision, String display) {
        int changed = 0;
        for (MethodNode m : node.methods) {
            if ((m.access & Opcodes.ACC_STATIC) != 0) {
                continue;
            }
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (!(i instanceof FieldInsnNode) || !((FieldInsnNode) i).owner.equals(BLOCK)) {
                    continue;
                }
                FieldInsnNode f = (FieldInsnNode) i;
                boolean put = f.getOpcode() == Opcodes.PUTSTATIC;
                InsnList call = new InsnList();
                if (node.name.equals(BLOCK) && m.desc.equals(display) && put && f.name.equals("reset")) {
                    call.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "displayed", "(Ljava/lang/Object;)V", false));
                    m.instructions.insert(i, call);
                    changed++;
                } else if (m.desc.equals(collision) && (node.name.equals(BLOCK) || m.name.equals("teleportEntity"))
                        && (f.name.equals("standOnCount") || f.name.equals("playerMoved"))) {
                    call.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    call.add(new VarInsnNode(Opcodes.ALOAD, 5));
                    call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "touch",
                            "(Ljava/lang/Object;Ljava/lang/Object;)L" + SELF + "$Wait;", false));
                    if (put) {
                        call.add(new InsnNode(Opcodes.SWAP));
                    }
                    m.instructions.insertBefore(i, call);
                    f.owner = SELF + "$Wait";
                    f.setOpcode(put ? Opcodes.PUTFIELD : Opcodes.GETFIELD);
                    changed++;
                }
            }
        }
        return changed == (node.name.equals(BLOCK) ? 5 : 2);
    }
}
