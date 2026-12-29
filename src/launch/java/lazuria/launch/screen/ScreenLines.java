package lazuria.launch.screen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What of all that the game and its mods print belongs on a server owner's screen, and in which words. A pack's start
 * prints some seven thousand lines, most of them a mod's own notes; the file keeps every one ({@link ServerScreen}).
 * A mod that fails while it starts is told once, at the end of the start; one that fails later as it happens, once.
 */
final class ScreenLines {
    enum Kind { INFO, GOOD, WARNING, ERROR, PROGRESS }

    static final class Shown {
        final Kind kind;
        final String text;
        /** How far a {@link Kind#PROGRESS} is, in percent, or -1 when nobody knows how much there is. */
        final int percent;

        Shown(Kind kind, String text, int percent) {
            this.kind = kind;
            this.text = text;
            this.percent = percent;
        }
    }

    private static final String HOST = "[host] ";
    private static final String LOADER = "[lazuria-loader] ";
    /** Notes for whoever works on the loader. */
    private static final Pattern QUIET = Pattern.compile("(side split|world time|conservation |CONSERVATION |block metadata"
            + " changes|blocks that work in|command \\w+: |dimension -?\\d+ opened|custom payloads |closing screen|Done: ).*");
    /** The official server's help begins with how to start the official server. */
    private static final Pattern NOT_OURS = Pattern.compile("To run the server without a gui.*| +java -Xmx.*nogui");
    private static final Pattern THROWN = Pattern.compile("(?:.*?: )?(Exception in thread \"[^\"]*\" )?((?:[a-z_][\\w$]*\\.)+"
            + "\\w*(?:Exception|Error|Throwable))(?:: (.*))?");
    private static final Pattern FRAME = Pattern.compile("\\s+at (?:[\\w.]+/)?([\\w.$]+)\\.([\\w$<>]+)\\(.*");
    private static final Pattern GIVEN = Pattern.compile("(java|javax|jdk|sun|net\\.minecraft|net\\.fabricmc|lazuria)\\..*|\\w{1,3}");
    /** The addresses these mods ask have been gone for years: no news to anybody. */
    private static final Pattern OFFLINE = Pattern.compile("java\\.net\\..*|javax\\.net\\..*|org\\.xml\\.sax\\..*");
    private static final Pattern NEWER = Pattern.compile("(?i).*(check\\w*(version|update)|(version|update)\\w*check).*");
    private static final Pattern JOINED = Pattern.compile("(\\S+) \\[.*] logged in with entity id .*");
    private static final Pattern LEFT = Pattern.compile("(\\S+) lost connection: (.*)");
    private static final Pattern STATS = Pattern.compile("stats tps=([0-9]+).*guests=([0-9]+).*");
    private static final int BEHIND = 15;

    /** Lines as the official server prints them, for a panel or a file. */
    private final boolean plain;
    private final Set<String> failed = new LinkedHashSet<>();
    private final Set<String> complained = new LinkedHashSet<>();
    private final Set<String> told = new HashSet<>();
    private int mods;
    private boolean up;
    private int behind;
    private String thrown;
    private boolean ends;

    ScreenLines(boolean plain) {
        this.plain = plain;
    }

    /** Whether the server came up. */
    boolean up() {
        return up;
    }

    List<Shown> of(String line) {
        List<Shown> out = new ArrayList<>();
        Matcher frame = FRAME.matcher(line);
        if (thrown != null && frame.matches()) {
            if (!GIVEN.matcher(frame.group(1)).matches()) {
                complain(out, frame.group(1) + "." + frame.group(2));
            }
            return out;
        }
        if (thrown != null && !line.startsWith("Caused by: ") && !line.startsWith("\t...")) {
            complain(out, null);
        }
        if (line.startsWith(HOST)) {
            host(out, line.substring(HOST.length()));
        } else if (line.startsWith("Preparing start region")) {
            add(out, Kind.INFO, line);
        } else if (line.startsWith("Mod Loaded: ")) {
            mods++;
            String name = line.substring("Mod Loaded: ".length());
            out.add(new Shown(Kind.PROGRESS, "Loading mods: " + mods + ", " + name, -1));
        } else if (line.contains("Failed to load mod from")) {
            failed.add(line.substring(line.indexOf("from") + 4).replace("\"", "").trim());
        } else if (line.startsWith(LOADER) || line.startsWith("lazuria-loader: ")) {
            loader(out, line.substring(line.indexOf(' ') + 1));
        } else if (line.startsWith("SEVERE: ") && !thrown(line.substring(8))) {
            thrown = line.substring(8);
            complain(out, null);
        } else {
            thrown(line);
        }
        return out;
    }

    private boolean thrown(String line) {
        Matcher m = THROWN.matcher(line);
        if (line.length() > 2000 || !m.matches()) {
            return false;
        }
        if (!OFFLINE.matcher(m.group(2)).matches() && !line.contains("http")) {
            String what = m.group(2).substring(m.group(2).lastIndexOf('.') + 1);
            thrown = m.group(3) == null ? what : what + ", " + m.group(3);
            ends = "Exception in thread \"main\" ".equals(m.group(1));
        }
        return true;
    }

    private void complain(List<Shown> out, String where) {
        String what = shorter(thrown) + (where == null ? "" : ", in " + where);
        thrown = null;
        if (where != null && NEWER.matcher(where).matches()) {
            return;
        }
        if (ends) {
            ends = false;
            add(out, Kind.ERROR, what);
        } else if (!up) {
            complained.add(where == null ? what : where);
        } else if (told.add(where == null ? what.replaceAll("[0-9]+", "#") : where)) {
            add(out, Kind.WARNING, "A mod failed and goes on: " + what + ". Told once.");
        }
    }

    private void loader(List<Shown> out, String text) {
        if (text.startsWith("Cannot start") || text.startsWith("the boot stopped")) {
            add(out, Kind.ERROR, text);
        } else if (up && text.contains("failed") && told.add(text.replaceAll("[0-9]+", "#"))) {
            add(out, Kind.WARNING, shorter(text));
        }
    }

    private void host(List<Shown> out, String text) {
        Matcher joined = JOINED.matcher(text);
        Matcher left = LEFT.matcher(text);
        Matcher stats = STATS.matcher(text);
        if (stats.matches()) {
            boolean slow = up && Integer.parseInt(stats.group(1)) < BEHIND && !"0".equals(stats.group(2));
            behind = slow ? behind + 1 : 0;
            if (behind % 5 == 1) { // a line a minute: again after five
                add(out, Kind.WARNING, "Can't keep up! " + stats.group(1) + " of 20 ticks a second.");
            }
        } else if (text.startsWith("Preparing spawn area: ")) {
            int percent = Integer.parseInt(text.replaceAll("[^0-9]", ""));
            out.add(new Shown(plain ? Kind.INFO : Kind.PROGRESS, plain ? text : "Preparing spawn area", percent));
        } else if (text.startsWith("opening world ")) {
            add(out, Kind.INFO, "Preparing level \"" + text.substring("opening world ".length()) + "\"");
        } else if (text.startsWith("Done (")) {
            done(out, text);
        } else if (!plain && joined.matches()) {
            add(out, Kind.GOOD, joined.group(1) + " joined the game");
        } else if (!plain && left.matches()) { // before the words of a failure: a player's game may have failed
            add(out, Kind.INFO, left.group(1) + farewell(left.group(2)));
        } else if (text.startsWith("crashed") || text.startsWith("**** FAILED")) {
            add(out, Kind.ERROR, text);
        } else if (text.startsWith("****") || text.startsWith("The server will make no attempt")
                || text.contains(" failed") || text.startsWith("cannot ")) {
            add(out, Kind.WARNING, text);
        } else if (!plain && text.trim().equals("Connected players:")) {
            add(out, Kind.INFO, "Nobody is online.");
        } else if (!QUIET.matcher(text).matches() && (plain || !NOT_OURS.matcher(text).matches())) {
            add(out, Kind.INFO, text);
        }
    }

    /** The game's words for a player's leaving say little: a game that fails says no goodbye. */
    private static String farewell(String why) {
        if (why.startsWith("game failed: ")) { // GameFailure.MARK: this one did say it
            return "'s " + why;
        }
        switch (why.replace("disconnect.", "")) {
            case "quitting":
                return " left the game";
            case "timeout":
                return " left the game: no answer for 30 seconds";
            case "genericReason":
            case "endOfStream":
                return " left the game without a goodbye: the game was closed or failed, or the line was cut";
            default:
                return " left the game: " + why;
        }
    }

    private void done(List<Shown> out, String text) {
        up = true;
        for (String mod : failed) {
            add(out, Kind.ERROR, "A mod did not load: " + mod);
        }
        if (!complained.isEmpty()) {
            add(out, Kind.WARNING, complained.size() + (complained.size() == 1 ? " mod reported a problem"
                    : " problems were reported by mods") + " while loading. The server runs; console.log has them.");
        }
        Matcher ns = Pattern.compile("Done \\(([0-9]+)ns\\)(.*)").matcher(text);
        add(out, Kind.GOOD, plain || !ns.matches() ? text : String.format(java.util.Locale.ROOT, "Done (%.1fs)%s",
                Long.parseLong(ns.group(1)) / 1e9, ns.group(2)));
    }

    /** What mods reported during the start, for the file's summary. */
    Set<String> complaints() {
        return Collections.unmodifiableSet(complained);
    }

    private static void add(List<Shown> out, Kind kind, String text) {
        out.add(new Shown(kind, text, -1));
    }

    private static String shorter(String text) {
        return text.length() > 160 ? text.substring(0, 157) + "..." : text;
    }
}
