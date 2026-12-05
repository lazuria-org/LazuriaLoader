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
        if (entry != null) {
            MappingModel.MemberEntry member = pivotDesc == null ? fieldByName(entry, name)
                    : model.member(entry, from, name, pivotDesc, method);
            if (member != null) {
                return member;
            }
        }
        Hierarchy.Node node = hierarchy.node(owner);
        MappingModel.MemberEntry found = resolve(node.superName, name, pivotDesc, method, depth + 1);
        for (int i = 0; found == null && i < node.interfaces.size(); i++) {
            found = resolve(node.interfaces.get(i), name, pivotDesc, method, depth + 1);
        }
        return found;
    }

    /** The one field with this name, or {@code null} when none or several share it. */
    private MappingModel.MemberEntry fieldByName(MappingModel.ClassEntry entry, String name) {
        MappingModel.MemberEntry found = null;
        for (MappingModel.MemberEntry member : entry.members.values()) {
            if (!member.method && name.equals(member.name(from)) && member != found) {
                if (found != null) {
                    return null;
                }
                found = member;
            }
        }
        return found;
    }
}
