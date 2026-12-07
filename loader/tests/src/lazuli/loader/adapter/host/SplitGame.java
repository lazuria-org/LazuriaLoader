package lazuli.loader.adapter.host;

/** A stand-in for the game's {@code Minecraft}: its player and world fields, as the side split reads them. */
public final class SplitGame {
    public Object player = "host";
    public Object world = "overworld";
}
