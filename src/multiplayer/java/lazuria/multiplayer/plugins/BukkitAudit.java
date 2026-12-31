package lazuria.multiplayer.plugins;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Preflight only. Never initialize a class from the inspected archives. */
public final class BukkitAudit extends ClassVisitor {
    private final Set<String> internals = new TreeSet<>();
    private final Set<String> events = new TreeSet<>();
    private final Set<String> calls = new TreeSet<>();

    private BukkitAudit() { super(Opcodes.ASM9); }

    public static BukkitAudit inspect(JarFile jar) throws IOException {
        BukkitAudit result = new BukkitAudit();
        Enumeration<JarEntry> entries = jar.entries();
        while (entries.hasMoreElements()) {
            JarEntry entry = entries.nextElement();
            if (!entry.getName().endsWith(".class")) continue;
            if (entry.getName().startsWith("org/bukkit/")) result.internals.add("bundled Bukkit");
            try (InputStream in = jar.getInputStream(entry)) {
                ClassReader reader = new ClassReader(in);
                char[] text = new char[reader.getMaxStringLength()];
                for (int i = 1; i < reader.getItemCount(); i++) {
                    int offset = reader.getItem(i);
                    if (offset > 0 && reader.readByte(offset - 1) == 7) result.reference(reader.readUTF8(offset, text));
                }
                reader.accept(result, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
        }
        return result;
    }

    private void reference(String name) {
        if (name == null) return;
        String path = name.replace('.', '/');
        if (path.contains("org/bukkit/craftbukkit/")) internals.add("CraftBukkit");
        if (path.contains("net/minecraft/server/")) internals.add("NMS");
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
        reference(descriptor);
        return new MethodVisitor(Opcodes.ASM9) {
            @Override
            public void visitLdcInsn(Object value) { if (value instanceof String) reference((String) value); }

            @Override
            public void visitFieldInsn(int opcode, String owner, String field, String desc) {
                reference(desc);
                if (owner.equals("org/bukkit/event/Event$Type") && !Arrays.asList("PLAYER_JOIN", "PLAYER_QUIT",
                        "BLOCK_PLACE", "BLOCK_BREAK", "PLUGIN_ENABLE", "PLUGIN_DISABLE").contains(field)) events.add(field);
            }

            @Override
            public void visitMethodInsn(int opcode, String owner, String method, String desc, boolean itf) {
                reference(desc);
                if (owner.equals("org/bukkit/Server") || owner.equals("org/bukkit/Bukkit")) {
                    if (!Arrays.asList("getServer", "getName", "getVersion", "getLogger", "getPluginManager",
                            "getServicesManager", "getScheduler", "getOnlinePlayers", "getPlayer", "getPlayerExact",
                            "getWorlds", "getWorld", "getPluginCommand", "broadcastMessage", "getCommandAliases",
                            "getUpdateFolder").contains(method)) calls.add("Server." + method);
                } else if (owner.equals("org/bukkit/plugin/PluginManager")
                        && !Arrays.asList("getPlugin", "getPlugins", "isPluginEnabled", "callEvent", "registerEvent",
                        "getPermission", "addPermission", "getPermissions", "getPermissionSubscriptions",
                        "getDefaultPermSubscriptions", "recalculatePermissionDefaults").contains(method)) {
                    calls.add("PluginManager." + method);
                }
            }
        };
    }

    void requirePublic(String file) throws IOException {
        if (!internals.isEmpty()) throw new IOException(file + " requires unsupported internals " + internals);
        if (!events.isEmpty() || !calls.isEmpty()) {
            throw new IOException(file + " requires additional Bukkit API: " + report());
        }
    }

    private String report() {
        return "internals=" + internals + " missing-events=" + events + " missing-calls=" + calls;
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 0) throw new IllegalArgumentException("Give Bukkit plugin jar paths");
        boolean refused = false;
        for (String file : args) {
            try (JarFile jar = new JarFile(file)) {
                if (jar.getEntry("plugin.yml") == null) throw new IOException(file + ": missing plugin.yml");
                BukkitAudit result = inspect(jar);
                boolean ok = result.internals.isEmpty() && result.events.isEmpty() && result.calls.isEmpty();
                System.out.println(file + " " + (ok ? "NEEDS LIVE TEST" : "UNSUPPORTED") + " " + result.report());
                refused |= !ok;
            }
        }
        if (refused) System.exit(1);
    }
}
