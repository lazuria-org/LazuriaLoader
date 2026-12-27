package lazuria.tests.accept;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * One mod machine east of the spot, opened from the host's container with an empty hand, an item shift-clicked into
 * it from the guest's inventory, and the menu closed: {@code scene=forestry} (a Forestry fermenter, block 205,
 * wheat), {@code scene=deployer} (a RedPower deployer, block 150, cobblestone), {@code scene=condenser}
 * (Thaumcraft's condenser, block 241, nothing put in) or {@code scene=buffer} (Tube Stuff's buffer in a chest menu,
 * block 194, cobblestone), each block and item replaceable with {@code machine=} and {@code put=} (0 puts nothing).
 * Checked on the host's save: the machine stands with its block entity, and holds the item put in.
 */
record Bridge125Machine(String menu, int machine, int put) implements Bridge125Scenes {
    static Bridge125Machine of(String scene, String[] args) {
        String menu = scene.equals("forestry") ? "forestry." : scene.equals("deployer") ? "eloraam."
                : scene.equals("buffer") ? "net.minecraft.unmapped.C_04419417" : "thaumcraft.";
        int machine = scene.equals("forestry") ? 205 : scene.equals("deployer") ? 150 : scene.equals("buffer") ? 194 : 241;
        int put = scene.equals("forestry") ? 296 : scene.equals("deployer") || scene.equals("buffer") ? 4 : 0;
        return new Bridge125Machine(menu, Bridge125Host.option(args, "machine", machine),
                Bridge125Host.option(args, "put", put));
    }

    @Override
    public List<String> script(Bridge125Host.Spot s) {
        int g = s.ground();
        List<String> lines = new ArrayList<>(List.of("200 hold " + machine, Bridge125Host.use(202, s.x() + 2, g, s.z()),
                "230 select 8", Bridge125Host.use(232, s.x() + 2, g + 1, s.z())));
        if (put > 0) {
            lines.add("250 clickitem " + put + " 0 1 first");
        }
        lines.add("270 close");
        return lines;
    }

    @Override
    public List<String> gives() {
        return put > 0 ? List.of(machine + " 1", put + " 8") : List.of(machine + " 1");
    }

    /** A machine's working state (Forestry's tanks, Thaumcraft's vis) is the host's own; compared by where it stands. */
    @Override
    public boolean clientCopies() {
        return false;
    }

    @Override
    public void check(AcceptInputs in, Path world, String guestLoader, Bridge125Host.Spot s,
            BiConsumer<Boolean, String> expect) throws Exception {
        expect.accept(guestLoader.contains("host menu " + menu), "the guest opened a " + menu + " menu from the host's container");
        int stands = Bridge125Host.Spot.block(in, world, s.x() + 2, s.ground() + 1, s.z());
        Object made = Bridge125Host.Spot.tile(in, world, s.x() + 2, s.ground() + 1, s.z());
        System.out.println("bridge125 host: the host saved block " + stands + " " + made);
        expect.accept(stands == machine, "the host keeps the guest's machine: " + stands);
        expect.accept(made instanceof java.util.Map, "the host keeps the machine's block entity: " + made);
        if (put > 0) {
            expect.accept(java.util.regex.Pattern.compile("id=" + put + "\\b").matcher(String.valueOf(made)).find(), "the host's machine holds the guest's item "
                    + put + ": " + made);
        }
    }
}
