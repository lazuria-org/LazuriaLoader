package lazuli.loader.adapter.host;

import lazuli.loader.spi.AdapterContext;

/**
 * A dedicated host has no window, so its frames draw no world. Drawing ran the world and entity
 * renderers on the null GL every frame, mods' renderers among them: one that fails on a guest's held
 * item there wrote its stack trace every frame (an owner's host log grew to gigabytes). Only the
 * world part of the frame is skipped: the rest of it runs, since a loader's per-tick call to its
 * mods (ModLoader's) lives in the frame.
 */
public final class WorldDraw {
    private WorldDraw() {
    }

    /** Whether a client in this {@code host.mode} draws its world. */
    public static boolean drawsWorld(String mode) {
        return !mode.equals("dedicated");
    }

    /** Cancels the world's drawing on a host that draws none. */
    static void register(AdapterContext context, String mode) {
        if (!drawsWorld(mode)) {
            context.events().on("client.world-render", 0, e -> e.result(Boolean.TRUE));
        }
    }
}
