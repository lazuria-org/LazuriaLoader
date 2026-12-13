package lazuli.loader.adapter.bridge125.api;

/**
 * The 1.2.5 ModLoader {@code BaseMod}, relocated: a 1.2.5 mod's main class extends it once the
 * bridge has translated the archive. It carries the part of the 1.2.5 API the bridge runs: the mod
 * is constructed, then {@link #load()}, then {@link #modsLoaded()} after every mod has loaded, as
 * ModLoader 1.2.5 does. A mod that overrides a callback the bridge does not call yet is refused
 * before it loads.
 */
public abstract class BaseMod {
    public abstract String getVersion();

    public abstract void load();

    public void modsLoaded() {
    }

    public String getName() {
        return getClass().getName();
    }

    public String getPriorities() {
        return "";
    }

    @Override
    public String toString() {
        return getName() + " " + getVersion();
    }
}
