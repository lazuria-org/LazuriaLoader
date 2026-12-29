package lazuria.mods.patches.portal;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BiPredicate;
import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.GuestMessages;
import lazuria.mods.patches.HostedMod;
import lazuria.mods.patches.PersonalFields;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A faith plate locks the movement keys of its own client while the player is in the air. */
public final class PlatePatch extends HostedMod implements Opcodes {
    private static final String SHA = "7bfb5fd3153d67a3d0e0a6e16944f249a1adc73ebdb1e87a06cd8b37dcb1b256";
    private static final String OVERLAY = "b006a1bbaea13ae2de91c7538624fb6761f139cc4d7dbfb0beeabe0b2d94fb36";
    private static final String SELF = "lazuria/mods/patches/portal/PlatePatch";
    private static final Set<Object> GUESTS = Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());

    @Override
    public String id() {
        return "mod-patch.plate-keys";
    }

    @Override
    public void configure(AdapterContext context) {
        if (!GuestMessages.plays(context, SHA) || context.environment().property("host.mode", "off").equals("off")) {
            return;
        }
        context.events().on("hosting.guest-tick", -1, e -> guest(e.arg(0)));
        patch(context, SHA, n -> separate(n, context.mappings()), "Portal_TileEntityAFP");
        String version = GuestMessages.plays(context, OVERLAY) ? OVERLAY : SHA;
        patch(context, version, n -> separate(n, context.mappings()), "mod_PortalGun");
    }

    static void guest(Object player) {
        GUESTS.add(player);
    }

    public static int holdKeys(int setting, Object player) {
        return GUESTS.contains(player) ? 0 : setting;
    }

    static boolean separate(ClassNode node, Mappings names) {
        BiPredicate<String, String> launched = (o, f) -> o.equals("mod_PortalGun") && f.equals("playerAFPed");
        if (node.name.equals("Portal_TileEntityAFP")) {
            return PersonalFields.split(node, launched, (m, code) -> code.add(new VarInsnNode(ALOAD, 1)));
        }
        String game = "net/minecraft/client/Minecraft";
        int changed = 0;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("playerAFPed") && !m.name.equals("restoreKeys")) {
                continue;
            }
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() == GETSTATIC && ((FieldInsnNode) i).name.equals("lockKeyAFP")) {
                    // Both helpers hold the game in slot zero. Even restoring keys writes global bindings.
                    InsnList check = new InsnList();
                    check.add(new VarInsnNode(ALOAD, 0));
                    check.add(new FieldInsnNode(GETFIELD, names.mapClass("official", game),
                            names.mapField("official", game, "h", "Ldc;"), names.mapDescriptor("official", "Ldc;")));
                    check.add(new MethodInsnNode(INVOKESTATIC, SELF, "holdKeys", "(ILjava/lang/Object;)I", false));
                    m.instructions.insert(i, check);
                    changed++;
                }
            }
        }
        return changed == 2 && PersonalFields.split(node, names, launched);
    }
}
