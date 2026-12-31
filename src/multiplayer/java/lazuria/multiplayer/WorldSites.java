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

    static void protection(AdapterContext context) {
        EventBus events = context.events();
        for (String id : new String[] {"guard.block", "guard.block-data", "guard.data"}) {
            events.on(id, 0, e -> {
                boolean data = id.equals("guard.data");
                int block = data ? -1 : (Integer) e.arg(4);
                int meta = data ? (Integer) e.arg(4) : e.argCount() == 6 ? (Integer) e.arg(5) : 0;
                if (hooks(context).refuse(e.arg(0), (Integer) e.arg(1), (Integer) e.arg(2), (Integer) e.arg(3),
                        block, meta)) e.result(Boolean.TRUE);
            });
        }
        for (String id : new String[] {"guard.tile-access", "guard.tile-set", "guard.tile-remove"}) {
            events.on(id, 0, e -> {
                if (hooks(context).refuseTile(e.arg(0), (Integer) e.arg(1), (Integer) e.arg(2),
                        (Integer) e.arg(3), id.equals("guard.tile-access"))) e.result(Boolean.TRUE);
            });
        }
        events.on("guard.piston", 0, e -> {
            if (hooks(context).vetoPiston(e.arg(0), (Integer) e.arg(1), (Integer) e.arg(2), (Integer) e.arg(3),
                    (Integer) e.arg(4), (Integer) e.arg(5))) e.result(Boolean.TRUE);
        });
        events.on("guard.read", 0, e -> hooks(context).machineOwner(e.arg(0), e.arg(1), false));
        events.on("guard.save", 0, e -> hooks(context).machineOwner(e.arg(0), e.arg(1), true));
        events.on("guard.install", 0, e -> hooks(context).installed(e.arg(0), (Integer) e.arg(1),
                (Integer) e.arg(2), (Integer) e.arg(3), e.arg(4)));
        events.on("guard.harvest", 0, e -> e.result(hooks(context).harvest(e.arg(0), (Integer) e.arg(1),
                (Integer) e.arg(2), (Integer) e.arg(3))));
        events.on("guard.harvest-end", 0, e -> hooks(context).endHarvest());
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
