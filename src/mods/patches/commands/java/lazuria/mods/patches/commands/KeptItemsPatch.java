package lazuria.mods.patches.commands;

import java.util.Collections;
import lazuria.api.AdapterContext;
import lazuria.api.ClassTransform;
import lazuria.mods.patches.GuestMessages;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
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

/**
 * Single Player Commands saves a death in an ownerless inventory until the replacement player's setup. A guest's is the
 * host's to keep and to give back ({@code KeptBag}, rule {@code players.kept-things}): the mod's death code fills it, and its
 * code for a new player finds none.
 */
public final class KeptItemsPatch extends HostedMod implements Opcodes {
    private static final String BAG = "lazuria/multiplayer/game/guest/KeptBag";

    @Override
    public String id() {
        return "mod-patch.kept-items";
    }

    @Override
    public void configure(AdapterContext context) {
        if (!GuestMessages.plays(context, CommandFilesPatch.BASE)
                || context.environment().property("host.mode", "off").equals("off")) {
            return;
        }
        patch(context, CommandFilesPatch.BASE, KeptItemsPatch::separate, "PlayerHelper");
        String player = context.mappings().mapClass("official", "dc");
        context.transforms().register("death-inventory", ClassTransform.Phase.PATCH, 1, ClassTransform.Scope.GAME,
                Collections.singletonList(player), (name, bytes) -> {
                    ClassNode node = new ClassNode();
                    new ClassReader(bytes).accept(node, 0);
                    if (!separate(node)) {
                        return missed(context.diagnostics(), "death-inventory", name);
                    }
                    ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                    node.accept(out);
                    return out.toByteArray();
                });
    }

    static boolean separate(ClassNode node) {
        String ep = node.fields.stream().filter(f -> f.name.equals("ep")).map(f -> f.desc).findFirst().orElse(null);
        int changed = 0;
        for (MethodNode method : node.methods) {
            if ((method.access & ACC_STATIC) != 0) {
                continue;
            }
            for (AbstractInsnNode i : method.instructions.toArray()) {
                if (!(i instanceof FieldInsnNode)) {
                    continue;
                }
                FieldInsnNode f = (FieldInsnNode) i;
                if (!f.owner.equals("PlayerHelper") || !f.name.equals("INV_BEFORE_DEATH")) {
                    continue;
                }
                InsnList own = new InsnList();
                own.add(new VarInsnNode(ALOAD, 0));
                if (node.name.equals("PlayerHelper")) {
                    own.add(new FieldInsnNode(GETFIELD, node.name, "ep", ep));
                }
                boolean put = f.getOpcode() == PUTSTATIC;
                if (put) {
                    own.add(new FieldInsnNode(GETSTATIC, f.owner, f.name, f.desc));
                }
                String action = put ? "put" : node.name.equals("PlayerHelper") ? "emptied" : "filled";
                own.add(new MethodInsnNode(INVOKESTATIC, BAG, action,
                        "(Ljava/lang/Object;Ljava/lang/Object;" + (put ? "Ljava/lang/Object;" : "") + ")Ljava/lang/Object;", false));
                own.add(new TypeInsnNode(CHECKCAST, Type.getType(f.desc).getInternalName()));
                if (put) {
                    method.instructions.insertBefore(i, own);
                } else {
                    method.instructions.insert(i, own);
                }
                changed++;
            }
        }
        return changed != 0;
    }
}
