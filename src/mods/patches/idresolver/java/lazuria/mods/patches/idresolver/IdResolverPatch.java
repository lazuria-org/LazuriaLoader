package lazuria.mods.patches.idresolver;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.Severity;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * ID Resolver (Block ID Expansion 1.0.2's {@code IDResolver}, matched by the code it changes) keeps the item number it
 * gave each ask under the number asked for, and answers an ask for a number another item holds with its dialog, where
 * the player picks one. Mods that ask ModLoader's entity counter for their numbers (MineColony, Millenaire) ask other
 * ones as soon as a mod before them is left out, as the same-mod rule does with several ecosystems. ID Resolver then
 * knew none of them: it asked the player for each, a dedicated host has no player to ask, and what each side came to
 * differed, so that no guest could join. With several ecosystems this patch answers, on a client and a host alike:
 *
 * <ol>
 *   <li>a mod's item whose first ask is not in the file, while the file holds asks of the same class and mod: the whole
 *       class was asked for from another start, and each of its asks is the file's one as far from the first. It keeps
 *       the number it always had, so a world made without the other ecosystem keeps its items;
 *   <li>else, for a held number, as the dialog's "automatic, from the top" button does: the highest item number nothing
 *       holds or the file keeps, saved as the dialog saves an answer.
 * </ol>
 *
 * A block ask, a block's own item (which ID Resolver never asks about) and a launch with one ecosystem are left to it.
 */
public final class IdResolverPatch implements Adapter {
    private static final String RESOLVER = "IDResolver";
    private static final Map<String, Integer> STARTS = new HashMap<>();
    private static final String SELF = IdResolverPatch.class.getName().replace('.', '/');

    @Override
    public String id() {
        return "mod-patch.idresolver";
    }

    @Override
    public int priority() {
        return 900;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        if (System.getProperty("lazuria.resolve.ids") == null) {
            return;
        }
        context.transforms().register("idresolver", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Collections.singletonList(RESOLVER), (name, bytes) -> {
                    byte[] out = patch(bytes);
                    context.diagnostics().log(out == null ? Severity.WARNING : Severity.INFO, name + ": "
                            + (out == null ? "ID Resolver's conflict ask not found; left as it is"
                            : "ID Resolver answers a held or moved item number itself"));
                    return out;
                });
    }

    /** The class with {@code ConflictHelper}'s look in the file and its dialog going through here, else null. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int found = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.name.equals("ConflictHelper") ? method.instructions.toArray()
                    : new AbstractInsnNode[0]) {
                if (insn.getOpcode() != Opcodes.INVOKESPECIAL || !((MethodInsnNode) insn).owner.equals(RESOLVER)) {
                    continue;
                }
                String called = ((MethodInsnNode) insn).name + ((MethodInsnNode) insn).desc;
                String ours = called.equals("RunConflict()V") ? "conflict" : called.equals("HasStored()Z") ? "stored" : null;
                if (ours != null) {
                    method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, ours,
                            "(Ljava/lang/Object;)" + (ours.equals("stored") ? "Z" : "V"), false));
                    found++;
                }
            }
        }
        if (found != 2) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** Whether the file knows the ask, by its own number or, for a class asked for from another start, by the file's. */
    public static boolean stored(Object resolver) throws Throwable {
        Class<?> type = resolver.getClass();
        String key = (String) field(type, "longName").get(resolver);
        Properties known = (Properties) field(type, "knownIDs").get(null);
        if ((Boolean) field(type, "isBlock").get(resolver) || (Boolean) field(type, "specialItem").get(resolver)) {
            return known.containsKey(key);
        }
        String kept = kept(key, known, STARTS);
        if (kept != null && !kept.equals(key)) {
            known.setProperty(key, known.getProperty(kept));
            System.out.println("[lazuria-loader] idresolver: " + key + " is the file's " + kept + "="
                    + known.getProperty(kept));
        }
        return kept != null;
    }

    /**
     * The file's key for an ask ({@code ItemID.<class>|<mod>|<asked>}), or null. {@code starts}: how far each class's
     * first ask of this launch lay from the file's first; 0 for one the file knows as it is.
     */
    public static String kept(String key, Properties known, Map<String, Integer> starts) {
        int bar = key.lastIndexOf('|') + 1;
        String of = key.substring(0, bar);
        int asked = Integer.parseInt(key.substring(bar));
        Integer moved = starts.get(of);
        if (moved == null) {
            int first = Integer.MAX_VALUE;
            for (Object other : known.keySet()) {
                if (((String) other).startsWith(of)) {
                    first = Math.min(first, Integer.parseInt(((String) other).substring(bar)));
                }
            }
            moved = known.containsKey(key) || first == Integer.MAX_VALUE ? 0 : asked - first;
            starts.put(of, moved);
        }
        String kept = of + (asked - moved);
        return known.containsKey(kept) ? kept : null;
    }

    /** ID Resolver's conflict for one ask: an item gets the highest free number, else its own dialog runs. */
    public static void conflict(Object resolver) throws Throwable {
        Class<?> type = resolver.getClass();
        try {
            // a block item (ID Resolver's special item) never gets the dialog: RunConflict returns at once
            int number = (Boolean) field(type, "isBlock").get(resolver) || (Boolean) field(type, "specialItem").get(resolver)
                    ? -1 : (Integer) method(type, "GetLastOpenItem").invoke(resolver);
            if (number < 0) { // or no free number: ID Resolver says so itself
                method(type, "RunConflict").invoke(resolver);
                return;
            }
            Field setting = field(type, "settingIntNewID");
            setting.set(resolver, setting.getType().getConstructor(String.class, int.class, int.class, int.class,
                    int.class).newInstance("ID", number, 1, 1, number));
            String key = (String) field(type, "longName").get(resolver);
            ((Properties) field(type, "knownIDs").get(null)).setProperty(key, String.valueOf(number));
            method(type, "StoreProperties").invoke(null);
            System.out.println("[lazuria-loader] idresolver: " + key + " -> " + number
                    + " (the highest free item number)");
        } catch (InvocationTargetException error) {
            throw error.getCause();
        }
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        Field out = type.getDeclaredField(name);
        out.setAccessible(true);
        return out;
    }

    private static Method method(Class<?> type, String name) throws NoSuchMethodException {
        Method out = type.getDeclaredMethod(name);
        out.setAccessible(true);
        return out;
    }
}
