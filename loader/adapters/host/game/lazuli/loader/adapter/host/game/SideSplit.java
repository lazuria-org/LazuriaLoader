package lazuli.loader.adapter.host.game;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashSet;
import lazuli.loader.adapter.host.PlayerTicks;
import lazuli.loader.spi.AdapterContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;

/** Connects {@link PlayerTicks} to the running host: a guest pass runs each guest in its player context. */
final class SideSplit {
    private static AdapterContext context;

    private SideSplit() {
    }

    static void start(AdapterContext adapter) {
        context = adapter;
    }

    static void install(HostSettings settings) {
        String field = null;
        java.util.Set<String> worlds = new HashSet<>();
        for (Field f : Minecraft.class.getDeclaredFields()) {
            field = f.getType() == ClientPlayerEntity.class ? f.getName() : field;
            if (net.minecraft.world.World.class.isAssignableFrom(f.getType())
                    || net.minecraft.client.gui.screen.Screen.class.isAssignableFrom(f.getType())) {
                worlds.add(f.getName());
            }
        }
        String once = settings.sideSplitOnce;
        PlayerTicks.install(call -> {
            Host host = Host.running;
            if (host == null || host.context != null) {
                return;
            }
            for (Guest g : host.playing()) {
                host.as(g.player, call);
            }
        }, Minecraft.class.getName().replace('.', '/'), field, worlds, SideSplit::game,
                new HashSet<>(Arrays.asList(once.isEmpty() ? new String[0] : once.split(","))));
    }

    private static boolean game(String runtimeName) {
        try {
            return context != null && context.gameClassBytes(runtimeName) != null;
        } catch (UnsupportedOperationException error) {
            return false;
        }
    }
}
