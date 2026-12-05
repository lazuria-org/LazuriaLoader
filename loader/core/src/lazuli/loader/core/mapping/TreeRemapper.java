package lazuli.loader.core.mapping;

import org.objectweb.asm.commons.Remapper;

/** An ASM remapper over {@link Names}. */
public final class TreeRemapper extends Remapper {
    private final Names names;

    public TreeRemapper(Names names) {
        super(org.objectweb.asm.Opcodes.ASM9);
        this.names = names;
    }

    @Override
    public String map(String internalName) {
        return names.mapClass(internalName);
    }

    @Override
    public String mapMethodName(String owner, String name, String descriptor) {
        return names.mapMethod(owner, name, descriptor);
    }

    @Override
    public String mapFieldName(String owner, String name, String descriptor) {
        return names.mapField(owner, name, descriptor);
    }
}
