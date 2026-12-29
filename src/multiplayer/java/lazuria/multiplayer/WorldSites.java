package lazuria.multiplayer;

import lazuria.api.AdapterContext;
import lazuria.api.EventBus;
import lazuria.api.LoaderException;
import lazuria.multiplayer.modcode.ModQuietSets;

/**
 * Where a host hears of what mods do in its world: a block set without a word (rule {@code blocks.quiet-mod-set}), a
 * block entity's and an entity's tick (rule {@code faults.tick-isolated}), the chunks kept ticking (rule
 * {@code chunks.kept-by-mod}).
 */
final class WorldSites {
    private static WorldHooks hooks;

    private WorldSites() {
    }

    static void register(AdapterContext context) {
        EventBus events = context.events();
        ModQuietSets.register(context, () -> hooks(context).quietSetter());
        events.on("world.ticking-chunks", 0, e -> hooks(context).tickingChunks(e.arg(0)));
    }

    /** A solo game needs the three tick calls without starting a host or taking over any network traffic. */
    static void ticks(AdapterContext context) {
        EventBus events = context.events();
        events.on("world.block-entity-runs", 0, e -> e.result(hooks(context).blockEntityRuns(e.arg(0))));
        events.on("world.entity-runs", 0, e -> e.result(hooks(context).entityRuns(e.arg(0), false)));
        events.on("world.entity-rides", 0, e -> e.result(hooks(context).entityRuns(e.arg(0), true)));
    }

    private static synchronized WorldHooks hooks(AdapterContext context) {
        if (hooks == null) {
            try {
                hooks = (WorldHooks) Class.forName("lazuria.multiplayer.game.world.WorldBridge", true,
                        context.classPath().gameLoader()).getConstructor(AdapterContext.class).newInstance(context);
            } catch (ReflectiveOperationException error) {
                throw new LoaderException("host.world", error.toString(), error);
            }
        }
        return hooks;
    }
}
