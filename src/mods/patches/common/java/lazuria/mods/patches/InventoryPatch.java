package lazuria.mods.patches;

import java.util.Arrays;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.Mappings;
import lazuria.api.Severity;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Only count transfers need the full stack. Filters and recipe lookups may deliberately ignore tags. */
public abstract class InventoryPatch implements Adapter {
    protected static final String ERA = "lazuria/mods/bridge125/api/era/";
    protected static final String STACK = "net/minecraft/unmapped/C_88708284";
    protected static final String ITEM = "net/minecraft/unmapped/C_98888256";
    protected static final String INVENTORY = "net/minecraft/unmapped/C_43616774";

    @Override
    public int priority() {
        return 900;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    protected interface Change {
        boolean apply(ClassNode node, Mappings names);
    }

    protected final void install(AdapterContext context, String sha, String target, Change change) {
        if (!context.archives().stream().anyMatch(a -> sha.equals(a.sha256())
                && "bridge-1.2.5".equals(context.ownerOf(a)))) {
            return;
        }
        context.transforms().register(id() + "." + target.substring(target.lastIndexOf('/') + 1),
                ClassTransform.Phase.PATCH, 1, ClassTransform.Scope.MOD,
                Arrays.asList(target, "era125/" + target), (name, bytes) -> {
                    ClassNode node = new ClassNode();
                    new ClassReader(bytes).accept(node, 0);
                    if (!change.apply(node, context.mappings())) {
                        context.diagnostics().log(Severity.WARNING, name + " differs, left unchanged");
                        return null;
                    }
                    ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                    node.accept(writer);
                    return writer.toByteArray();
                });
    }

    protected final void transfers(AdapterContext context, String sha, String target, String... methods) {
        install(context, sha, target, (node, names) -> withTags(node, names, methods));
    }

    /** Remember actual items as their crafting handlers register them. Numeric ids can move. */
    public static boolean ingredients(ClassNode node, Mappings names, String... hooks) {
        return remember(node, names, null, hooks);
    }

    protected static boolean remember(ClassNode node, Mappings names, String key, String... hooks) {
        String item = "L" + names.mapClass("intermediary", ITEM) + ";";
        int found = 0;
        for (MethodNode m : node.methods) {
            if ((m.access & Opcodes.ACC_STATIC) != 0 && m.desc.startsWith("(" + item)
                    && Arrays.asList(hooks).subList(1, hooks.length).contains(m.name)) {
                InsnList remember = new InsnList();
                remember.add(new VarInsnNode(Opcodes.ALOAD, 0));
                if (key != null) {
                    remember.add(new LdcInsnNode(key));
                }
                remember.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ERA + "machines/HandCrafting", hooks[0],
                        "(" + item + (key == null ? "" : "Ljava/lang/String;") + ")V", false));
                m.instructions.insert(remember);
                found++;
            }
        }
        return found == hooks.length - 1;
    }

    public static boolean withTags(ClassNode node, Mappings names, String... methods) {
        String owner = names.mapClass("intermediary", STACK);
        String test = names.mapMethod("intermediary", STACK, "m_52048659", "(L" + STACK + ";)Z");
        String type = "L" + owner + ";";
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (!Arrays.asList(methods).contains(method.name)) {
                continue;
            }
            for (AbstractInsnNode i : method.instructions.toArray()) {
                if (i.getOpcode() == Opcodes.INVOKEVIRTUAL) {
                    MethodInsnNode call = (MethodInsnNode) i;
                    if (owner.equals(call.owner) && test.equals(call.name) && call.desc.equals("(" + type + ")Z")) {
                        method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, ERA + "ItemStacks",
                                "sameContents", "(" + type + type + ")Z", false));
                        changed = true;
                    }
                }
            }
        }
        return changed;
    }
}
