package lazuli.loader.modpatch.idresolver;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Properties;
import lazuli.loader.spi.Adapter;
import lazuli.loader.spi.AdapterContext;
import lazuli.loader.spi.Archive;
import lazuli.loader.spi.Claim;
import lazuli.loader.spi.ClassTransform;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.Severity;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * MangoPack's ID Resolver (Block ID Expansion 1.0.2's {@code IDResolver}, matched by its archive's SHA-256) answers
 * an ask for an item number another item holds with its dialog, where the player picks the number. A dedicated host
 * has no window and no player: the dialog's renderer stops on the null-GL LWJGL and the mod that asked gets no item
 * (Millenaire's items ask ModLoader's entity counter, which moves when the same-mod rule leaves classic mods out,
 * onto numbers StationAPI's items hold). With several ecosystems on a dedicated host, this patch answers such an ask
 * as the dialog's "automatic, from the top" button does: the highest item number nothing holds or ID Resolver's file
 * keeps, saved in that file as the dialog saves an answer, so a guest given the host's files takes the same number.
 * The dialog is the only thing it replaces, where it cannot open: a block ask, a block's own item (which ID Resolver
 * never asks about), a client with a window and a launch with one ecosystem are left to ID Resolver.
 */
public final class IdResolverHostPatch implements Adapter {
    private static final String JAR_SHA256 = "ee57325629be9bc92aaea2e7b37899d4441229554ab5888b80b90df19c6b94c1";
    private static final String RESOLVER = "IDResolver";
    private static final String SELF = IdResolverHostPatch.class.getName().replace('.', '/');

    @Override
    public String id() {
        return "mod-patch.idresolver-host";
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
        if (System.getProperty("lazuli.loader.resolve.ids") == null || !dedicated()
                || context.archives().stream().noneMatch(a -> a.sha256().equals(JAR_SHA256))) {
            return;
        }
        context.transforms().register("idresolver-host", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Collections.singletonList(RESOLVER), (name, bytes) -> {
                    byte[] out = patch(bytes);
                    context.diagnostics().log(out == null ? Severity.WARNING : Severity.INFO, name + ": "
                            + (out == null ? "ID Resolver's conflict ask not found; left as it is"
                            : "ID Resolver answers a held item number itself on a host with no window"));
                    return out;
                });
    }

    /** The class with {@code ConflictHelper}'s call of its dialog going through {@link #conflict}, else null. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (!method.name.equals("ConflictHelper")) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions) {
                if (insn.getOpcode() == Opcodes.INVOKESPECIAL && ((MethodInsnNode) insn).owner.equals(RESOLVER)
                        && ((MethodInsnNode) insn).name.equals("RunConflict") && ((MethodInsnNode) insn).desc.equals("()V")) {
                    method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "conflict",
                            "(Ljava/lang/Object;)V", false));
                    ClassWriter writer = new ClassWriter(0);
                    node.accept(writer);
                    return writer.toByteArray();
                }
            }
        }
        return null;
    }

    /**
     * ID Resolver's conflict for one ask: on a dedicated host, an item ask gets the highest free item number, kept in
     * ID Resolver's file; else ID Resolver's own dialog runs ({@code RunConflict}), its errors as they are.
     */
    public static void conflict(Object resolver) throws Throwable {
        Class<?> type = resolver.getClass();
        try {
            // a block item (ID Resolver's special item) never gets the dialog: RunConflict returns at once
            if (!dedicated() || (Boolean) field(type, "isBlock").get(resolver)
                    || (Boolean) field(type, "specialItem").get(resolver)) {
                method(type, "RunConflict").invoke(resolver);
                return;
            }
            int number = (Integer) method(type, "GetLastOpenItem").invoke(resolver);
            if (number < 0) {
                method(type, "RunConflict").invoke(resolver); // no free number: ID Resolver says so itself
                return;
            }
            Field setting = field(type, "settingIntNewID");
            setting.set(resolver, setting.getType().getConstructor(String.class, int.class, int.class, int.class,
                    int.class).newInstance("ID", number, 1, 1, number));
            String key = (String) field(type, "longName").get(resolver);
            ((Properties) field(type, "knownIDs").get(null)).setProperty(key, String.valueOf(number));
            method(type, "StoreProperties").invoke(null);
            System.out.println("[lazuli-loader] idresolver-host: " + key + " -> " + number
                    + " (the highest free item number: a dedicated host has no window for ID Resolver's dialog)");
        } catch (InvocationTargetException error) {
            throw error.getCause();
        }
    }

    private static boolean dedicated() {
        return "dedicated".equals(System.getProperty("lazuli.loader.host.mode"));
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
