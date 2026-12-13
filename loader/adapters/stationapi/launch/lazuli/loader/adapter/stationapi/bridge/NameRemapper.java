package lazuli.loader.adapter.stationapi.bridge;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Rewrites the Babric names inside one string: class names in internal ({@code net/minecraft/class_18})
 * or binary ({@code net.minecraft.class_18}) form, also inside descriptors and signatures, and member
 * names ({@code field_N}, {@code method_N}). This one rule covers bytecode names, descriptors, string
 * constants, Mixin annotation values, refmaps and access wideners, because each Babric member token
 * names exactly one Calamus member ({@link BridgeMappings}).
 *
 * <p>A class token starts where the previous character cannot continue a name, or right after the
 * {@code L} of a descriptor. A member token must stand alone: {@code lambda$method_1$0} and
 * {@code stationapi_method_1} are left as they are. An unknown {@code class_N} fails closed. Members of
 * owner-bound classes (argo) are not tokens; {@link ClassFileRemapper} maps their references by owner.
 */
public final class NameRemapper {
    private final BridgeMappings mappings;
    private final List<String> packages;
    /** Member-shaped tokens no Babric member has: left unchanged and listed in the report. */
    private final Set<String> unknownMembers = new TreeSet<>();

    public NameRemapper(BridgeMappings mappings) {
        this.mappings = mappings;
        this.packages = mappings.packages();
    }

    /** The string in Calamus names; the same instance when nothing changed. */
    public String remap(String text) {
        StringBuilder out = null;
        int copied = 0;
        for (int index = 0; index < text.length(); index++) {
            int end = classToken(text, index);
            String replacement = null;
            if (end > index) {
                replacement = mapClass(text.substring(index, end));
            } else if (memberStart(text, index)) {
                end = memberEnd(text, index);
                if (end > index) {
                    replacement = mapMember(text.substring(index, end));
                }
            }
            if (replacement == null) {
                index = Math.max(index, end - 1);
                continue;
            }
            if (out == null) {
                out = new StringBuilder(text.length() + 32);
            }
            out.append(text, copied, index).append(replacement);
            copied = end;
            index = end - 1;
        }
        return out == null ? text : out.append(text, copied, text.length()).toString();
    }

    /** True when the string names a Calamus gen2 class: an input already in the host's namespace. */
    public static boolean mentionsCalamus(String text) {
        return text.contains("net/minecraft/unmapped/") || text.contains("net.minecraft.unmapped.");
    }

    BridgeMappings mappings() {
        return mappings;
    }

    public Set<String> unknownMembers() {
        return unknownMembers;
    }

    /** The end of a Babric-package class token starting at index, or index when there is none. */
    private int classToken(String text, int index) {
        if (index > 0 && nameChar(text.charAt(index - 1)) && text.charAt(index - 1) != 'L') {
            return index;
        }
        for (String prefix : packages) {
            for (char separator : new char[] {'/', '.'}) {
                String form = separator == '/' ? prefix : prefix.replace('/', '.');
                if (!text.startsWith(form, index)) {
                    continue;
                }
                int end = index + form.length();
                while (end < text.length() && identChar(text.charAt(end))) {
                    end++;
                }
                if (end > index + form.length() && (end == text.length() || text.charAt(end) != separator)) {
                    return end;
                }
            }
        }
        return index;
    }

    private String mapClass(String token) {
        boolean binary = token.indexOf('.') >= 0;
        String internal = binary ? token.replace('.', '/') : token;
        String mapped = mappings.mapClass(internal);
        if (mapped == null) {
            if (internal.matches(".*/class_[0-9]+(\\$.*)?")) {
                throw new BridgeException("unknown Babric class " + token);
            }
            return null;
        }
        return binary ? mapped.replace('/', '.') : mapped;
    }

    private static boolean memberStart(String text, int index) {
        return (index == 0 || !identChar(text.charAt(index - 1)))
                && (text.startsWith("field_", index) || text.startsWith("method_", index));
    }

    private static int memberEnd(String text, int index) {
        int end = text.indexOf('_', index) + 1;
        int digits = end;
        while (end < text.length() && text.charAt(end) >= '0' && text.charAt(end) <= '9') {
            end++;
        }
        return end > digits && (end == text.length() || !identChar(text.charAt(end))) ? end : index;
    }

    private String mapMember(String token) {
        String mapped = mappings.mapMember(token);
        if (mapped == null) {
            unknownMembers.add(token);
        }
        return mapped;
    }

    private static boolean identChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$';
    }

    private static boolean nameChar(char c) {
        return identChar(c) || c == '/' || c == '.';
    }
}
