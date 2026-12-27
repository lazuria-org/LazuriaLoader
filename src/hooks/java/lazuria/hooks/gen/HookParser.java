package lazuria.hooks.gen;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Reads the hook-site grammar of {@code docs/reference/hooks.md}. Every error names its line. */
public final class HookParser {
    private static final Set<String> SIDES = new HashSet<>(Arrays.asList("server", "client", "both"));
    private static final Set<String> RESULTS =
            new HashSet<>(Arrays.asList("none", "object-if-set", "int-return", "int-arg", "cancel"));

    private HookParser() {
    }

    public static HookSpec parse(List<String> lines) {
        HookSpec spec = new HookSpec();
        HookSpec.Site site = null;
        HookSpec.Access access = null;
        Set<String> ids = new HashSet<>();
        for (int n = 1; n <= lines.size(); n++) {
            String raw = lines.get(n - 1);
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] t = line.split("\\s+");
            try {
                if (raw.startsWith(" ")) {
                    if (site != null) {
                        siteLine(site, t);
                    } else if (access != null) {
                        accessLine(access, t);
                    } else {
                        throw new IllegalArgumentException("indented line outside a block");
                    }
                    continue;
                }
                site = null;
                access = null;
                if (t[0].equals("site") || t[0].equals("access")) {
                    need(t, 3);
                    if (!SIDES.contains(t[2]) || !ids.add(t[1])) {
                        throw new IllegalArgumentException("bad side or duplicate id " + t[1]);
                    }
                    if (t[0].equals("site")) {
                        site = new HookSpec.Site();
                        site.id = t[1];
                        site.side = t[2];
                        site.line = n;
                        spec.sites.add(site);
                    } else {
                        access = new HookSpec.Access();
                        access.id = t[1];
                        access.side = t[2];
                        access.line = n;
                        spec.accesses.add(access);
                    }
                } else {
                    header(spec, t);
                }
            } catch (RuntimeException error) {
                throw new IllegalArgumentException("line " + n + ": " + error.getMessage(), error);
            }
        }
        check(spec);
        return spec;
    }

    private static void header(HookSpec spec, String[] t) {
        need(t, 2);
        if (t[0].equals("hooks")) {
            spec.loader = t[1];
        } else if (t[0].equals("version")) {
            spec.version = Integer.parseInt(t[1]);
        } else if (t[0].equals("game")) {
            spec.game = t[1];
        } else if (t[0].equals("names")) {
            spec.names = t[1];
        } else if (t[0].equals("surface")) {
            spec.surface = t[1];
        } else {
            throw new IllegalArgumentException("unknown statement " + t[0]);
        }
    }

    private static void siteLine(HookSpec.Site site, String[] t) {
        need(t, 2);
        if (t[0].equals("from")) {
            for (int i = 1; i < t.length; i++) {
                if (!t[i].equals("from")) {
                    site.from.add(t[i]);
                }
            }
        } else if (t[0].equals("in")) {
            site.in = HookSpec.Ref.parse(t[1]);
        } else if (t[0].equals("at")) {
            at(site, t);
        } else if (t[0].equals("pass")) {
            pass(site, t);
        } else if (t[0].equals("result") && RESULTS.contains(t[1])) {
            site.result = t[1];
        } else {
            throw new IllegalArgumentException("unknown site statement " + String.join(" ", t));
        }
    }

    private static void at(HookSpec.Site site, String[] t) {
        site.point = t[1];
        if (t[1].equals("head") || t[1].equals("return")) {
            return;
        }
        need(t, 3);
        if (t[1].equals("before-invoke") || t[1].equals("after-invoke") || t[1].equals("wrap-invoke")) {
            site.target = HookSpec.Ref.parse(t[2]);
        } else if (t[1].equals("before-insn")) {
            site.opcode = t[2];
        } else {
            throw new IllegalArgumentException("unknown point " + t[1]);
        }
        site.ordinal = t.length > 3 ? Integer.parseInt(t[3]) : -1;
    }

    private static void pass(HookSpec.Site site, String[] t) {
        for (int i = 1; i < t.length; i++) {
            if (t[i].equals("this") || t[i].equals("receiver")) {
                site.pass.add(new HookSpec.Pass(t[i], 0, null));
            } else if (t[i].equals("arg") && i + 1 < t.length) {
                site.pass.add(new HookSpec.Pass("arg", Integer.parseInt(t[++i]), null));
            } else if (t[i].equals("field") && i + 1 < t.length) {
                site.pass.add(new HookSpec.Pass("field", 0, t[++i]));
            } else {
                throw new IllegalArgumentException("bad pass item " + t[i]);
            }
        }
    }

    private static void accessLine(HookSpec.Access access, String[] t) {
        need(t, 2);
        access.kind = t[0];
        if (t[0].equals("field")) {
            int hash = t[1].indexOf('#');
            if (hash < 1 || t[1].indexOf('(') >= 0) {
                throw new IllegalArgumentException("not a field reference: " + t[1]);
            }
            access.member = new HookSpec.Ref(t[1].substring(0, hash), t[1].substring(hash + 1), null);
        } else if (t[0].equals("static") || t[0].equals("virtual")) {
            access.member = HookSpec.Ref.parse(t[1]);
        } else {
            throw new IllegalArgumentException("accessors are static, virtual or field, not " + t[0]);
        }
    }

    private static void check(HookSpec spec) {
        if (spec.loader == null || spec.version != 0 || spec.game == null || spec.names == null) {
            throw new IllegalArgumentException("header needs hooks, version 0, game and names");
        }
        for (HookSpec.Site site : spec.sites) {
            if (site.in == null || site.point == null) {
                throw new IllegalArgumentException("line " + site.line + ": site needs in and at");
            }
            boolean receiver = false;
            for (int i = 0; i < site.pass.size(); i++) {
                receiver |= site.pass.get(i).kind.equals("receiver") && i == 0;
            }
            if (receiver && !site.point.equals("after-invoke")) {
                throw new IllegalArgumentException("line " + site.line + ": receiver needs after-invoke");
            }
            boolean intArg = !site.pass.isEmpty() && site.pass.get(0).kind.equals("arg");
            if (site.result.equals("int-arg") && (!site.point.equals("head") || !intArg)) {
                throw new IllegalArgumentException("line " + site.line + ": int-arg needs head and a first arg pass");
            }
            if (site.result.equals("cancel") && !site.point.equals("head")) {
                throw new IllegalArgumentException("line " + site.line + ": cancel needs head");
            }
            if (site.point.equals("wrap-invoke") && !site.result.equals("none")) {
                throw new IllegalArgumentException("line " + site.line + ": wrap-invoke takes no result");
            }
        }
    }

    private static void need(String[] t, int count) {
        if (t.length < count) {
            throw new IllegalArgumentException("expected " + count + " tokens: " + String.join(" ", t));
        }
    }
}
