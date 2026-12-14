package lazuli.loader.accept;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * What the guest of {@link Bridge125Host} does around its spot, and what is checked after: {@code chests} (Iron
 * Chests and EnderStorage, the default) or {@code machines} ({@code scene=machines}: BuildCraft and RedPower).
 */
interface Bridge125Scenes {
    /** The guest's script lines, at ticks from 200. */
    List<String> script(Bridge125Host.Spot s);

    /** What the host gives the guest once it stands ({@code <id> <count>}). */
    List<String> gives();

    /** The checks of this scene, on the guest's loader log and the host's save. */
    void check(AcceptInputs in, Path world, String guestLoader, Bridge125Host.Spot s,
            BiConsumer<Boolean, String> expect) throws Exception;

    static Bridge125Scenes of(String[] args) {
        return Bridge125Host.text(args, "scene", "chests").equals("machines")
                ? new Machines(Bridge125Host.option(args, "machine", 152), Bridge125Host.option(args, "lamp", 147))
                : new Chests(Bridge125Host.option(args, "iron", 181), Bridge125Host.option(args, "ender", 241));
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
}
