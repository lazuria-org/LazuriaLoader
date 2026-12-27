package lazuli.loader.idl;

import java.util.ArrayList;
import java.util.List;

/** A parsed hook-site spec: header, sites and accessors, in file order. */
public final class HookSpec {
    /** A member reference {@code owner#name descriptor}; a field reference has no descriptor. */
    public static final class Ref {
        public final String owner;
        public final String name;
        public final String descriptor;

        public Ref(String owner, String name, String descriptor) {
            this.owner = owner;
            this.name = name;
            this.descriptor = descriptor;
        }

        /** Parses {@code owner#name(desc)ret} or {@code owner#name desc}. */
        public static Ref parse(String text) {
            int hash = text.indexOf('#');
            int paren = text.indexOf('(', hash);
            if (hash < 1 || paren < 0) {
                throw new IllegalArgumentException("not a method reference: " + text);
            }
            return new Ref(text.substring(0, hash), text.substring(hash + 1, paren), text.substring(paren));
        }

        @Override
        public String toString() {
            return owner + "#" + name + descriptor;
        }
    }

    /** One value passed to the dispatcher. */
    public static final class Pass {
        /** {@code this}, {@code receiver}, {@code arg} or {@code field}. */
        public final String kind;
        /** The argument index (1-based, as written) for {@code arg}. */
        public final int index;
        /** The field name of the site's class for {@code field}. */
        public final String field;

        public Pass(String kind, int index, String field) {
            this.kind = kind;
            this.index = index;
            this.field = field;
        }
    }

    /** One hook site. */
    public static final class Site {
        public String id;
        public String side;
        public final List<String> from = new ArrayList<>();
        public Ref in;
        /**
         * {@code head}, {@code return}, {@code before-invoke}, {@code after-invoke}, {@code before-insn} or
         * {@code wrap-invoke}.
         */
        public String point;
        public Ref target;
        public String opcode;
        /** The match to patch, or -1 for every match. */
        public int ordinal = -1;
        public final List<Pass> pass = new ArrayList<>();
        /** {@code none}, {@code object-if-set}, {@code int-return} or {@code int-arg}. */
        public String result = "none";
        public int line;
    }

    /** One private member adapters reach through a generated accessor. */
    public static final class Access {
        public String id;
        public String side;
        /** {@code static} or {@code virtual} (a method), or {@code field}. */
        public String kind;
        public Ref member;
        public int line;
    }

    public String loader;
    public int version = -1;
    public String game;
    public String names;
    public String surface;
    public final List<Site> sites = new ArrayList<>();
    public final List<Access> accesses = new ArrayList<>();
}
