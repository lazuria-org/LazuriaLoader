package lazuli.loader.core.mapping;

/**
 * Name lookups from one namespace to another, resolving members through the source namespace's
 * class hierarchy: an inherited member gets the mapping of the class that declares it.
 */
public final class Names {
    private final MappingModel model;
    private final String from;
    private final String to;
    private final Hierarchy hierarchy;

    public Names(MappingModel model, String from, String to, Hierarchy hierarchy) {
        this.model = model;
        this.from = from;
        this.to = to;
        this.hierarchy = hierarchy;
    }

    public String from() {
        return from;
    }

    public String to() {
        return to;
    }

    public String mapClass(String name) {
        return model.mapClassName(from, to, name);
    }

    public String mapDescriptor(String descriptor) {
        return DescriptorMapper.map(descriptor, this::mapClass);
    }

    public String mapMethod(String owner, String name, String descriptor) {
        if (name.startsWith("<")) {
            return name;
        }
        return nameOf(resolve(owner, name, toPivot(descriptor), true, 0), name);
    }

    public String mapField(String owner, String name, String descriptor) {
        return nameOf(resolve(owner, name, descriptor == null ? null : toPivot(descriptor), false, 0), name);
    }

    /** The target-namespace descriptor of a field found by name alone, or {@code null}. */
    public String fieldDescriptor(String owner, String name) {
        MappingModel.MemberEntry member = resolve(owner, name, null, false, 0);
        if (member == null) {
            return null;
        }
        String pivot = model.pivot();
        return DescriptorMapper.map(member.pivotDescriptor, n -> model.mapClassName(pivot, to, n));
    }

    private String nameOf(MappingModel.MemberEntry member, String fallback) {
        String mapped = member == null ? null : member.name(to);
        return mapped == null ? fallback : mapped;
    }

    private String toPivot(String descriptor) {
        String pivot = model.pivot();
        return DescriptorMapper.map(descriptor, n -> model.mapClassName(from, pivot, n));
    }

    private MappingModel.MemberEntry resolve(String owner, String name, String pivotDesc, boolean method,
            int depth) {
        if (owner == null || depth > 64) {
            return null;
        }
        MappingModel.ClassEntry entry = model.classNamed(from, owner);
        MappingModel.MemberEntry member = null;
        if (entry != null) {
            member = pivotDesc == null ? model.field(entry, from, name) : model.member(entry, from, name, pivotDesc, method);
            if (member != null && member.name(to) != null) {
                return member;
            }
        }
        // a member the mappings list without a name in the target namespace (a client method the
        // server declares) takes the name of the member it overrides or implements, when one has it
        Hierarchy.Node node = hierarchy.node(owner);
        MappingModel.MemberEntry found = resolve(node.superName, name, pivotDesc, method, depth + 1);
        for (int i = 0; (found == null || found.name(to) == null) && i < node.interfaces.size(); i++) {
            MappingModel.MemberEntry next = resolve(node.interfaces.get(i), name, pivotDesc, method, depth + 1);
            found = next != null && (found == null || next.name(to) != null) ? next : found;
        }
        return found != null && (member == null || found.name(to) != null) ? found : member;
    }
}
