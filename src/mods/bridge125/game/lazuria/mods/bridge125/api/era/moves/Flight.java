package lazuria.mods.bridge125.api.era.moves;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.WeakHashMap;
import lazuria.mods.bridge125.api.Channels;
import lazuria.mods.bridge125.api.era.Players;
import lazuria.mods.bridge125.api.era.Vanilla;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.entity.mob.player.PlayerEntity;

/**
 * A player that a 1.2.5 mod lets fly ({@code capabilities.allowFlying}: EE2's Swiftwolf ring, GraviSuite's chestplate)
 * flies as 1.2.5's does, asked by Beta's player ({@code FlightSites}): the jump key pressed twice within 7 ticks starts
 * and ends it, jump rises, sneak sinks, touching the ground ends it, and no fall hurts. Beta's own player knows
 * nothing of it: the mod's ring or armor was on and nobody left the ground.
 */
public final class Flight {
    /** The bridge's own message of a guest that takes off (1) or lands (0): a mod's item on the host may take fuel for it. */
    public static final String CHANNEL = "Lazuria125Fly";
    private static final String ABILITIES = "C_81721916";
    private static final int TWICE = 7;
    private static final double LIFT = 0.15;
    /** What 1.2.5 pushes a flying player with beyond Beta's 0.02 in the air. */
    private static final float PUSH = 0.03f;
    private static final double GLIDE = 0.6;
    private static final Map<PlayerEntity, Flight> KEYS = new WeakHashMap<>();

    /**
     * The two of 1.2.5's abilities a player's movement asks about. Looked up only for a player that has abilities: a
     * game none of whose mods refers to them has no such class (BuildCraft with a few pipes), and each player's tick
     * comes here.
     */
    private static final class Known {
        static final Field FLYING = ability("f_86452611");
        static final Field ALLOWED = ability("f_77637162");
    }

    private boolean jumped;
    private int again;
    private double rising;

    private Flight() {
    }

    /** Before the player's own tick moves it: its keys, on the client that plays it. */
    public static void before(PlayerEntity player) {
        HeldUse.before(player);
        Walk.before(player);
        Object abilities = player instanceof ClientPlayerEntity ? Players.knownAbilities(player) : null;
        if (abilities == null || ((ClientPlayerEntity) player).input == null) {
            return;
        }
        Flight keys = of(player);
        boolean jump = ((ClientPlayerEntity) player).input.jumping;
        if (is(Known.ALLOWED, abilities) && !keys.jumped && jump) {
            if (keys.again == 0) {
                keys.again = TWICE;
            } else {
                turn(player, abilities, !is(Known.FLYING, abilities));
                keys.again = 0;
            }
        }
        keys.jumped = jump;
        keys.again = Math.max(0, keys.again - 1);
        if (is(Known.FLYING, abilities)) {
            player.velocityY += (jump ? LIFT : 0) - (((ClientPlayerEntity) player).input.sneaking ? LIFT : 0);
        }
    }

    /** After it: one that touches the ground walks again. */
    public static void after(PlayerEntity player) {
        Walk.after(player);
        Object abilities = player instanceof ClientPlayerEntity && player.onGround ? Players.knownAbilities(player) : null;
        if (abilities != null && is(Known.FLYING, abilities)) {
            turn(player, abilities, false);
        }
    }

    /** A guest's client says that it took off or landed, as 1.2.5's tells its server; it flies only if a mod there lets it. */
    public static void told(PlayerEntity guest, byte[] data) {
        Object abilities = Players.knownAbilities(guest);
        if (abilities != null && data.length == 1) {
            set(abilities, data[0] == 1 && is(Known.ALLOWED, abilities));
        }
    }

    private static void turn(PlayerEntity player, Object abilities, boolean on) {
        set(abilities, on);
        if (player.world.isMultiplayer) {
            Channels.send(CHANNEL, new byte[] {(byte) (on ? 1 : 0)});
        }
    }

    /** Before the player moves by its keys: in flight they push it further than Beta does in the air. */
    public static void push(PlayerEntity player, float sideways, float forwards) {
        if (flies(player)) {
            of(player).rising = player.velocityY;
            if (!player.onGround && !player.isInWater() && !player.isInLava()) {
                player.updateVelocity(sideways, forwards, PUSH);
            }
        }
    }

    /** After it: it does not fall. */
    public static void glide(PlayerEntity player) {
        if (flies(player)) {
            player.velocityY = of(player).rising * GLIDE;
        }
    }

    /** Whether a mod lets the player fly: no fall hurts it. */
    public static boolean fallsSoftly(PlayerEntity player) {
        Object abilities = Players.knownAbilities(player);
        return abilities != null && is(Known.ALLOWED, abilities);
    }

    private static boolean flies(PlayerEntity player) {
        Object abilities = Players.knownAbilities(player);
        return abilities != null && is(Known.FLYING, abilities);
    }

    private static Flight of(PlayerEntity player) {
        return KEYS.computeIfAbsent(player, key -> new Flight());
    }

    private static Field ability(String name) {
        try {
            return Vanilla.type(ABILITIES).getField(name);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: PlayerCapabilities", error);
        }
    }

    private static boolean is(Field ability, Object abilities) {
        try {
            return ability.getBoolean(abilities);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("1.2.5 bridge: PlayerCapabilities", error);
        }
    }

    private static void set(Object abilities, boolean on) {
        try {
            Known.FLYING.setBoolean(abilities, on);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("1.2.5 bridge: PlayerCapabilities", error);
        }
    }
}
