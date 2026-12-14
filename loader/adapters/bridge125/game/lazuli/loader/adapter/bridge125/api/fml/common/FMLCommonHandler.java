package lazuli.loader.adapter.bridge125.api.fml.common;

import java.util.logging.Logger;

/** The part of Forge ModLoader's common handler the bridge carries: its logger. */
public class FMLCommonHandler {
    private static final FMLCommonHandler INSTANCE = new FMLCommonHandler();
    private final Logger logger = Logger.getLogger("FML");

    public static FMLCommonHandler instance() {
        return INSTANCE;
    }

    public Logger getFMLLogger() {
        return logger;
    }
}
