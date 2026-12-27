package lazuria.tests.accept.rendered.eye;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.Display;

/**
 * The eye's script, one command per line, run in order; lines appended while the game runs are read too.
 * Places are GUI units, as the game lays a screen out: {@code 12} from the left or top, {@code c-20} from the
 * centre, {@code e-5} from the right or bottom edge. Commands: {@code sleep MS}, {@code until
 * ingame|world|open|screen NAME[|NAME] [seconds]}, {@code shot NAME}, {@code at X Y}, {@code click [button]}, {@code press b},
 * {@code release b}, {@code wheel n}, {@code button LABEL} (clicks it), {@code slot N} (points at it), {@code key
 * NAME}, {@code down NAME}, {@code up NAME}, {@code type TEXT}, {@code turn DX DY}, {@code size W H},
 * {@code dump}, {@code get a.b} (a field from the game object on; a number is a place in an array, {@code @a/b/Type.c} a static field), {@code gl} (the driver and the GL state), {@code textures WIDTH}
 * (lists those at least that wide), {@code texture ID NAME} (saves one), {@code proof ACTION} (the loader's proof script),
 * {@code tile X Y Z} (the block entity there, with its own simple fields), {@code chunks} (each chunk this client holds
 * about the player, and the sections waiting to be drawn), {@code resource PATH} (where the game finds a file), {@code fly X Y Z} (over the roofs), {@code say TEXT} (a mark in the log), {@code quit}.
 */
final class EyeScript {
    /** The screens a mod shows where the game would stop after an error (a classic pack's {@code GuiException}). */
    private static final java.util.regex.Pattern CRASHED = java.util.regex.Pattern.compile("GuiException|FatalError|Crash");

    private final Path file;
    private final EyeGame game;
    private final ArrayDeque<Runnable> later = new ArrayDeque<>();
    private int read;
    private long resume;
    private String waiting;
    private long patience;

    EyeScript(Path file, EyeGame game) {
        this.file = file;
        this.game = game;
    }

    /** Runs what is due at this frame: at most one step, so the game sees each step for at least a frame. */
    void frame() throws IOException {
        if (CRASHED.matcher(game.screenName()).find()) {
            Eye.shot("crashed");
            Eye.quit(6, "the game shows its crash screen " + game.screenName());
        }
        if (System.currentTimeMillis() < resume) {
            return;
        }
        if (waiting != null) {
            String what = waiting;
            boolean late = System.currentTimeMillis() > patience;
            if (!late && !reached(what)) {
                return;
            }
            waiting = null;
            if (late) {
                throw new IllegalStateException("waited in vain: until " + what + "; the screen is " + game.screenName());
            }
        }
        if (!later.isEmpty()) {
            later.poll().run();
            return;
        }
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        if (read < lines.size()) {
            String line = lines.get(read++).trim();
            if (!line.isEmpty() && !line.startsWith("#")) {
                Eye.say("> " + line);
                run(line.split(" +"), line);
            }
        }
    }

    private boolean reached(String what) {
        if (what.equals("ingame")) {
            return game.inWorld() && game.screen() == null;
        }
        if (what.equals("world") || what.equals("open")) {
            return what.equals("open") ? game.screen() != null : game.inWorld();
        }
        for (String name : what.split("\\|")) {
            if (game.screenName().contains(name)) {
                return true;
            }
        }
        return false;
    }

    private void run(String[] w, String line) throws IOException {
        String rest = line.length() > w[0].length() ? line.substring(w[0].length() + 1) : "";
        switch (w[0]) {
            case "sleep":
                resume = System.currentTimeMillis() + Long.parseLong(w[1]);
                break;
            case "until":
                boolean screen = w[1].equals("screen");
                int seconds = screen ? 3 : 2;
                waiting = screen ? w[2] : w[1];
                patience = System.currentTimeMillis() + 1000L * (w.length > seconds ? Integer.parseInt(w[seconds]) : 60);
                break;
            case "shot":
                Eye.shot(w[1]);
                break;
            case "at":
                point(w[1], w[2]);
                break;
            case "click":
                click(w.length > 1 ? Integer.parseInt(w[1]) : 0);
                break;
            case "press":
            case "release":
                EyeInput.button(Integer.parseInt(w[1]), w[0].equals("press"));
                break;
            case "wheel":
                EyeInput.wheel(Integer.parseInt(w[1]));
                break;
            case "button":
                button(rest);
                break;
            case "slot":
                int[] centre = game.slot(Integer.parseInt(w[1]));
                point(String.valueOf(centre[0]), String.valueOf(centre[1]));
                break;
            case "key":
                EyeInput.key(key(w[1]), typed(w[1]), true);
                later.add(() -> EyeInput.key(key(w[1]), (char) 0, false));
                break;
            case "down":
            case "up":
                EyeInput.key(key(w[1]), typed(w[1]), w[0].equals("down"));
                break;
            case "type":
                for (char c : rest.toCharArray()) {
                    int code = code(c);
                    later.add(() -> EyeInput.key(code, c, true));
                    later.add(() -> EyeInput.key(code, (char) 0, false));
                }
                break;
            case "turn":
                EyeInput.turn(Integer.parseInt(w[1]), Integer.parseInt(w[2]));
                break;
            case "size":
                Eye.resize(Integer.parseInt(w[1]), Integer.parseInt(w[2]));
                break;
            case "dump":
                game.describe().forEach(Eye::say);
                break;
            case "get":
                Eye.say(w[1] + " = " + game.value(w[1]));
                break;
            case "gl":
                Eye.say(Eye.driver());
                Eye.say(Eye.state());
                break;
            case "say":
                break;
            case "textures":
                Eye.textures(Integer.parseInt(w[1]));
                break;
            case "texture":
                Eye.texture(Integer.parseInt(w[1]), w[2]);
                break;
            case "tile":
                game.world().tile(Integer.parseInt(w[1]), Integer.parseInt(w[2]), Integer.parseInt(w[3])).forEach(Eye::say);
                break;
            case "resource":
                Eye.say(rest + " is " + EyeGame.loader().getResource(rest) + " of " + java.util.Collections.list(
                        EyeGame.loader().getResources(rest)));
                break;
            case "chunks":
                game.world().chunks().forEach(Eye::say);
                break;
            case "fly":
                fly(Double.parseDouble(w[1]), Double.parseDouble(w[2]), Double.parseDouble(w[3]));
                break;
            case "proof":
                game.proof(rest);
                break;
            case "quit":
                Eye.quit(0, "the script is done");
                break;
            default:
                throw new IllegalStateException("unknown command: " + line);
        }
    }

    /** Over the roofs to a place, in steps a host takes for a flying player's. */
    private void fly(double x, double y, double z) {
        double[] at = game.place();
        double over = Math.max(100, Math.max(at[1], y));
        double[][] corners = {{at[0], over, at[2]}, {x, over, z}, {x, y, z}};
        for (double[] to : corners) {
            double[] from = at;
            double length = Math.sqrt(Math.pow(to[0] - from[0], 2) + Math.pow(to[1] - from[1], 2) + Math.pow(to[2] - from[2], 2));
            int steps = (int) Math.ceil(length / 1.5);
            for (int i = 1; i <= steps; i++) {
                double part = (double) i / steps;
                String step = "move " + (from[0] + (to[0] - from[0]) * part) + " " + (from[1] + (to[1] - from[1]) * part) + " "
                        + (from[2] + (to[2] - from[2]) * part);
                later.add(() -> game.proof(step));
            }
            at = to;
        }
    }

    private void click(int button) {
        EyeInput.button(button, true);
        resume = System.currentTimeMillis() + 120; // as long as a finger: a screen may read the button each tick
        later.add(() -> EyeInput.button(button, false));
    }

    private void button(String label) {
        for (Object[] b : game.buttons()) {
            if (((String) b[4]).toLowerCase(Locale.ROOT).contains(label.toLowerCase(Locale.ROOT))) {
                point(String.valueOf((int) b[0] + (int) b[2] / 2), String.valueOf((int) b[1] + (int) b[3] / 2));
                later.add(() -> click(0));
                return;
            }
        }
        throw new IllegalStateException("no button '" + label + "' on " + game.screenName());
    }

    private void point(String x, String y) {
        int scale = game.scale(Display.getWidth(), Display.getHeight());
        EyeInput.move(place(x, Display.getWidth(), scale), place(y, Display.getHeight(), scale));
    }

    private static int place(String at, int size, int scale) {
        char from = at.charAt(0);
        if (from != 'c' && from != 'e') {
            return Integer.parseInt(at) * scale;
        }
        return (from == 'c' ? size / 2 : size) + (at.length() > 1 ? Integer.parseInt(at.substring(1)) * scale : 0);
    }

    private static int key(String name) {
        int key = Keyboard.getKeyIndex(name.toUpperCase(Locale.ROOT));
        if (key == Keyboard.KEY_NONE) {
            throw new IllegalStateException("no key " + name);
        }
        return key;
    }

    private static char typed(String name) {
        return name.length() == 1 ? name.toLowerCase(Locale.ROOT).charAt(0) : name.equalsIgnoreCase("return") ? '\r'
                : name.equalsIgnoreCase("back") ? '\b' : 0;
    }

    private static int code(char c) {
        String name = c == ' ' ? "SPACE" : c == '.' ? "PERIOD" : c == '/' ? "SLASH" : c == ':' ? "COLON"
                : c == '-' ? "MINUS" : String.valueOf(c);
        return Keyboard.getKeyIndex(name.toUpperCase(Locale.ROOT));
    }
}
