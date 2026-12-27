package lazuli.loader.spi;

/** Event ids of the mod lifecycle, fired in this order at the init site. */
public final class Lifecycle {
    /** Before any adapter loads its mods' main classes. */
    public static final String PRE_INIT = "mod.pre-init";
    /** Adapters instantiate and register their mods. */
    public static final String INIT = "mod.init";
    /** After every {@link #INIT} listener. */
    public static final String POST_INIT = "mod.post-init";
    /** The last lifecycle event; registries are complete. */
    public static final String FINISHED = "init.finished";

    /** Server: in {@code startServer}, right after the console command handler exists. */
    public static final String SERVER_STARTED = "server.started";
    /** Server: once per run-loop pass, before that pass's ticks. */
    public static final String SERVER_TICK = "server.tick";
    /** Client: at the end of the game's init, before the first frame. */
    public static final String CLIENT_STARTED = "client.started";
    /** Client: once per game tick, after the vanilla tick. */
    public static final String CLIENT_TICK = "client.tick";

    private Lifecycle() {
    }
}
