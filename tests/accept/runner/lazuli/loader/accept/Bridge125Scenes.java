package lazuli.loader.accept;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * What the guest of {@link Bridge125Host} does around its spot, and what is checked after: {@code chests} (Iron
 * Chests and EnderStorage, the default), {@code machines} ({@code scene=machines}: BuildCraft and RedPower) or
 * {@code power} ({@code scene=power}: IndustrialCraft 2), {@code exchange} ({@code scene=exchange}: Equivalent
 * Exchange 2), {@code rails} ({@code scene=rails}: Railcraft), or one machine opened and used
 * ({@link Bridge125Machine}: {@code forestry}, {@code deployer}, {@code condenser},
 * {@code buffer}), or BuildCraft pipes feeding a Forestry fermenter ({@link Bridge125Chain}: {@code chain}).
 */
interface Bridge125Scenes {
    /** The guest's script lines, at ticks from 200. */
    List<String> script(Bridge125Host.Spot s);

    /**
     * Whether the guest's block entities hold the host's data, as the scene's mods send it all; else only where
     * they stand is compared (IC2 sends its machines' facing and activity, not their energy, fuel or slots).
     */
    /** The ground the scene needs flat: from {@code [0]} to {@code [1]} east of the spot, {@code [2]} south. */
    default int[] footprint() {
        return new int[] {-2, 2, 0};
    }

    /** The tick the guest's play ends at. */
    default int length() {
        return 600;
    }

    default boolean clientCopies() {
        return true;
    }

    /** What the host gives the guest once it stands ({@code <id> <count>}). */
    List<String> gives();

    /** The archives both peers run: those of the folder given ({@code args[0]}), unless the scene names its own. */
    default List<Path> mods(Path folder) throws java.io.IOException {
        try (java.util.stream.Stream<Path> files = java.nio.file.Files.list(folder)) {
            return files.sorted().toList();
        }
    }

    /** What the scene lays out in the host's world ({@code saves/world}) before the guest joins to play. */
    default void prepare(Path world) throws java.io.IOException {
    }

    /** The checks of this scene, on the guest's loader log and the host's save. */
    void check(AcceptInputs in, Path world, String guestLoader, Bridge125Host.Spot s,
            BiConsumer<Boolean, String> expect) throws Exception;

    static Bridge125Scenes of(String[] args) throws java.io.IOException {
        String scene = Bridge125Host.text(args, "scene", "chests");
        if (scene.equals("case")) {
            return Bridge125Case.of(args);
        }
        if (scene.equals("forestry") || scene.equals("deployer") || scene.equals("condenser")
                || scene.equals("buffer")) {
            return Bridge125Machine.of(scene, args);
        }
        if (scene.equals("chain")) {
            return Bridge125Chain.of(args);
        }
        if (scene.equals("exchange")) {
            return new Exchange(Bridge125Host.option(args, "collector", 175), Bridge125Host.option(args, "tablet", 179));
        }
        if (scene.equals("rails")) {
            return new Rails(Bridge125Host.option(args, "track", 205), Bridge125Host.option(args, "loader", 204));
        }
        if (scene.equals("power")) {
            return new Power(Bridge125Host.option(args, "generator", 246), Bridge125Host.option(args, "store", 227));
        }
        return scene.equals("machines")
                ? new Machines(Bridge125Host.option(args, "machine", 152), Bridge125Host.option(args, "lamp", 147))
                : new Chests(Bridge125Host.option(args, "iron", 181), Bridge125Host.option(args, "ender", 241));
    }

    /**
     * An IC2 generator a block east of the spot and a BatBox east of it, inside the flat ground the spot has; the generator opened from the host's
     * container and 8 coal put in its fuel slot. Checked on the host's save: the generator burns the coal and the
     * BatBox stores the energy it sends.
     */
    record Power(int generator, int store) implements Bridge125Scenes {
        @Override
        public List<String> script(Bridge125Host.Spot s) {
            int g = s.ground();
            return List.of("200 hold " + generator, Bridge125Host.use(202, s.x() + 1, g, s.z()),
                    "220 hold " + store, Bridge125Host.use(222, s.x() + 2, g, s.z()),
                    "240 select 8", Bridge125Host.use(242, s.x() + 1, g + 1, s.z()),
                    "260 clickitem 263 0 0 first", "270 click 1 0 0", "280 close");
        }

        @Override
        public List<String> gives() {
            return List.of(generator + " 1", store + " 1", "263 8");
        }

        @Override
        public boolean clientCopies() {
            return false;
        }

        @Override
        public void check(AcceptInputs in, Path world, String guestLoader, Bridge125Host.Spot s,
                BiConsumer<Boolean, String> expect) throws Exception {
            expect.accept(guestLoader.contains("host menu ic2."), "the guest opened an IC2 menu from the host's container");
            Object made = Bridge125Host.Spot.tile(in, world, s.x() + 1, s.ground() + 1, s.z());
            Object kept = Bridge125Host.Spot.tile(in, world, s.x() + 2, s.ground() + 1, s.z());
            System.out.println("bridge125 host: the host saved the generator " + made);
            System.out.println("bridge125 host: the host saved the BatBox " + kept);
            Object fuel = made instanceof Map ? ((Map<?, ?>) made).get("fuel") : null;
            Object energy = kept instanceof Map ? ((Map<?, ?>) kept).get("energy") : null;
            expect.accept(fuel instanceof Number && ((Number) fuel).intValue() > 0
                    || String.valueOf(made).contains("storage="), "the host's generator burns the guest's coal: " + made);
            expect.accept(energy instanceof Number && ((Number) energy).intValue() > 0,
                    "the host's BatBox stores the generator's energy: " + energy);
        }
    }

    /**
     * An iron chest east of the spot, opened from the host's container with 8 cobblestone put in; an ender chest
     * west of it, its middle dye button clicked with an ink sac (the host changes its frequency), then opened.
     */
    record Chests(int iron, int ender) implements Bridge125Scenes {
        @Override
        public List<String> script(Bridge125Host.Spot s) {
            int g = s.ground();
            String look = String.format(Locale.ROOT, "%.2f %.2f", 90.0, Math.toDegrees(Math.asin(0.6825
                    / Math.sqrt(4 + 0.6825 * 0.6825))));
            return List.of("200 hold " + iron, Bridge125Host.use(202, s.x() + 2, g, s.z()),
                    "230 hold 4", Bridge125Host.use(232, s.x() + 2, g + 1, s.z()), "250 clickitem 4 0 0 first",
                    "260 click 0 0 0", "270 close",
                    "300 hold " + ender, Bridge125Host.use(302, s.x() - 2, g, s.z()),
                    "330 hold 351", "332 look " + look, Bridge125Host.use(340, s.x() - 2, g + 1, s.z()),
                    "360 select 8", Bridge125Host.use(362, s.x() - 2, g + 1, s.z()), "390 close");
        }

        @Override
        public List<String> gives() {
            return List.of(iron + " 1", "4 8", ender + " 1", "351 1");
        }

        @Override
        public void check(AcceptInputs in, Path world, String guestLoader, Bridge125Host.Spot s,
                BiConsumer<Boolean, String> expect) throws Exception {
            expect.accept(guestLoader.contains("custom payloads from the host on channel IronChest"),
                    "Iron Chests' description payload reached the guest");
            expect.accept(guestLoader.contains("custom payloads from the host on channel EnderStorage"),
                    "EnderStorage's description payload reached the guest");
            expect.accept(MixedHost.count(guestLoader, "host menu ") >= 2,
                    "the guest opened two menus from the host's containers");
            Object chest = Bridge125Host.Spot.tile(in, world, s.x() + 2, s.ground() + 1, s.z());
            Object enderChest = Bridge125Host.Spot.tile(in, world, s.x() - 2, s.ground() + 1, s.z());
            System.out.println("bridge125 host: the host saved the iron chest " + chest);
            System.out.println("bridge125 host: the host saved the ender chest " + enderChest);
            expect.accept(String.valueOf(chest).contains("Count=8") && String.valueOf(chest).contains("id=4"),
                    "the host's iron chest holds the guest's 8 cobblestone");
            Object freq = enderChest instanceof Map ? ((Map<?, ?>) enderChest).get("freq") : null;
            expect.accept(freq instanceof Number && ((Number) freq).intValue() != 0,
                    "the guest's dye click gave the host's ender chest a frequency: " + freq);
        }
    }

    /**
     * A BuildCraft machine (the Automatic Crafting Table) east of the spot, opened from the host's container with
     * an empty hand; a RedPower lamp west of it, right-clicked.
     */
    record Machines(int machine, int lamp) implements Bridge125Scenes {
        @Override
        public List<String> script(Bridge125Host.Spot s) {
            int g = s.ground();
            return List.of("200 hold " + machine, Bridge125Host.use(202, s.x() + 2, g, s.z()),
                    "230 select 8", Bridge125Host.use(232, s.x() + 2, g + 1, s.z()), "270 close",
                    "300 hold " + lamp, Bridge125Host.use(302, s.x() - 2, g, s.z()),
                    "330 select 8", Bridge125Host.use(332, s.x() - 2, g + 1, s.z()));
        }

        @Override
        public List<String> gives() {
            return List.of(machine + " 1", lamp + " 1");
        }

        @Override
        public void check(AcceptInputs in, Path world, String guestLoader, Bridge125Host.Spot s,
                BiConsumer<Boolean, String> expect) throws Exception {
            expect.accept(guestLoader.contains("host menu buildcraft."),
                    "the guest opened a BuildCraft menu from the host's container");
            Object table = Bridge125Host.Spot.tile(in, world, s.x() + 2, s.ground() + 1, s.z());
            int lampBlock = Bridge125Host.Spot.block(in, world, s.x() - 2, s.ground() + 1, s.z());
            System.out.println("bridge125 host: the host saved the machine " + table);
            System.out.println("bridge125 host: the host saved block " + lampBlock + " west of the spot");
            expect.accept(table instanceof Map, "the host keeps the machine's block entity: " + table);
            expect.accept(lampBlock == lamp, "the host keeps the guest's lamp: " + lampBlock);
        }
    }

    /**
     * An EE2 energy collector east of the spot and a transmutation tablet west of it, each opened from the host's
     * container. Checked on the host's save: the collector gathers sunlight, and the tablet stands.
     */
    record Exchange(int collector, int tablet) implements Bridge125Scenes {
        @Override
        public List<String> script(Bridge125Host.Spot s) {
            int g = s.ground();
            return List.of("200 hold " + collector, Bridge125Host.use(202, s.x() + 2, g, s.z()),
                    "230 select 8", Bridge125Host.use(232, s.x() + 2, g + 1, s.z()), "270 close",
                    "300 hold " + tablet, Bridge125Host.use(302, s.x() - 2, g, s.z()),
                    "330 select 8", Bridge125Host.use(332, s.x() - 2, g + 1, s.z()), "370 close");
        }

        @Override
        public List<String> gives() {
            return List.of(collector + " 1", tablet + " 1");
        }

        /** EE2's collector gathers sunlight each tick on the host, which its guests are not sent. */
        @Override
        public boolean clientCopies() {
            return false;
        }

        @Override
        public void check(AcceptInputs in, Path world, String guestLoader, Bridge125Host.Spot s,
                BiConsumer<Boolean, String> expect) throws Exception {
            expect.accept(MixedHost.count(guestLoader, "host menu ee.") >= 2,
                    "the guest opened two EE2 menus from the host's containers");
            Object made = Bridge125Host.Spot.tile(in, world, s.x() + 2, s.ground() + 1, s.z());
            int stands = Bridge125Host.Spot.block(in, world, s.x() - 2, s.ground() + 1, s.z());
            System.out.println("bridge125 host: the host saved the collector " + made);
            System.out.println("bridge125 host: the host saved block " + stands + " west of the spot");
            Object sun = made instanceof Map ? ((Map<?, ?>) made).get("sunTime") : null;
            expect.accept(sun instanceof Number && ((Number) sun).intValue() > 0,
                    "the host's collector gathers sunlight: " + made);
            expect.accept(stands == tablet, "the host keeps the guest's transmutation tablet: " + stands);
        }
    }

    /**
     * A rail east of the spot and a Railcraft track (block {@code track}, its first kind: the boarding track, which
     * holds a cart) east of it, on the spot's flat ground; a minecart placed on the first rail (Railcraft's own basic cart, which takes the
     * minecart item's place) and pushed east by the guest walking into it; a Railcraft item loader west of the spot,
     * opened from the host's container. Checked on the host's save: the cart rolled east from where it was placed.
     */
    record Rails(int track, int loader) implements Bridge125Scenes {
        @Override
        public List<String> script(Bridge125Host.Spot s) {
            int g = s.ground();
            String walk = String.format(Locale.ROOT, "%.2f", s.x() + 0.95);
            return List.of("200 hold 66", Bridge125Host.use(202, s.x() + 1, g, s.z()), "220 hold " + track,
                    Bridge125Host.use(222, s.x() + 2, g, s.z()), "240 hold 328",
                    Bridge125Host.use(242, s.x() + 1, g + 1, s.z()), "260 move " + walk + " ~ ~",
                    "262 move " + walk + " ~ ~", "264 move " + walk + " ~ ~", "270 move " + (s.x() + 0.5) + " ~ ~",
                    "300 hold " + loader, Bridge125Host.use(302, s.x() - 2, g, s.z()),
                    "330 select 8", Bridge125Host.use(332, s.x() - 2, g + 1, s.z()), "370 close");
        }

        @Override
        public List<String> gives() {
            return List.of("66 1", track + " 1", "328 1", loader + " 1");
        }

        /** Railcraft's tracks and loaders keep state the guest is not sent in full: compared by where they stand. */
        @Override
        public boolean clientCopies() {
            return false;
        }

        @Override
        public void check(AcceptInputs in, Path world, String guestLoader, Bridge125Host.Spot s,
                BiConsumer<Boolean, String> expect) throws Exception {
            expect.accept(guestLoader.contains("host menu railcraft."),
                    "the guest opened a Railcraft menu from the host's container");
            int laid = Bridge125Host.Spot.block(in, world, s.x() + 2, s.ground() + 1, s.z());
            System.out.println("bridge125 host: the host saved block " + laid + " east of the rail");
            expect.accept(laid == track, "the host keeps the guest's Railcraft track: " + laid);
            double east = Double.NEGATIVE_INFINITY;
            java.util.List<Object> saved = new java.util.ArrayList<>(Bridge125Host.Spot.entities(in, world, s.x(), s.z()));
            if ((s.x() + 4) >> 4 != s.x() >> 4) {
                saved.addAll(Bridge125Host.Spot.entities(in, world, s.x() + 4, s.z()));
            }
            for (Object entity : saved) {
                Map<?, ?> e = (Map<?, ?>) entity;
                java.util.List<?> pos = (java.util.List<?>) e.get("Pos");
                System.out.println("bridge125 host: the host saved entity " + e.get("id") + " at " + pos);
                if (String.valueOf(e.get("id")).toLowerCase(Locale.ROOT).contains("cart") && pos != null) {
                    east = Math.max(east, ((Number) pos.get(0)).doubleValue());
                }
            }
            expect.accept(east > s.x() + 1.6, "the host's cart rolled east of where it was placed: " + east);
        }
    }
}
