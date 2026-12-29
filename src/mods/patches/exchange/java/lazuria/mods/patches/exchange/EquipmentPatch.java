package lazuria.mods.patches.exchange;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import lazuria.api.AdapterContext;
import lazuria.mods.patches.HostedMod;
import lazuria.mods.patches.PersonalFields;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Classic Equivalent Exchange keeps one set of controls and one copy of every charged tool. */
public final class EquipmentPatch extends HostedMod implements Opcodes {
    private static final String SHA = "4da22f6a90bd81de27bcbdaa4fb6a5c2d17d7f1a0bd8f22819a6f198bdaf340c";
    private static final String MOD = "mod_EE";
    private static final Set<String> ITEMS = new HashSet<>(Arrays.asList(
            "ItemAttractionRing", "ItemCatalystStone", "ItemDarkAxe", "ItemDarkHammer", "ItemDarkHoe",
            "ItemDarkPickaxe", "ItemDarkShears", "ItemDarkSpade", "ItemDarkSword",
            "ItemEternalDensity", "ItemEvertide", "ItemGrimarchRing", "ItemHarvestRing", "ItemHyperCatalyst",
            "ItemHyperkineticLens", "ItemIgnitionRing", "ItemPhilosopherStone",
            "ItemSoulStone", "ItemSwiftWolfRing", "ItemVolcanite", "ItemWatchOfTime"));

    @Override
    public String id() {
        return "mod-patch.classic-equipment";
    }

    @Override
    public void configure(AdapterContext context) {
        Set<String> classes = new HashSet<>(ITEMS);
        classes.add(MOD);
        classes.add("BlockHarvestland");
        patch(context, SHA, node -> {
            if (node.name.equals(MOD) && !repair(node)) {
                return false;
            }
            return PersonalFields.split(node, context.mappings(), EquipmentPatch::personal);
        }, classes.toArray(new String[0]));
    }

    static boolean personal(String owner, String name) {
        if (owner.equals(MOD)) {
            return name.matches("regenArmorCounter|timeShift|chargeItem|releaseCharge|toggleActive|currentItem|lastItem"
                    + "|(left|right)(ClickWait|MouseClick|MouseDown)");
        }
        return ITEMS.contains(owner) && name.matches("itemEquipped|itemOut|ignoreFirst(Charge|Release|LeftClick|RightClick|Toggle)"
                + "|chargeHeld|chargeLevel|chargeMax|itemCharging|delayBreak2?|delayTick2?|dontBreak2?|blockCount"
                + "|tick|lastPlayTick|tickCount|shotCount|arrowBarrage|cool[Dd]own|counter|costCounter1?|soundCounter"
                + "|extendMode|lastDomBlock|lastDomBlockMeta|blockMeta|domBlock|leafBlockHit|inWater|inLava|walkOn|speedUp"
                + "|(attraction|density|harvest|ignition|healing|interdiction|flying)Active");
    }

    /**
     * The side split already repeats the unconditional equipment check. Move the hook's independent
     * armour repair tail there too. Calling the whole hook would poll the host mouse for every guest.
     */
    static boolean repair(ClassNode node) {
        MethodNode tick = null;
        MethodNode equipment = null;
        for (MethodNode m : node.methods) {
            if (m.name.equals("OnTickInGame") && m.desc.startsWith("(L") && m.desc.endsWith(";)Z")) {
                tick = m;
            }
            if (m.name.equals("doEquipmentResetCheck") && m.desc.equals("()V") && (m.access & ACC_STATIC) != 0) {
                equipment = m;
            }
        }
        if (tick == null || equipment == null || !tick.tryCatchBlocks.isEmpty()) {
            return false;
        }
        AbstractInsnNode first = tick.instructions.getFirst();
        while (first != null && first.getOpcode() < 0) {
            first = first.getNext();
        }
        if (!(first instanceof MethodInsnNode) || !((MethodInsnNode) first).name.equals(equipment.name)) {
            return false;
        }
        AbstractInsnNode tail = first;
        while (tail != null && !(tail.getOpcode() == GETSTATIC && ((FieldInsnNode) tail).name.equals("regenArmorCounter"))) {
            tail = tail.getNext();
        }
        if (tail == null) {
            return false;
        }
        String game = Type.getArgumentTypes(tick.desc)[0].getDescriptor();
        // The tail only reads local 1 (the game) and its own loop variable. Keep the same slot numbers.
        String desc = "(L" + node.name + ";" + game + ")Z";
        MethodNode part = new MethodNode(ACC_PRIVATE | ACC_STATIC, "lazuria$repair", desc, null, null);
        while (tail != null) {
            AbstractInsnNode next = tail.getNext();
            tick.instructions.remove(tail);
            part.instructions.add(tail);
            tail = next;
        }
        tick.localVariables = null;
        tick.instructions.add(new InsnNode(ICONST_1));
        tick.instructions.add(new InsnNode(IRETURN));
        node.methods.add(part);
        InsnList call = new InsnList();
        call.add(new InsnNode(ACONST_NULL));
        call.add(new MethodInsnNode(INVOKESTATIC, "ModLoader", "getMinecraftInstance", "()" + game, false));
        call.add(new MethodInsnNode(INVOKESTATIC, node.name, part.name, desc, false));
        call.add(new InsnNode(POP));
        equipment.instructions.insert(call);
        return true;
    }
}
