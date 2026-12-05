package lazuli.loader.idl;

import java.util.ArrayList;
import java.util.List;

/**
 * Writes the site table lazuli-recomp reads to insert hooks while translating the official JAR:
 * {@code lazuli-hook-sites 0}, one tab-separated row per site and side, in official names. The
 * format is in {@code loader/docs/HOOK_IDL.md}; the recompiler side that reads it is a stub.
 */
public final class LazuliBackend {
    private LazuliBackend() {
    }

    public static List<String> table(HookSpec spec, Resolver server, Resolver client, String sitesClass) {
        List<String> out = new ArrayList<>();
        out.add("lazuli-hook-sites 0 " + spec.game);
        for (HookSpec.Site site : spec.sites) {
            for (String side : sides(site.side)) {
                Resolver r = side.equals("server") ? server : client;
                HookSpec.Ref in = r.requireMapped(site.in, r.method(site.in));
                String target = site.target == null ? (site.opcode == null ? "-" : site.opcode)
                        : r.method(site.target).toString();
                out.add(String.join("\t", "site", site.id, side, in.owner, in.name, in.descriptor, site.point,
                        target, Integer.toString(site.ordinal), pass(site, r), site.result,
                        sitesClass + "#" + JavaBackend.dispatcher(site) + JavaBackend.dispatcherDescriptor(site, r)));
            }
        }
        for (HookSpec.Access access : spec.accesses) {
            for (String side : sides(access.side)) {
                Resolver r = side.equals("server") ? server : client;
                HookSpec.Ref member = r.requireMapped(access.member, r.method(access.member));
                out.add(String.join("\t", "access", access.id, side, access.kind, member.owner, member.name,
                        member.descriptor));
            }
        }
        return out;
    }

    static List<String> sides(String side) {
        List<String> out = new ArrayList<>();
        if (!side.equals("client")) {
            out.add("server");
        }
        if (!side.equals("server")) {
            out.add("client");
        }
        return out;
    }

    private static String pass(HookSpec.Site site, Resolver r) {
        StringBuilder out = new StringBuilder();
        for (HookSpec.Pass pass : site.pass) {
            out.append(out.length() == 0 ? "" : " ");
            if (pass.kind.equals("arg")) {
                out.append("arg:").append(pass.index);
            } else if (pass.kind.equals("field")) {
                HookSpec.Ref field = r.field(site.in.owner, pass.field);
                out.append("field:").append(field.name).append(':').append(field.descriptor);
            } else {
                out.append(pass.kind);
            }
        }
        return out.length() == 0 ? "-" : out.toString();
    }
}
