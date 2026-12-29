package lazuria.mods.bridge125.api;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.KeyBinding;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * ModLoader 1.2.5's key bindings ({@link ModLoader#registerKey}): a mod's binding joins the game's
 * options, so the controls screen lists it and the options file keeps its key, and at each game tick
 * with a world the mod's {@code keyboardEvent} hears of each key that went down, or that is held when
 * the mod asked for repeats. A key code below 0 is a mouse button ({@code code + 100}).
 */
final class Keys {
    private static final List<Object[]> BOUND = new ArrayList<>();

    private Keys() {
    }

    static synchronized void register(BaseMod mod, KeyBinding binding, boolean repeat) {
        Minecraft game = ModLoader.getMinecraftInstance();
        if (game != null && game.options != null) {
            KeyBinding[] known = game.options.keyBindings;
            if (!Arrays.asList(known).contains(binding)) {
                KeyBinding[] grown = Arrays.copyOf(known, known.length + 1);
                grown[known.length] = binding;
                game.options.keyBindings = grown;
                game.options.load();
            }
        }
        BOUND.add(new Object[] {mod, binding, new Press(repeat)});
    }

    /** A press used in a screen belongs to it until release, even for a repeating binding. */
    static final class Press {
        private final boolean repeat;
        private boolean held;
        private boolean used;

        Press(boolean repeat) {
            this.repeat = repeat;
        }

        boolean send(boolean down, boolean screen) {
            used = down && (screen || used);
            boolean send = down && !used && (!held || repeat);
            held = down;
            return send;
        }
    }

    /** Each bound key's state this tick, and the events of those that went down or repeat. */
    static void tick(Minecraft game) {
        List<Object[]> bound;
        synchronized (Keys.class) {
            bound = new ArrayList<>(BOUND);
        }
        for (Object[] key : bound) {
            KeyBinding binding = (KeyBinding) key[1];
            int code = binding.keyCode;
            boolean down = code < 0 ? code >= -100 && Mouse.isButtonDown(code + 100)
                    : code > 0 && code < Keyboard.KEYBOARD_SIZE && Keyboard.isKeyDown(code);
            if (((Press) key[2]).send(down, game.screen != null)) {
                ((BaseMod) key[0]).keyboardEvent(binding);
            }
        }
    }
}
