package lazuria.multiplayer.game.modcode;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.modcode.EffectSurvey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleManager;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

/**
 * A mod's effects that do its work (rule {@code dedicated.acting-effects}): single player ticks its particles, and
 * Thaumcraft's flames burn what they touch and its drops of water put a fire out from there. A dedicated host draws no
 * particles and ticked none, so its fire seals and wands hurt nobody. An effect whose own code looks for entities or
 * sets blocks is ticked, after the world as in single player; every other one is let go at once.
 */
public final class ActingEffects {
    private static final String WORLD = World.class.getName().replace('.', '/');
    private static final Map<Class<?>, Boolean> ACTS = new ConcurrentHashMap<>();
    private static java.lang.reflect.Field lists;

    private ActingEffects() {
    }

    public static void actAlone(Minecraft game) {
        ParticleManager effects = game.particleManager;
        if (effects == null) {
            return;
        }
        for (List<?> layer : layers(effects)) {
            for (Object effect : layer.isEmpty() ? new Object[0] : layer.toArray()) {
                if (ACTS.computeIfAbsent(effect.getClass(), type -> SideSplit.modClass(type)
                        && EffectSurvey.acts(type, SideSplit::modClass, WORLD))) {
                    tick((Entity) effect);
                }
            }
            layer.removeIf(effect -> !ACTS.getOrDefault(effect.getClass(), true) || ((Entity) effect).removed);
        }
    }

    /**
     * One tick of an effect, with the guest nearest to it as the game's player: a mod lets an effect go that is far from
     * the player, and the host's own is anywhere. Thaumcraft's drops of water were gone at once 50 blocks from it.
     */
    private static void tick(Entity effect) {
        Host host = Host.running;
        GuestPlayer near = null;
        for (Guest guest : host == null ? new java.util.ArrayList<Guest>() : host.playingIn(effect.world)) {
            if (near == null || guest.player.squaredDistanceTo(effect) < near.squaredDistanceTo(effect)) {
                near = guest.player;
            }
        }
        if (near == null) {
            effect.tick();
        } else {
            host.as(near, effect::tick);
        }
    }

    private static List<?>[] layers(ParticleManager effects) {
        try {
            for (java.lang.reflect.Field field : lists == null ? ParticleManager.class.getDeclaredFields()
                    : new java.lang.reflect.Field[0]) {
                if (field.getType() == List[].class) {
                    field.setAccessible(true);
                    lists = field;
                }
            }
            return (List<?>[]) lists.get(effects);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }
}
