package lazuli.loader.idl;

import java.util.Arrays;
import java.util.Map;
import lazuli.loader.core.mapping.Hierarchy;
import lazuli.loader.core.mapping.MappingModel;
import lazuli.loader.core.mapping.Names;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Maps a spec's references from its namespace to a target namespace, resolving inherited members
 * through the game's own class hierarchy (read from the side's official JAR).
 */
public final class Resolver {
    private final Names names;
    private final Names officialNames;
    private final Map<String, byte[]> officialJar;

    /**
     * @param official the side's official namespace ({@code serverOfficial} or {@code clientOfficial})
     * @param officialJar the side's official JAR entries
     */
    public Resolver(MappingModel model, String specNames, String target, String official,
            Map<String, byte[]> officialJar) {
        Hierarchy hierarchy = new Hierarchy(Arrays.asList(Hierarchy.translated(
                n -> officialJar.get(n + ".class"),
                n -> model.mapClassName(specNames, official, n),
                n -> model.mapClassName(official, specNames, n))));
        this.names = new Names(model, specNames, target, hierarchy);
        this.officialNames = new Names(model, specNames, official, hierarchy);
        this.officialJar = officialJar;
    }

    public String type(String name) {
        return names.mapClass(name);
    }

    public HookSpec.Ref method(HookSpec.Ref ref) {
        if (ref.owner.startsWith("java/")) {
            return ref;
        }
        String mapped = names.mapMethod(ref.owner, ref.name, ref.descriptor);
        return new HookSpec.Ref(type(ref.owner), mapped, names.mapDescriptor(ref.descriptor));
    }

    /** A field of {@code owner} by its spec name: the target name and descriptor. */
    public HookSpec.Ref field(String owner, String name) {
        String descriptor = names.fieldDescriptor(owner, name);
        if (descriptor == null) {
            throw new IllegalArgumentException("no field " + owner + "#" + name);
        }
        return new HookSpec.Ref(type(owner), names.mapField(owner, name, null), descriptor);
    }

    /** An accessor's member in the target namespace: a field with its descriptor, or a checked method. */
    public HookSpec.Ref accessor(HookSpec.Access access) {
        return access.kind.equals("field") ? field(access.member.owner, access.member.name)
                : requireMapped(access.member, method(access.member));
    }

    /** Fails unless the spec's method exists in the side's official JAR (declared or inherited). */
    public HookSpec.Ref requireMapped(HookSpec.Ref spec, HookSpec.Ref mapped) {
        if (spec.owner.startsWith("java/")) {
            return mapped;
        }
        String owner = officialNames.mapClass(spec.owner);
        String name = officialNames.mapMethod(spec.owner, spec.name, spec.descriptor);
        String descriptor = officialNames.mapDescriptor(spec.descriptor);
        for (String type = owner; type != null; type = superOf(type)) {
            if (declares(type, name, descriptor)) {
                return mapped;
            }
        }
        throw new IllegalArgumentException("no method " + spec + " (" + owner + "#" + name + descriptor + ")");
    }

    private String superOf(String type) {
        byte[] bytes = officialJar.get(type + ".class");
        return bytes == null ? null : new ClassReader(bytes).getSuperName();
    }

    private boolean declares(String type, String name, String descriptor) {
        byte[] bytes = officialJar.get(type + ".class");
        if (bytes == null) {
            return false;
        }
        boolean[] found = {false};
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String signature, String[] exceptions) {
                found[0] |= n.equals(name) && d.equals(descriptor);
                return null;
            }
        }, ClassReader.SKIP_CODE);
        return found[0];
    }
}
