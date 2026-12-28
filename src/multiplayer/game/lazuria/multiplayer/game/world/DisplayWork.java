package lazuria.multiplayer.game.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.SplittableRandom;
import java.util.TreeSet;
import lazuria.core.Hooks;
import lazuria.multiplayer.game.entities.EntityViews;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.modcode.EffectSurvey;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.entity.particle.Particle;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

/**
 * The work a mod's block does in its display tick (rule {@code blocks.display-work}). The game gives that tick to blocks
 * near its player, for a torch's smoke; in single player a mod may as well do its work there, and TF2's teleporters are
 * charged by it. A host has no player of its own near its guests, and there they never were. Such blocks, and no others, get
 * it from the host: by a thousand random places a tick within 16 blocks of each guest, as each client picks them, a place by
 * the guest nearest to it alone, so that two guests make nothing run faster.
 */
public final class DisplayWork {
    private static final int REACH = 16;
    private static final int PLACES = 1000;
    /** The game picks its places about the player's eyes. */
    private static final double EYES = 1.62;
    /** Its answers, the game among them, are no work of the mod that asks. */
    private static final String LOADER = "ModLoader";
    private static final SplittableRandom PICK = new SplittableRandom();
    private static final Random SHOWN = new Random();
    /** The blocks that do, by number; null until the first tick, when all are there. */
    private static boolean[] works;
    private static boolean any;

    private DisplayWork() {
    }

    /** Its name in the running game: the one method declared here. */
    private abstract static class Named extends Block {
        Named() {
            super(0, Material.STONE);
        }

        @Override
        public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        }
    }

    public static void tick(Host host) {
        if (works == null) {
            find(host);
        }
        if (!any) {
            return;
        }
        for (Guest guest : host.playing()) {
            List<int[]> places = places(host, guest);
            if (!places.isEmpty()) {
                HostSounds.displaying = true; // each client's own display tick plays them
                try {
                    host.as(guest.player, () -> places.forEach(at -> work(host, guest.player.world, at)));
                } finally {
                    HostSounds.displaying = false;
                }
            }
        }
    }

    private static void work(Host host, World world, int[] at) {
        int id = world.getBlock(at[0], at[1], at[2]);
        if (id > 0 && works[id]) {
            Block block = Block.BY_ID[id];
            host.faults.call(block, "the display tick of " + block.getClass().getName(), host.ticks, () -> {
                block.randomDisplayTick(world, at[0], at[1], at[2], SHOWN);
                return null;
            });
        }
    }

    private static List<int[]> places(Host host, Guest guest) {
        World world = guest.player.world;
        int x = MathHelper.floor(guest.player.x);
        int y = MathHelper.floor(EntityViews.feet(guest.player) + EYES);
        int z = MathHelper.floor(guest.player.z);
        List<int[]> out = new ArrayList<>();
        if (!world.isAreaLoaded(x, 64, z, REACH)) {
            return out;
        }
        for (int i = 0; i < PLACES; i++) {
            int px = x + PICK.nextInt(REACH) - PICK.nextInt(REACH);
            int py = y + PICK.nextInt(REACH) - PICK.nextInt(REACH);
            int pz = z + PICK.nextInt(REACH) - PICK.nextInt(REACH);
            int id = world.getBlock(px, py, pz);
            if (id > 0 && works[id] && nearest(world, px, py, pz) == guest.player) {
                out.add(new int[] {px, py, pz});
            }
        }
        return out;
    }

    /** Of the world's players; a host that plays itself is one, and its game gives the ticks about it. */
    private static PlayerEntity nearest(World world, int x, int y, int z) {
        PlayerEntity out = null;
        for (Object each : world.players) {
            PlayerEntity player = (PlayerEntity) each;
            if (out == null || player.squaredDistanceTo(x, y, z) < out.squaredDistanceTo(x, y, z)) {
                out = player;
            }
        }
        return out;
    }

    /** A 1.2.5 mod's: written for a server, which gives no block this tick. */
    private static boolean bridged(Class<?> block) {
        return Boolean.TRUE.equals(Hooks.fire("hosting.era-class", block.getName()).result());
    }

    private static void find(Host host) {
        java.lang.reflect.Method tick = Named.class.getDeclaredMethods()[0];
        String desc = org.objectweb.asm.Type.getMethodDescriptor(tick);
        String game = World.class.getName().replace('.', '/');
        works = new boolean[Block.BY_ID.length];
        TreeSet<String> names = new TreeSet<>();
        for (int id = 1; id < works.length; id++) {
            Block block = Block.BY_ID[id];
            works[id] = block != null && !bridged(block.getClass()) && EffectSurvey.works(block.getClass(), tick.getName(), desc,
                    type -> SideSplit.modClass(type) && !LOADER.equals(type.getName()), Particle.class::isAssignableFrom, game);
            if (works[id]) {
                names.add(block.getClass().getName());
            }
        }
        any = !names.isEmpty();
        if (any) {
            host.log("blocks that work in their display tick: " + String.join(" ", names));
        }
    }
}
