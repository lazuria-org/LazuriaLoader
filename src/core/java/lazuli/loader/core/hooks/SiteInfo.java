package lazuli.loader.core.hooks;

/** One generated hook site: its event id, side and the intermediary name of the class it patches. */
public final class SiteInfo {
    public final String id;
    /** {@code server}, {@code client} or {@code both}. */
    public final String side;
    public final String owner;

    public SiteInfo(String id, String side, String owner) {
        this.id = id;
        this.side = side;
        this.owner = owner;
    }

    public boolean on(lazuli.loader.spi.Side current) {
        return side.equals("both") || side.equalsIgnoreCase(current.name());
    }
}
