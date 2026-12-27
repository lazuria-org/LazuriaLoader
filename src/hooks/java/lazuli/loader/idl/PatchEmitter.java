package lazuli.loader.idl;

/** Emits {@code SitePatches}: one ASM tree patch method per site, in intermediary names. */
final class PatchEmitter {
    private PatchEmitter() {
    }

    static String emit(HookSpec spec, Sides sides, String pkg, String specPath) {
        StringBuilder s = new StringBuilder(JavaBackend.header(pkg, specPath));
        s.append("import java.util.Arrays;\nimport java.util.Collections;\nimport java.util.List;\n")
                .append("import lazuli.loader.core.hooks.Patching;\nimport lazuli.loader.core.hooks.SiteInfo;\n")
                .append("import lazuli.loader.core.hooks.SiteSet;\nimport org.objectweb.asm.Opcodes;\n")
                .append("import org.objectweb.asm.tree.AbstractInsnNode;\nimport org.objectweb.asm.tree.ClassNode;\n")
                .append("import org.objectweb.asm.tree.FieldInsnNode;\nimport org.objectweb.asm.tree.InsnList;\n")
                .append("import org.objectweb.asm.tree.InsnNode;\nimport org.objectweb.asm.tree.JumpInsnNode;\n")
                .append("import org.objectweb.asm.tree.LabelNode;\nimport org.objectweb.asm.tree.MethodInsnNode;\n")
                .append("import org.objectweb.asm.tree.MethodNode;\nimport org.objectweb.asm.tree.TypeInsnNode;\n")
                .append("import org.objectweb.asm.tree.VarInsnNode;\n\n");
        s.append("/** The hook patches of ").append(spec.game).append(", one per site. */\n")
                .append("public final class SitePatches implements SiteSet {\n")
                .append("    private static final String SITES = \"").append(pkg.replace('.', '/')).append("/Sites\";\n")
                .append("    private static final List<SiteInfo> SITE_LIST = Collections.unmodifiableList(Arrays.asList(");
        for (int i = 0; i < spec.sites.size(); i++) {
            HookSpec.Site site = spec.sites.get(i);
            s.append(i == 0 ? "\n" : ",\n").append("            new SiteInfo(\"").append(site.id).append("\", \"")
                    .append(site.side).append("\", \"").append(sides.of(site.side).type(site.in.owner)).append("\")");
        }
        s.append("));\n\n    @Override\n    public String game() {\n        return \"").append(spec.game)
                .append("\";\n    }\n\n    @Override\n    public List<SiteInfo> sites() {\n        return SITE_LIST;\n    }\n")
                .append("\n    @Override\n    public void apply(String id, ClassNode node) {\n        switch (id) {\n");
        for (HookSpec.Site site : spec.sites) {
            s.append("            case \"").append(site.id).append("\":\n                ")
                    .append(JavaBackend.dispatcher(site)).append("(node);\n                return;\n");
        }
        s.append("            default:\n                throw new IllegalArgumentException(\"unknown site \" + id);\n")
                .append("        }\n    }\n");
        s.append(accessSwitch(spec, sides));
        for (HookSpec.Site site : spec.sites) {
            s.append(patch(site, sides.of(site.side)));
        }
        return s.append("}\n").toString();
    }

    private static String patch(HookSpec.Site site, Resolver r) {
        HookSpec.Ref in = r.requireMapped(site.in, r.method(site.in));
        String id = q(site.id);
        StringBuilder s = new StringBuilder("\n    private static void ").append(JavaBackend.dispatcher(site))
                .append("(ClassNode c) {\n        MethodNode m = Patching.method(c, ").append(q(in.name)).append(", ")
                .append(q(in.descriptor)).append(", ").append(id).append(");\n");
        if (site.result.equals("int-return")) {
            s.append("        int value = m.maxLocals++;\n");
        }
        if (site.result.equals("object-if-set") || site.result.equals("cancel") || site.point.equals("wrap-invoke")) {
            s.append("        Patching.requireNoFrames(c, ").append(id).append(");\n");
        }
        String owner = "null";
        String name = "null";
        String desc = "null";
        if (site.target != null) {
            HookSpec.Ref target = r.requireMapped(site.target, r.method(site.target));
            owner = q(target.owner);
            name = q(target.name);
            desc = q(target.descriptor);
        }
        String opcode = site.opcode == null ? "-1" : "Opcodes." + site.opcode;
        s.append("        for (AbstractInsnNode at : Patching.points(m, ").append(q(site.point)).append(", ")
                .append(owner).append(", ").append(name).append(", ").append(desc).append(", ").append(opcode)
                .append(", ").append(site.ordinal).append(", ").append(id).append(")) {\n")
                .append("            InsnList list = new InsnList();\n");
        if (site.result.equals("int-return")) {
            s.append("            list.add(new VarInsnNode(Opcodes.ISTORE, value));\n");
        }
        for (HookSpec.Pass pass : site.pass) {
            s.append(load(site, pass, r));
        }
        if (site.result.equals("int-return")) {
            s.append("            list.add(new VarInsnNode(Opcodes.ILOAD, value));\n");
        }
        if (site.point.equals("wrap-invoke")) {
            return s.append(wrap(site, r)).toString();
        }
        s.append("            list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SITES, ")
                .append(q(JavaBackend.dispatcher(site))).append(", ")
                .append(q(JavaBackend.dispatcherDescriptor(site, r))).append(", false));\n");
        if (site.result.equals("int-arg")) {
            s.append("            list.add(Patching.storeArg(m, ").append(site.pass.get(0).index).append("));\n");
        }
        if (site.result.equals("object-if-set")) {
            s.append("            LabelNode keep = new LabelNode();\n")
                    .append("            list.add(new InsnNode(Opcodes.DUP));\n")
                    .append("            list.add(new JumpInsnNode(Opcodes.IFNULL, keep));\n")
                    .append("            list.add(new TypeInsnNode(Opcodes.CHECKCAST, ")
                    .append(q(Types.internal(Types.returnType(in.descriptor)))).append("));\n")
                    .append("            list.add(new InsnNode(Opcodes.ARETURN));\n")
                    .append("            list.add(keep);\n            list.add(new InsnNode(Opcodes.POP));\n");
        }
        if (site.result.equals("cancel")) {
            s.append("            LabelNode keep = new LabelNode();\n")
                    .append("            list.add(new JumpInsnNode(Opcodes.IFEQ, keep));\n")
                    .append("            list.add(Patching.returnDefault(m));\n")
                    .append("            list.add(keep);\n");
        }
        String insert = site.point.equals("after-invoke") ? "insert" : "insertBefore";
        s.append("            m.instructions.").append(insert).append("(at, list);\n        }\n")
                .append("        m.maxStack += ").append(2 * site.pass.size() + 4).append(";\n    }\n");
        return s.toString();
    }

    private static String accessSwitch(HookSpec spec, Sides sides) {
        StringBuilder s = new StringBuilder("\n    @Override\n    public Object access(String id, Object... a) {\n")
                .append("        switch (id) {\n");
        for (HookSpec.Access access : spec.accesses) {
            if (!access.kind.equals("static")) {
                continue; // instance accessors are reached through Access directly
            }
            Resolver r = sides.of(access.side);
            HookSpec.Ref m = r.requireMapped(access.member, r.method(access.member));
            java.util.List<String> params = Types.params(m.descriptor);
            s.append("            case \"").append(access.id).append("\":\n                return Access.")
                    .append(JavaBackend.dispatcher(access.id)).append('(');
            for (int i = 0; i < params.size(); i++) {
                String type = params.get(i);
                String java = Types.java(type);
                String cast = type.length() == 1 ? "(" + boxed(java) + ") " : java.equals("Object") ? "" : "(" + java + ") ";
                s.append(i == 0 ? "" : ", ").append(cast).append("a[").append(i).append(']');
            }
            s.append(");\n");
        }
        return s.append("            default:\n                throw new IllegalArgumentException(\"unknown accessor \" + id);\n")
                .append("        }\n    }\n").toString();
    }

    private static String boxed(String primitive) {
        switch (primitive) {
            case "int": return "Integer";
            case "char": return "Character";
            default: return Character.toUpperCase(primitive.charAt(0)) + primitive.substring(1);
        }
    }

    /** The wrapped call's receiver (unless static) and argument types, erased. */
    static java.util.List<String> wrappedTypes(HookSpec.Site site, Resolver r) {
        HookSpec.Ref target = r.method(site.target);
        java.util.List<String> out = new java.util.ArrayList<>();
        out.add("Ljava/lang/Object;");
        for (String param : Types.params(target.descriptor)) {
            out.add(Types.erased(param));
        }
        if (!Types.returnType(target.descriptor).equals("V")) {
            throw new IllegalArgumentException("site " + site.id + ": wrap-invoke needs a void call");
        }
        return out;
    }

    /**
     * A wrapped call: its receiver and arguments move to fresh locals; the dispatcher gets them and
     * the site's values; the call runs, with the values reloaded, only when it returns false.
     */
    private static String wrap(HookSpec.Site site, Resolver r) {
        HookSpec.Ref target = r.method(site.target);
        String desc = q("(Ljava/lang/Object;" + target.descriptor.substring(1));
        StringBuilder s = new StringBuilder();
        s.append("            int[] slots = Patching.spill(m, at, ").append(desc).append(");\n")
                .append("            InsnList head = Patching.reload(m, slots, ").append(desc).append(");\n")
                .append("            head.add(list);\n")
                .append("            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SITES, ")
                .append(q(JavaBackend.dispatcher(site))).append(", ")
                .append(q(JavaBackend.dispatcherDescriptor(site, r))).append(", false));\n")
                .append("            LabelNode skip = new LabelNode();\n")
                .append("            head.add(new JumpInsnNode(Opcodes.IFNE, skip));\n")
                .append("            head.add(Patching.reload(m, slots, ").append(desc).append("));\n")
                .append("            m.instructions.insertBefore(at, head);\n")
                .append("            m.instructions.insert(at, skip);\n        }\n")
                .append("        m.maxStack += ").append(2 * site.pass.size() + 8).append(";\n    }\n");
        return s.toString();
    }

    private static String load(HookSpec.Site site, HookSpec.Pass pass, Resolver r) {
        switch (pass.kind) {
            case "this":
                return "            list.add(new VarInsnNode(Opcodes.ALOAD, 0));\n";
            case "receiver":
                return "            m.instructions.insertBefore(at, new InsnNode(Opcodes.DUP));\n";
            case "arg":
                return "            list.add(Patching.loadArg(m, " + pass.index + "));\n";
            default:
                HookSpec.Ref field = r.field(site.in.owner, pass.field);
                return "            list.add(new VarInsnNode(Opcodes.ALOAD, 0));\n"
                        + "            list.add(new FieldInsnNode(Opcodes.GETFIELD, " + q(field.owner) + ", "
                        + q(field.name) + ", " + q(field.descriptor) + "));\n";
        }
    }

    private static String q(String value) {
        return "\"" + value + "\"";
    }
}
