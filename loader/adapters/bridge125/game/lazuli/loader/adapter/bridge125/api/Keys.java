package lazuli.loader.adapter.bridge125.api;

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
        BOUND.add(new Object[] {mod, binding, repeat, false});
    }

    /** Each bound key's state this tick, and the events of those that went down or repeat. */
    static void tick() {
        List<Object[]> bound;
        synchronized (Keys.class) {
            bound = new ArrayList<>(BOUND);
        }
        for (Object[] key : bound) {
            KeyBinding binding = (KeyBinding) key[1];
            boolean down = binding.keyCode < 0 ? Mouse.isButtonDown(binding.keyCode + 100)
                    : Keyboard.isKeyDown(binding.keyCode);
            boolean was = (Boolean) key[3];
            key[3] = down;
            if (down && (!was || (Boolean) key[2])) {
                ((BaseMod) key[0]).keyboardEvent(binding);
            }
        }
    }
}
