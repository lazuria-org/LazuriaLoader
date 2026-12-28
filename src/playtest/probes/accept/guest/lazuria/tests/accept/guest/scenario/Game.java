package lazuria.tests.accept.guest.scenario;

import java.util.List;

/**
 * What a scenario asks of the game it runs in: the original 1.2.5 client with ModLoader and Forge (the oracle), or
 * Beta 1.7.3 with the 1.2.5 bridge. Each side writes this in its own game's names; {@link Scenario} holds the
 * schedule and {@link Recorder} the trace, so both sides run the same steps and write the same trace format.
 * Coordinates are absolute; a stack is {@code {id, damage, count}}, or null for none.
 */
public interface Game {
    /** The name of the biome the world generates at the column ({@code Forest}, {@code Plains}, ...). */
    String biome(int x, int z);

    void setBlock(int x, int y, int z, int id, int meta);

    int block(int x, int y, int z);

    int meta(int x, int y, int z);

    /** The block's translation key, or {@code #<id>} when the block table holds none. */
    String blockName(int id);

    /** The item's translation key for that damage, or {@code #<id>} when the item table holds none. */
    String itemName(int id, int damage);

    /** The block entity's save data as NBT bytes (an unnamed root compound), or null when there is none. */
    byte[] blockEntity(int x, int y, int z);

    void teleport(double x, double y, double z, float yaw, float pitch);

    /** Turns the player where it stands, so its eyes look at the place. */
    void aim(double x, double y, double z);

    /** Puts the stack in the player's selected hotbar slot. */
    void hold(int[] stack);

    /** Selects a hotbar slot, 0 to 8. */
    void select(int slot);

    /** Right-clicks the block's face with the held stack, as single player's use does; the game's answer. */
    boolean use(int x, int y, int z, int side);

    /** Right-clicks the air with the held stack. */
    void useItem();

    void startMining(int x, int y, int z, int side);

    /** Lets go of the mining button. */
    void stopMining();

    /** One tick of mining; true once the block is gone. */
    boolean mining(int x, int y, int z, int side);

    /** Sets a slot of the block's inventory and marks it changed; false when the block holds no inventory. */
    boolean put(int x, int y, int z, int slot, int[] stack);

    /** Sets a slot of the player's inventory (0 to 35 main, 36 to 39 armor). */
    void give(int slot, int[] stack);

    /** Puts an enchantment of 1.2.5's or a mod's, by its number, on what lies in a slot, as a table writes it. */
    default void enchant(int slot, int id, int level) {
        throw new UnsupportedOperationException("enchant");
    }

    void cursor(int[] stack);

    /** Clicks a slot of the menu the player has open, as a click in its screen does. */
    void click(int slot, int button, boolean shift);

    void closeScreen();

    /** Presses the open screen's button of that id, as a click on it does; false when it has none. */
    boolean button(int id);

    /** Clicks the open screen that far from its middle, in its own pixels; false when none is open. */
    boolean mouse(int fromMiddleX, int fromMiddleY, int button);

    /** Types a key, by its number and character, on the open screen; false when none is open. */
    boolean typeKey(int code, char typed);

    /** The open screen's class, or null. */
    String screen();

    /** The stacks of the open menu's slots (the player's own menu when none is open). */
    List<int[]> menu();

    /** The player's inventory: 36 main slots, then 4 armor slots. */
    List<int[]> inventory();

    int[] cursorStack();

    /** Each entity but the player within the box: its save data as NBT bytes (with its type id). */
    List<byte[]> entities(int x0, int y0, int z0, int x1, int y1, int z1);

    /** Drops the stack as an item entity at the place, standing still (an item thrown into a crucible). */
    void drop(double x, double y, double z, int[] stack);

    /** Spawns the entity of that save id at the place; false when the game has no such entity. */
    boolean spawn(String id, double x, double y, double z);

    /** Pushes the entity nearest the place (within 3 blocks) by that velocity; false when none is there. */
    boolean push(double x, double y, double z, double vx, double vy, double vz);

    /** The player right-clicks the entity nearest the place (within 3 blocks); false when none is there. */
    boolean interact(double x, double y, double z);

    /** Holds the player's sneak key down, or lets it go, as the next use sees it. */
    void sneak(boolean down);

    /**
     * Presses a key of the keyboard, by its LWJGL number, or a mouse button (-100 the left, -99 the right), or lets it
     * go: it stays down in between.
     */
    void key(int code, boolean down);

    /** Turns the mouse's wheel by so many notches, away from the player when above 0; the game reads it in its next tick. */
    void wheel(int notches);

    /** The player hits the entity nearest the place (within 3 blocks) with what it holds; false when none is there. */
    boolean attack(double x, double y, double z);

    /** Heals the player by that many half hearts, up to its most. */
    void heal(int amount);

    /** The player's save data as NBT bytes. */
    byte[] player();

    /** Where the player's feet are: x, y, z. */
    double[] feet();

    /** The save data of a stack the player carries (slots as {@link #give}) as NBT bytes, or null for none. */
    byte[] carried(int slot);

    /** No rain or thunder, for the next ten minutes of game time. */
    void calm();

    /** Rain and no thunder, for the next ten minutes of game time. */
    void rain();

    /** Reseeds the world's random. */
    void seed(long seed);

    /**
     * Reseeds the world's random from {@code seeds} at each tick, first of the ticking block entities: a block
     * entity standing at the place, ticked before any other.
     */
    void seedBlockEntities(int x, int y, int z, java.util.function.LongSupplier seeds);

    void setTime(long time);

    /** The game's difficulty, as its options screen sets it: 0 (peaceful, a case's own) to 3. */
    void difficulty(int level);

    /** Plays the game's ticks this many times as fast as real time: a tick does the same, only sooner. */
    void speed(float times);

    void print(String line);
}
