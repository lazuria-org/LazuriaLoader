package lazuli.loader.adapter.host;

/**
 * A player's health as the protocol's health packet and the player file carry it: a short. The game
 * keeps an int, and a hit past the short's range (PlayerHelper's {@code /kill} deals 2147483647, which
 * armour turns into -85899324 health) wrapped to a positive short (18372): the guest never saw its own
 * death, and the saved health made it unkillable after a relog. Clamped instead, a dead player stays
 * dead and every health the game can otherwise reach is unchanged. Rule {@code health.carried}.
 */
public final class PlayerHealth {
    private PlayerHealth() {
    }

    public static short carried(int health) {
        return (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, health));
    }
}
