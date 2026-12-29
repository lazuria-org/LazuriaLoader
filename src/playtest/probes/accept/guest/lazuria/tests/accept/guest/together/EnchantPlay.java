package lazuria.tests.accept.guest.together;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;

/**
 * Two guests at Thaumcraft's enchanting tables with 1.2.5's own content kept out: whatever the tables put on an item is one
 * of the mod's nine enchantments, an item none of them comes to is offered no level and takes no vis, and what was put on
 * stays on after the host's restart, when the table goes on working.
 */
final class EnchantPlay extends Script {
    private static final int TABLE = own(244);
    private static final int CRUCIBLE = own(242);
    private static final int[] AT = {0, Y, 1};
    private static final int[] BRAINS = {-4, Y, 1};
    private static final int SWORD = 267;
    private static final int BOOTS = 301;
    private static final int PICK = 257;
    private static final int KEPT = 20;
    private static final int[] DISCOVERIES = {57, 58, 59, 60, 67};
    private static final float VIS = 400.0F;
    private final Mate a;
    private final Mate b;
    private final TreeMap<String, Integer> put = new TreeMap<>();

    EnchantPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        boolean again = Boolean.getBoolean("accept.again");
        if (!again) {
            then(this::floor);
        }
        join(a, 0.5, -1.5);
        join(b, 2.5, -1.5);
        rest(70);
        if (again) {
            then(() -> {
                ItemStack kept = a.player().inventory.items[KEPT];
                String other = seesOther(a);
                told(kept != null && !ids(kept).isEmpty() && other == null, "after the host's restart the sword has its enchantments: "
                        + (kept == null ? "no sword" : ids(kept)) + (other == null ? "" : ", shown otherwise: " + other));
            });
            for (int i = 0; i < 3; i++) {
                enchants(a, SWORD, "after the restart");
            }
            summary("after the restart");
            return;
        }
        then(() -> {
            floor();
            world.setBlock(AT[0], Y, AT[2], TABLE, 3);
            world.setBlock(AT[0] + 1, Y, AT[2], CRUCIBLE, 0);
            world.setBlock(BRAINS[0], Y, BRAINS[2], TABLE, 7);
            world.setBlock(BRAINS[0] - 1, Y, BRAINS[2], CRUCIBLE, 0);
            for (int x = -6; x <= 3; x++) {
                for (int y = Y; y < Y + 3; y++) {
                    world.setBlock(x, y, 3, 47, 0);
                }
            }
        });
        rest(20);
        for (int i = 0; i < 3; i++) {
            refuses(PICK, "before any discovery");
        }
        for (int i = 0; i < 8; i++) {
            enchants(i % 2 == 0 ? a : b, i < 5 ? SWORD : BOOTS, "before any discovery");
        }
        lists(PICK, false);
        lists(SWORD, true);
        summary("before any discovery");
        for (int each : DISCOVERIES) {
            then(() -> {
                new HostedGame(host, a).give(0, new int[] {own(2693), each, 1});
                a.act("select 0");
            });
            rest(3);
            then(() -> a.act("useitem"));
            rest(5);
            then(() -> a.act("close"));
        }
        for (int i = 0; i < 14; i++) {
            enchants(i % 2 == 0 ? a : b, i % 3 == 0 ? PICK : i % 3 == 1 ? SWORD : BOOTS, "with all discoveries");
        }
        lists(PICK, true);
        summary("with all discoveries");
        enchants(a, SWORD, "the sword to keep");
        then(() -> {
            ItemStack last = a.player().inventory.items[1];
            a.player().inventory.items[KEPT] = last;
            a.player().inventory.items[1] = null;
            told(last != null && !ids(last).isEmpty(), "a sword is kept with " + (last == null ? "nothing" : ids(last)));
        });
        rest(5);
    }

    /** An item none of the nine comes to: three levels of 0, and a click on each takes no vis and changes nothing. */
    private void refuses(int item, String when) {
        lay(a, item);
        then(() -> fill(AT[0] + 1));
        rest(2);
        then(() -> {
            float before = vis(AT[0] + 1);
            for (int row = 0; row < 3; row++) {
                click(a, row);
            }
            String levels = levels();
            rest(100);
            then(() -> {
                float after = vis(AT[0] + 1);
                ItemStack in = in();
                told(levels.equals("[0, 0, 0]") && before > 0 && before == after && in != null && ids(in).isEmpty(), "the table offers an iron pick "
                        + levels + " " + when + ", its vis goes from " + before + " to " + after + ", on it is " + (in == null ? "nothing"
                        : ids(in)));
                String other = seesOther(a);
                if (other != null) {
                    fail("the screen shows otherwise: " + other);
                }
                clear(a);
            });
            rest(3);
        });
    }

    /** One item enchanted at the highest level the table offers; what is put on it must be the mod's own. */
    private void enchants(Mate mate, int item, String when) {
        lay(mate, item);
        then(() -> {
            String levels = levels();
            if (levels.equals("[0, 0, 0]")) {
                System.out.println("PLAY note the table offers " + item + " nothing " + when);
                clear(mate);
                return;
            }
            fill(AT[0] + 1);
            click(mate, 2);
            until(600, () -> in() != null && !ids(in()).isEmpty(), () -> fail("nothing was put on " + item + " " + when + ", levels "
                    + levels + ", vis " + vis(AT[0] + 1)));
            rest(3);
            then(() -> {
                ItemStack in = in();
                for (int id : in == null ? new ArrayList<Integer>() : ids(in)) {
                    put.merge(item + ":" + id, 1, Integer::sum);
                    if (id < 200 || id > 208) {
                        fail("the table puts 1.2.5's enchantment " + id + " on " + item + " " + when);
                    }
                }
                String other = seesOther(mate);
                if (other != null) {
                    fail(mate.name + " sees otherwise after the enchanting: " + other);
                }
                mate.act("click 0 0 false");
                mate.act("click 29 0 false");
                mate.act("close");
            });
            rest(3);
        });
    }

    /** What the table with the brain lists for an item. */
    private void lists(int item, boolean some) {
        then(() -> {
            world.put(BRAINS[0], Y, BRAINS[2], 0, new int[] {item, 0, 1});
            try {
                Object table = at(BRAINS[0]);
                table.getClass().getMethod("createItemStackEnchantList", int.class, ItemStack.class).invoke(table, 40,
                        new ItemStack(item, 1, 0));
                List<String> names = new ArrayList<>();
                boolean own = true;
                for (Object one : (List<?>) field(table, "enchantmentList")) {
                    for (Field each : one.getClass().getDeclaredFields()) {
                        each.setAccessible(true);
                        Object held = each.get(one);
                        if (held != null && !(held instanceof Integer)) {
                            names.add(held.getClass().getSimpleName());
                            own &= held.getClass().getSimpleName().startsWith("TCEnchantment");
                        }
                    }
                }
                told(own && some == !names.isEmpty(), "the table with the brain lists for " + item + ": " + names);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
            world.put(BRAINS[0], Y, BRAINS[2], 0, null);
        });
    }

    private void summary(String when) {
        then(() -> {
            told(!put.isEmpty() && put.keySet().stream().allMatch(k -> Integer.parseInt(k.split(":")[1]) / 9 >= 22),
                    "put on " + when + ", item:enchantment and how often: " + put);
        });
    }

    private void lay(Mate mate, int item) {
        then(() -> {
            clear(mate);
            clear(mate == a ? b : a);
            stand(mate, 0.5, -0.8);
            new HostedGame(host, mate).give(0, new int[] {item, 0, 1});
            mate.act("select 8");
        });
        rest(3);
        then(() -> {
            mate.act("use " + AT[0] + " " + Y + " " + AT[2] + " 1");
            mate.act("declare");
        });
        rest(2);
        then(() -> {
            if (mate.player().menu == mate.player().playerMenu) {
                fail("the table does not open to " + mate.name);
            }
            mate.act("click 28 0 false");
            mate.act("click 0 0 false");
        });
        rest(5);
    }

    /** The three offers lie one under the other, 60 from the screen's left and 22 from its top. */
    private static void click(Mate mate, int row) {
        mate.act("mouse 22 " + (-60 + 19 * row) + " 0");
    }

    private void clear(Mate mate) {
        ItemStack in = in();
        if (in != null && mate.player().menu != mate.player().playerMenu) {
            mate.act("click 0 0 true");
        }
        mate.act("close");
        for (int i = 0; i < 36; i++) {
            if (i != KEPT && mate.player().inventory.items[i] != null) {
                new HostedGame(host, mate).give(i, null);
            }
        }
    }

    private BlockEntity at(int x) {
        return host.world.getBlockEntity(x, Y, 1);
    }

    private ItemStack in() {
        return ((Inventory) at(AT[0])).getItem(0);
    }

    private String levels() {
        return java.util.Arrays.toString((int[]) field(at(AT[0]), "enchantLevels"));
    }

    private float vis(int x) {
        return (Float) field(at(x), "pureVis");
    }

    private void fill(int x) {
        try {
            Field held = at(x).getClass().getField("pureVis");
            held.setFloat(at(x), VIS);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static Object field(Object of, String name) {
        for (Class<?> type = of.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(of);
            } catch (NoSuchFieldException above) {
                // a parent's
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            }
        }
        throw new IllegalStateException(of.getClass() + " has no " + name);
    }

    /** The numbers of the enchantments on a stack, as its save data has them. */
    static List<Integer> ids(ItemStack stack) {
        NbtCompound data = new NbtCompound();
        stack.writeNbt(data);
        List<Integer> out = new ArrayList<>();
        if (data.contains("tag") && data.getCompound("tag").contains("ench")) {
            NbtList all = data.getCompound("tag").getList("ench");
            for (int i = 0; i < all.size(); i++) {
                out.add((int) ((NbtCompound) all.get(i)).getShort("id"));
            }
        }
        return out;
    }

    private static void told(boolean good, String what) {
        if (good) {
            ok(what);
        } else {
            fail(what);
        }
    }
}
