package lazuria.tests.accept.guest.together;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import lazuria.multiplayer.game.server.Host;

/**
 * Thaumcraft's taint under {@code mod-options.properties}: what pollution and a spill add to a chunk, what flows to it from
 * its neighbour, what new land is born with, and whether a block turns. With the file in the pack all are switched off and
 * must do nothing; without it each must do what the mod does.
 */
final class TaintPlay extends Script {
    private static final String CORE = "ThaumCraftCore";
    private static final String AURA = "thaumcraft.SIAuraChunk";
    private final boolean off = new java.io.File("mod-options.properties").exists();
    private Map<Object, Object> auras;

    TaintPlay(Host host, List<Mate> mates) {
        super(host, mates);
        then(this::floor);
        join(mates.get(0), 0.5, -1.5);
        join(mates.get(1), 4.5, 2.5);
        rest(70);
        then(() -> alone(() -> {
            Object own = aura(0, 0, 0);
            field(own, "badVibes", 100);
            turns(600);
            expect("pollution", field(own, "taint", null), 5);
        }));
        then(() -> alone(() -> {
            Object own = aura(0, 0, 0);
            Object next = aura(1, 0, 6000);
            turns(400);
            int flowed = field(own, "taint", null);
            expect("the neighbour's flow", flowed, 100);
            told(flowed + field(next, "taint", null) == 6000, "no taint is made or lost on the way");
        }));
        then(() -> alone(() -> {
            Object own = aura(0, 0, 0);
            crucible(40.0F);
            call("spillTaint", host.world, 4, Y, 4);
            host.world.setBlock(4, Y, 4, 0);
            expect("a spill", field(own, "taint", null), 5);
        }));
        then(() -> alone(() -> {
            int born = 0;
            Random chance = new Random(42);
            for (int i = 0; i < 20000; i++) { // one in 2200 as the mod is made
                call("GenerateAura", host.world, chance, 640, 640);
                born += field(auras.get(Arrays.asList(40, 40, (byte) 0)), "taint", null) >= 7000 ? 1 : 0;
            }
            expect("tainted places in new land", born, 1);
        }));
        then(() -> {
            int turned = 0;
            for (int i = 0; i < 40; i++) {
                int block = new int[] {17, 18, 2, 31}[i % 4];
                host.world.setBlock(4, Y + 3, 4, block);
                call("increaseTaintedPlants", host.world, 4, Y + 3, 4);
                turned += host.world.getBlock(4, Y + 3, 4) == block ? 0 : 1;
            }
            host.world.setBlock(4, Y + 3, 4, 0);
            expect("turned blocks", turned, 5);
        });
    }

    private void expect(String what, int amount, int least) {
        told(off ? amount == 0 : amount >= least, what + (off ? " is switched off: " : " is the mod's: ") + amount);
    }

    private static void told(boolean good, String what) {
        if (good) {
            ok(what);
        } else {
            fail(what);
        }
    }

    /** Runs with no chunk's aura but those it makes, and gives the mod its own back. */
    @SuppressWarnings("unchecked")
    private void alone(Runnable part) {
        try {
            java.lang.reflect.Field all = Kept.type("mod_ThaumCraft").getDeclaredField("AuraHM");
            Object before = all.get(null);
            auras = new HashMap<>();
            all.set(null, auras);
            try {
                part.run();
            } finally {
                all.set(null, before);
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private Object aura(int x, int z, int taint) {
        try {
            Object out = Kept.type(AURA).getConstructor().newInstance();
            field(out, "x", x);
            field(out, "z", z);
            field(out, "vis", 3000);
            field(out, "taint", taint);
            auras.put(Arrays.asList(x, z, (byte) 0), out);
            return out;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    /** A crucible with so much taint in it, which a break or a burst spills. */
    private void crucible(float taint) {
        try {
            net.minecraft.block.Block metal = (net.minecraft.block.Block) Kept.type("mod_ThaumCraft")
                    .getDeclaredField("blockAppMetal").get(null);
            host.world.setBlock(4, Y, 4, metal.id);
            Object entity = host.world.getBlockEntity(4, Y, 4);
            entity.getClass().getMethod("setTaintedVis", float.class).invoke(entity, taint);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private void turns(int count) {
        try {
            java.lang.reflect.Field events = Kept.type("mod_ThaumCraft").getDeclaredField("events");
            events.setAccessible(true);
            Object mod = ((List<?>) Kept.type("lazuria.mods.bridge125.api.ModLoader").getMethod("getLoadedMods").invoke(null))
                    .stream().filter(loaded -> loaded.getClass().getSimpleName().equals("mod_ThaumCraft")).findFirst().get();
            Object own = events.get(mod);
            for (int i = 0; i < count; i++) {
                method(own.getClass(), "updateAura").invoke(own, host.world);
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static void call(String name, Object... arguments) {
        try {
            method(Kept.type(CORE), name).invoke(null, arguments);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static Method method(Class<?> type, String name) {
        return Arrays.stream(type.getMethods()).filter(m -> m.getName().equals(name)).findFirst().orElseThrow(() ->
                new IllegalStateException(name));
    }

    /** Writes the number when there is one, and answers what is there. */
    private static int field(Object of, String name, Integer number) {
        try {
            java.lang.reflect.Field field = of.getClass().getField(name);
            if (number != null && field.getType() == short.class) {
                field.setShort(of, number.shortValue());
            } else if (number != null) {
                field.setInt(of, number);
            }
            return ((Number) field.get(of)).intValue();
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }
}
