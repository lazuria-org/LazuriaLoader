package lazuria.multiplayer.console;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Finds the command names mods answer in chat, from bytecode. A method that takes a string is
 * summarised as the words it compares the string against ({@code "tp".equals(...)},
 * {@code equalsIgnoreCase}, {@code startsWith}) and the string-taking methods it calls. Starting at
 * the local player's chat method, the scan follows those calls; each class whose methods hold words
 * becomes an owner {@code mod:<class>}. Words that are arguments rather than commands are included
 * too: the boot report lists every collision, and {@code [command_owners]} pins the winner.
 */
public final class ChatCommandScan {
    private static final class Summary {
        final Set<String> words = new TreeSet<>();
        final List<String[]> calls = new ArrayList<>();
    }

    private final Map<String, String> supers = new ConcurrentHashMap<>();
    private final Map<String, Summary> methods = new ConcurrentHashMap<>();

    /** Records the string-taking methods of one class as the host defines it; JDK and loader classes are skipped. */
    public void add(String name, byte[] bytes) {
        if (name.startsWith("java/") || name.startsWith("javax/") || name.startsWith("sun/") || name.startsWith("lazuria/")
                || name.startsWith("org/") || name.startsWith("net/fabricmc/") || name.startsWith("com/google/")
                || name.startsWith("paulscode/")) {
            return;
        }
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_FRAMES | ClassReader.SKIP_DEBUG);
        if (node.superName != null) {
            supers.put(name, node.superName);
        }
        for (MethodNode m : node.methods) {
            if (!m.desc.contains("Ljava/lang/String;") || (m.access & Opcodes.ACC_ABSTRACT) != 0) {
                continue;
            }
            Summary s = summarise(m);
            if (!s.words.isEmpty() || !s.calls.isEmpty()) {
                methods.put(name + "." + m.name + m.desc, s);
            }
        }
    }

    private static Summary summarise(MethodNode m) {
        Summary s = new Summary();
        AbstractInsnNode[] insns = m.instructions.toArray();
        for (int i = 0; i < insns.length; i++) {
            if (insns[i] instanceof LdcInsnNode && ((LdcInsnNode) insns[i]).cst instanceof String) {
                String word = ((String) ((LdcInsnNode) insns[i]).cst).trim();
                word = word.startsWith("/") ? word.substring(1) : word;
                if (word.matches("[a-z][a-z0-9_-]{0,23}") && compared(insns, i)) {
                    s.words.add(word);
                }
            } else if (insns[i] instanceof MethodInsnNode) {
                MethodInsnNode call = (MethodInsnNode) insns[i];
                if (call.desc.contains("Ljava/lang/String;") && !call.owner.startsWith("java/")) {
                    s.calls.add(new String[] {call.owner, call.name, call.desc});
                }
            }
        }
        return s;
    }

    private static boolean compared(AbstractInsnNode[] insns, int at) {
        for (int i = at + 1; i < Math.min(insns.length, at + 5); i++) {
            if (insns[i] instanceof MethodInsnNode) {
                MethodInsnNode call = (MethodInsnNode) insns[i];
                return call.owner.equals("java/lang/String") && (call.name.equals("equals")
                        || call.name.equals("equalsIgnoreCase") || call.name.equals("startsWith"));
            }
        }
        return false;
    }

    /**
     * The owners reached from a chat method: {@code mod:<class>} to the words it compares. A class
     * in {@code vanilla} (the game's own) is followed but owns nothing.
     */
    public Map<String, Set<String>> owners(String owner, String name, String desc,
            java.util.function.Predicate<String> vanilla) {
        Map<String, Set<String>> out = new TreeMap<>();
        Deque<String[]> queue = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        queue.add(new String[] {owner, name, desc});
        while (!queue.isEmpty()) {
            String[] call = queue.poll();
            for (String cls = call[0]; cls != null; cls = supers.get(cls)) {
                Summary s = methods.get(cls + "." + call[1] + call[2]);
                if (s == null) {
                    continue;
                }
                if (seen.add(cls + "." + call[1] + call[2])) {
                    if (!s.words.isEmpty() && !vanilla.test(cls)) {
                        String id = cls.substring(cls.lastIndexOf('/') + 1).toLowerCase();
                        out.computeIfAbsent("mod:" + id, k -> new TreeSet<>()).addAll(s.words);
                    }
                    queue.addAll(s.calls);
                }
                break;
            }
        }
        return out;
    }

    /** Whether any class but the game's own implements the chat method (a mod reads chat). */
    public boolean overridden(String owner, String name, String desc, java.util.function.Predicate<String> vanilla) {
        for (String key : methods.keySet()) {
            if (key.endsWith("." + name + desc)) {
                String cls = key.substring(0, key.length() - name.length() - desc.length() - 1);
                if (!vanilla.test(cls) && descends(cls, owner)) {
                    return true;
                }
            }
        }
        return !methods.getOrDefault(owner + "." + name + desc, new Summary()).calls.isEmpty();
    }

    private boolean descends(String cls, String ancestor) {
        for (String c = cls; c != null; c = supers.get(c)) {
            if (c.equals(ancestor)) {
                return true;
            }
        }
        return false;
    }
}
