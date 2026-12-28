package lazuria.tests.accept.guest.together;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lazuria.multiplayer.game.server.Host;
import lazuria.tests.accept.guest.PackPlay;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;

/**
 * A guest digs blocks of the pack's own mods with one tool of each 1.2.5 mod and with Beta's iron and diamond ones: a
 * 1.2.5 tool keeps up with Beta's of its grade. The original has no such block to be measured by. Forestry's tools and
 * EE2's shovel go by a list of blocks in 1.2.5 too, and dig any other as slow as a hand does what it can harvest: only
 * noted.
 */
final class ToolPlay extends Script {
    /** How many blocks for each kind of tool, each of another class. */
    private static final int BLOCKS = 3;
    private static final int LONGEST = 160;
    /** A dig here may take some ticks more than another by itself; at the speed of a hand it takes thrice as long. */
    private static final int TIMES = 2;
    private static final int EE2_SHOVEL = 27544;
    private static final String[] KINDS = {"pickaxe", "axe", "shovel"};
    private static final Material[][] OF = {{Material.STONE}, {Material.WOOD}, {Material.DIRT, Material.GRASS, Material.SAND}};
    /** Each kind's tools: Beta's iron and diamond, then the mods', with the one of the first two each keeps up with. */
    private static final Object[][][] TOOLS = {
        {{"iron", 257, 0}, {"diamond", 278, 1}, {"Forestry's bronze", 13261, 0}, {"IC2's bronze", 30200, 0},
            {"RedPower's ruby", 1281, 1}, {"Thaumcraft's thaumium", 2707, 0}, {"EE2's dark matter", 27543, 1}},
        {{"iron", 258, 0}, {"diamond", 279, 1}, {"IC2's bronze", 30199, 0}, {"RedPower's ruby", 1284, 1},
            {"Thaumcraft's thaumium", 2708, 0}, {"EE2's dark matter", 27547, 1}},
        {{"iron", 256, 0}, {"diamond", 277, 1}, {"Forestry's bronze", 13264, 0}, {"IC2's bronze", 30197, 0},
            {"RedPower's ruby", 1278, 1}, {"Thaumcraft's thaumium", 2706, 0}, {"EE2's dark matter", EE2_SHOVEL, 1}},
    };
    private final Mate digger;
    private final Map<String, Integer> took = new HashMap<>();
    private int ticks;

    ToolPlay(Host host, List<Mate> mates) {
        super(host, mates);
        digger = mates.get(0);
        then(this::floor);
        join(digger, 0.5, -1.5);
        then(this::floor);
        rest(70);
        for (int kind = 0; kind < KINDS.length; kind++) {
            int at = kind;
            then(() -> {
                for (int id : blocks(OF[at])) {
                    for (Object[] tool : TOOLS[at]) {
                        dig(id, KINDS[at], tool);
                    }
                }
            });
        }
    }

    /** Full blocks of the pack's own mods, neither the game's nor a 1.2.5 mod's, that a tool digs in some seconds. */
    private static List<Integer> blocks(Material... of) {
        List<Integer> out = new ArrayList<>();
        Set<Class<?>> kinds = new HashSet<>();
        for (int id = 97; id < Block.BY_ID.length && out.size() < BLOCKS; id++) {
            Block block = Block.BY_ID[id];
            if (block != null && java.util.Arrays.asList(of).contains(block.material) && block.isSolidRender()
                    && block.miningTime > 0.4F && block.miningTime < 6.0F && !lazuria.core.KeptOut.contains(id) && packs(block.getClass()) && kinds.add(block.getClass())) {
                out.add(id);
            }
        }
        return out;
    }

    private static boolean packs(Class<?> type) {
        if (type.getProtectionDomain().getCodeSource() == null || type.getProtectionDomain().getCodeSource().getLocation()
                .equals(Block.class.getProtectionDomain().getCodeSource().getLocation())) {
            return false;
        }
        try {
            return !(Boolean) Class.forName("lazuria.mods.bridge125.api.era.CodeSources").getMethod("translated", Class.class)
                    .invoke(null, type);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private void dig(int id, String kind, Object[] tool) {
        String block = id + " " + Block.BY_ID[id].getTranslationKey() + " (" + Block.BY_ID[id].getClass().getSimpleName() + ")";
        int number = PackPlay.now((Integer) tool[1]);
        then(() -> {
            world.setBlock(0, Y, 0, id, 0);
            stand(digger, 0.5, -1.5);
        });
        rest(10); // past the wait of the client between two blocks
        then(() -> {
            digger.act("select 0");
            digger.act("hold " + number + ":0*1");
            digger.player().inventory.items[0] = HostedGame.stack(new int[] {number, 0, 1});
            digger.act("aim 0.5 " + (Y + 0.5) + " 0.5");
            digger.act("startmining 0 " + Y + " 0 2");
            ticks = 0;
        });
        until(LONGEST, () -> {
            digger.act("mining 0 " + Y + " 0 2");
            ticks++;
            return world.block(0, Y, 0) != id;
        }, () -> ticks = LONGEST);
        then(() -> {
            digger.act("stopmining");
            took.put(id + " " + (tool[1].equals(TOOLS[index(kind)][0][1]) ? 0 : tool[1].equals(TOOLS[index(kind)][1][1]) ? 1
                    : 2), ticks);
            Integer grade = took.get(id + " " + tool[2]);
            String what = "tools: " + block + ": " + tool[0] + " " + kind + " " + (ticks == LONGEST ? "not in " + LONGEST
                    : "in " + ticks) + " ticks";
            if (ticks <= grade * TIMES || ((String) tool[0]).startsWith("Forestry") || tool[1].equals(EE2_SHOVEL)) {
                ok(what);
            } else {
                fail(what + ", " + TOOLS[index(kind)][(Integer) tool[2]][0] + " in " + grade);
            }
        });
        rest(6);
    }

    private static int index(String kind) {
        return java.util.Arrays.asList(KINDS).indexOf(kind);
    }
}
