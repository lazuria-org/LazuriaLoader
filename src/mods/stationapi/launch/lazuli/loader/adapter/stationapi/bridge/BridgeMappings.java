package lazuli.loader.adapter.stationapi.bridge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The join of the Babric intermediary and Calamus gen2 for one game version, through the official
 * names both carry. Classes join on their client or server official name; members join on owner,
 * official name and descriptor. The join fails closed: each class on either side must pair with
 * exactly one class on the other, and each Babric {@code field_N} or {@code method_N} must name
 * exactly one Calamus member, so those names can be rewritten without knowing their owner.
 */
public final class BridgeMappings {
    static final Pattern MEMBER_TOKEN = Pattern.compile("(?:field|method)_[0-9]+");
    private static final Pattern OBJECT = Pattern.compile("L([^;]+);");

    private final Map<String, String> classes = new TreeMap<>();
    private final Map<String, String> members = new TreeMap<>();
    /**
     * Babric classes whose member names are not Babric tokens yet change (the argo library), with the
     * classes of their packages: a reference through a subclass that declares nothing still needs its owner.
     */
    private final Set<String> ownerBound = new TreeSet<>();
    private final Set<String> packages = new TreeSet<>();
    /** Members by {@code owner|kind|name|desc}, and by {@code kind|name|desc} alone. */
    private final Map<String, Set<String>> owned = new HashMap<>();
    private final Map<String, Set<String>> family = new HashMap<>();

    private BridgeMappings() {
    }

    public static BridgeMappings join(TinyFile babric, TinyFile calamus) {
        BridgeMappings result = new BridgeMappings();
        Map<String, TinyFile.Type> pairs = result.joinClasses(babric, calamus);
        result.joinMembers(babric, calamus, pairs);
        return result;
    }

    private Map<String, TinyFile.Type> joinClasses(TinyFile babric, TinyFile calamus) {
        int bi = babric.column("intermediary");
        int bc = babric.column("clientOfficial");
        int bs = babric.column("serverOfficial");
        int ci = calamus.column("intermediary");
        Map<String, TinyFile.Type> byClient = index(calamus, calamus.column("clientOfficial"));
        Map<String, TinyFile.Type> byServer = index(calamus, calamus.column("serverOfficial"));
        Map<String, TinyFile.Type> pairs = new HashMap<>();
        Set<String> used = new HashSet<>();
        for (TinyFile.Type type : babric.types) {
            String name = type.name(bi);
            TinyFile.Type server = byServer.get(type.name(bs));
            TinyFile.Type client = byClient.get(type.name(bc));
            if (server != null && client != null && server != client) {
                throw new BridgeException("Babric " + name + " joins two Calamus classes: " + server.name(ci) + ", "
                        + client.name(ci));
            }
            TinyFile.Type match = server != null ? server : client;
            if (match == null) {
                throw new BridgeException("Babric " + name + " joins no Calamus class");
            }
            if (!used.add(match.name(ci))) {
                throw new BridgeException("Calamus " + match.name(ci) + " joins two Babric classes");
            }
            pairs.put(name, match);
            classes.put(name, match.name(ci));
            packages.add(name.substring(0, name.lastIndexOf('/') + 1));
        }
        if (used.size() != calamus.types.size()) {
            throw new BridgeException((calamus.types.size() - used.size()) + " Calamus classes join no Babric class");
        }
        return pairs;
    }

    private static Map<String, TinyFile.Type> index(TinyFile mappings, int column) {
        Map<String, TinyFile.Type> index = new HashMap<>();
        for (TinyFile.Type type : mappings.types) {
            if (!type.name(column).isEmpty() && index.put(type.name(column), type) != null) {
                throw new BridgeException("two classes share the official name " + type.name(column));
            }
        }
        return index;
    }

    private void joinMembers(TinyFile babric, TinyFile calamus, Map<String, TinyFile.Type> pairs) {
        int bi = babric.column("intermediary");
        int[] bSides = {babric.column("clientOfficial"), babric.column("serverOfficial")};
        int[] cSides = {calamus.column("clientOfficial"), calamus.column("serverOfficial")};
        int ci = calamus.column("intermediary");
        Map<String, Set<String>> found = new TreeMap<>();
        for (TinyFile.Type type : babric.types) {
            Map<String, String> target = memberIndex(pairs.get(type.name(bi)), cSides, ci);
            for (TinyFile.Member member : type.members) {
                String name = member.name(bi);
                String desc = desc(member.desc);
                Set<String> names = found.computeIfAbsent(name, key -> new TreeSet<>());
                for (int side = 0; side < 2; side++) {
                    String official = member.name(bSides[side]);
                    String hit = official.isEmpty() || official.equals(name) ? null
                            : target.get(side + "|" + member.kind + "|" + official + "|" + desc);
                    if (hit != null) {
                        names.add(hit);
                    }
                }
                if (!MEMBER_TOKEN.matcher(name).matches() && !names.isEmpty()) {
                    String key = member.kind + "|" + name + "|" + member.desc;
                    owned.computeIfAbsent(type.name(bi) + "|" + key, k -> new TreeSet<>()).addAll(names);
                    family.computeIfAbsent(key, k -> new TreeSet<>()).addAll(names);
                    if (!names.equals(Collections.singleton(name))) {
                        ownerBound.add(type.name(bi));
                    }
                }
            }
        }
        bindPackages();
        for (Map.Entry<String, Set<String>> entry : found.entrySet()) {
            if (!MEMBER_TOKEN.matcher(entry.getKey()).matches()) {
                continue;
            }
            if (entry.getValue().size() != 1) {
                throw new BridgeException("Babric " + entry.getKey() + " names " + entry.getValue().size()
                        + " Calamus members: " + entry.getValue());
            }
            members.put(entry.getKey(), entry.getValue().iterator().next());
        }
    }

    /** A library's classes reach each other's members by inheritance: their whole package is owner-bound. */
    private void bindPackages() {
        Set<String> boundPackages = new TreeSet<>();
        for (String type : ownerBound) {
            boundPackages.add(type.substring(0, type.lastIndexOf('/') + 1));
        }
        for (String type : classes.keySet()) {
            if (boundPackages.contains(type.substring(0, type.lastIndexOf('/') + 1))) {
                ownerBound.add(type);
            }
        }
    }

    private static Map<String, String> memberIndex(TinyFile.Type type, int[] sides, int intermediary) {
        Map<String, String> index = new HashMap<>();
        for (TinyFile.Member member : type.members) {
            for (int side = 0; side < 2; side++) {
                if (!member.name(sides[side]).isEmpty()) {
                    index.put(side + "|" + member.kind + "|" + member.name(sides[side]) + "|" + member.desc,
                            member.name(intermediary));
                }
            }
        }
        return index;
    }

    /** A Babric descriptor in Calamus names. */
    String desc(String desc) {
        Matcher matcher = OBJECT.matcher(desc);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            String name = classes.get(matcher.group(1));
            matcher.appendReplacement(out, Matcher.quoteReplacement("L" + (name == null ? matcher.group(1) : name) + ";"));
        }
        return matcher.appendTail(out).toString();
    }

    /** The Calamus name of a Babric class (internal form), or null. */
    public String mapClass(String babric) {
        return classes.get(babric);
    }

    /** The Calamus name of a Babric {@code field_N} or {@code method_N}, or null. */
    public String mapMember(String babric) {
        return members.get(babric);
    }

    /**
     * The Calamus name of a member reached through an owner-bound class: the member that class declares,
     * else the one Calamus name the owner-bound classes give that name and descriptor. The mappings list
     * a member only on its declaring class, so an inherited reference takes the second path. A name no
     * row lists keeps its name; a name with two Calamus names fails closed.
     */
    String mapOwnedMember(String owner, char kind, String name, String desc, String entry) {
        String key = kind + "|" + name + "|" + desc;
        Set<String> hit = owned.get(owner + "|" + key);
        if (hit == null) {
            hit = family.get(key);
        }
        if (hit == null) {
            return name; // neither mapping renames it: a constructor, or a method of java.lang.Object
        }
        if (hit.size() != 1) {
            throw new BridgeException(entry + " reaches " + owner + "." + name + desc + ", which names " + hit.size()
                    + " Calamus members");
        }
        return hit.iterator().next();
    }

    public boolean ownerBound(String babricClass) {
        return ownerBound.contains(babricClass);
    }

    /** Package prefixes ({@code net/minecraft/}) of the Babric class names, longest first. */
    List<String> packages() {
        List<String> sorted = new ArrayList<>(packages);
        sorted.sort((a, b) -> b.length() != a.length() ? b.length() - a.length() : a.compareTo(b));
        return sorted;
    }

    public Map<String, String> classes() {
        return Collections.unmodifiableMap(classes);
    }

    public Map<String, String> members() {
        return Collections.unmodifiableMap(members);
    }
}
