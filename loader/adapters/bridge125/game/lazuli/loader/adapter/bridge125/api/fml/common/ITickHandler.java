package lazuli.loader.adapter.bridge125.api.fml.common;

import java.util.EnumSet;

/**
 * Forge ModLoader 1.2.5's tick handler ({@link FMLCommonHandler#registerTickHandler}): started and ended
 * at each tick of the kinds its {@link #ticks()} names, with the kinds that run.
 */
public interface ITickHandler {
    void tickStart(EnumSet<TickType> type, Object... tickData);

    void tickEnd(EnumSet<TickType> type, Object... tickData);

    EnumSet<TickType> ticks();

    String getLabel();
}
