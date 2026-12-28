package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;

/**
 * Two guests in the same powered 1.2.5 armor at once, each with keys of its own held: what one asks of its armor takes
 * its own energy and moves it alone, first one of them, then the other. Quantum boots (boost and jump is a high leap,
 * jump alone is not), an electric jetpack (jump flies, the mode key with jump hovers) and, where the pack has it, a
 * gravitation chestplate (its key turns the engine on, jump twice flies, but not beside EE2) and EE2's Swiftwolf ring
 * (jump twice flies).
 * IC2's power in the Nether is looked at before.
 */
final class KeysPlay extends Script {
    private static final int JUMP = 57;
    private static final int BOOST = 29;
    private static final int MODE = 50;
    private static final int FLY = 33;
    /** Where they stand: IC2's jetpacks lose their lift with height, all of it by the script's own floor on Beta. */
    private static final int LOW = 66;
    private static final int BOOTS = 0;
    private static final int CHEST = 2;
    private final Mate a;
    private final Mate b;
    /** How high each got since it put its armor on, and where it stood. */
    private final double[] top = new double[2];
    private final double[] from = new double[2];

    KeysPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, -4.5, -4.5);
        join(b, 4.5, 4.5);
        for (int layer = LOW - 1; layer < LOW + 28; layer++) {
            int y = layer;
            then(() -> {
                for (int x = -8; x <= 8; x++) {
                    for (int z = -8; z <= 8; z++) {
                        world.setBlock(x, y, z, y < LOW ? 1 : 0, 0);
                    }
                }
            });
            rest(1);
        }
        rest(70);
        power();
        for (Mate one : mates) {
            Mate other = one == a ? b : a;
            leap(one, other);
            jetpack(one, other);
            engine(one, other);
            ring(one, other);
        }
    }

    /** In the Nether, which the host ticks beside its own world, a generator fills the store beside it, as it does there. */
    private void power() {
        net.minecraft.world.World[] nether = new net.minecraft.world.World[1];
        then(() -> {
            for (lazuria.multiplayer.game.server.Realms.Realm realm : host.realms.all()) {
                nether[0] = realm.world.dimension.id == -1 ? realm.world : nether[0];
            }
            nether[0].setBlockWithMetadata(0, Y, 0, block("BlockGenerator"), 0);
            nether[0].setBlockWithMetadata(1, Y, 0, block("BlockElectric"), 0);
        });
        rest(5);
        then(() -> field(nether[0].getBlockEntity(0, Y, 0), "fuel", 2000));
        rest(300);
        then(() -> {
            int energy = field(nether[0].getBlockEntity(1, Y, 0), "energy", -1);
            tell(energy > 0, "a generator in the Nether gave its store " + energy);
        });
    }

    private static int block(String name) {
        for (net.minecraft.block.Block block : net.minecraft.block.Block.BY_ID) {
            if (block != null && block.getClass().getName().endsWith("." + name)) {
                return block.id;
            }
        }
        throw new IllegalStateException("no " + name + " here");
    }

    /** The number of that name of a mod's block entity, set first when {@code value} is not -1. */
    private static int field(Object entity, String name, int value) {
        try {
            java.lang.reflect.Field field = entity.getClass().getField(name);
            if (value != -1) {
                field.setAccessible(true);
                field.set(entity, field.getType() == short.class ? (Object) (short) value : (Object) value);
            }
            return ((Number) field.get(entity)).intValue();
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    /** Both jump, one with the boost key: only its boots take the leap's 1,000. */
    private void leap(Mate one, Mate other) {
        wear(BOOTS, "itemArmorQuantumBoots");
        int[] before = new int[2];
        then(() -> {
            before[0] = number(one, BOOTS, "charge");
            before[1] = number(other, BOOTS, "charge");
            one.act("key " + BOOST + " true");
        });
        rest(4);
        hold(3, () -> {
            one.act("key " + JUMP + " true");
            other.act("key " + JUMP + " true");
        });
        hold(50, () -> {
            one.act("key " + JUMP + " false");
            other.act("key " + JUMP + " false");
            one.act("key " + BOOST + " false");
        });
        then(() -> {
            int paid = before[0] - number(one, BOOTS, "charge");
            int others = before[1] - number(other, BOOTS, "charge");
            tell(paid >= 1000 && paid < 3000 && height(one) > 3, one.name + "'s leap with boost rose " + height(one)
                    + " and took " + paid);
            tell(others == 0 && height(other) < 2, other.name + "'s jump without it rose " + height(other) + " and took "
                    + others);
        });
    }

    /** One flies on the jump key while the other stands; then the other hovers while the first one stands. */
    private void jetpack(Mate one, Mate other) {
        wear(CHEST, "itemArmorJetpackElectric");
        int[] before = new int[2];
        then(() -> {
            before[0] = number(one, CHEST, "charge");
            before[1] = number(other, CHEST, "charge");
        });
        hold(20, () -> one.act("key " + JUMP + " true"));
        hold(60, () -> one.act("key " + JUMP + " false"));
        then(() -> {
            int paid = before[0] - number(one, CHEST, "charge");
            int others = before[1] - number(other, CHEST, "charge");
            tell(paid > 0 && height(one) > 2, one.name + "'s jetpack rose " + height(one) + " and took " + paid);
            tell(others == 0 && height(other) < 0.1, other.name + "'s jetpack at rest rose " + height(other) + " and took "
                    + others);
            other.act("key " + MODE + " true");
        });
        rest(2);
        hold(4, () -> other.act("key " + JUMP + " true"));
        then(() -> {
            other.act("key " + MODE + " false");
            other.act("key " + JUMP + " false");
            other.act("close"); // what a pack's own mod opened on the mode key keeps its keys until then
        });
        rest(4);
        then(() -> tell(number(other, CHEST, "hoverMode") == 1 && number(one, CHEST, "hoverMode") != 1,
                "hover mode is " + number(other, CHEST, "hoverMode") + " for " + other.name + ", who asked, and "
                        + number(one, CHEST, "hoverMode") + " for " + one.name + seen(other)));
        rest(20);
    }

    /** One turns its engine on and flies on the jump key; the other holds jump with its engine off. */
    private void engine(Mate one, Mate other) {
        if (item("ItemGraviChestPlate") == null) {
            then(() -> System.out.println("PLAY note no gravitation chestplate here"));
            return;
        }
        wear(CHEST, "ItemGraviChestPlate");
        then(() -> one.act("key " + FLY + " true"));
        rest(4);
        then(() -> one.act("key " + FLY + " false"));
        rest(4);
        twice();
        then(() -> {
            boolean grounded = item("ItemSwiftWolfRing") != null; // EE2 takes flight from who has none of its rings
            tell(number(one, CHEST, "isFlyActive") == 1 && height(one) > 3 != grounded, one.name + "'s engine is "
                    + number(one, CHEST, "isFlyActive") + " with " + number(one, CHEST, "charge") + ": rose " + height(one));
            tell(number(other, CHEST, "isFlyActive") != 1 && height(other) < 2, other.name + "'s engine is "
                    + number(other, CHEST, "isFlyActive") + ": rose " + height(other));
            one.act("key " + JUMP + " false");
            other.act("key " + JUMP + " false");
            one.act("key " + FLY + " true");
        });
        rest(4);
        then(() -> one.act("key " + FLY + " false"));
        rest(60);
    }

    /** One has EE2's Swiftwolf ring in its hand; both press the flight's keys. */
    private void ring(Mate one, Mate other) {
        if (item("ItemSwiftWolfRing") == null) {
            then(() -> System.out.println("PLAY note no Swiftwolf ring here"));
            return;
        }
        wear(CHEST, null);
        then(() -> {
            one.player().inventory.items[0] = new ItemStack(item("ItemSwiftWolfRing"), 1, 0);
            one.player().inventory.items[1] = new ItemStack(net.minecraft.item.Item.BY_ID[348], 64, 0);
        });
        rest(10);
        twice();
        then(() -> {
            tell(height(one) > 3, one.name + "'s ring: rose " + height(one));
            tell(height(other) < 2, other.name + " with none: rose " + height(other));
            one.act("key " + JUMP + " false");
            other.act("key " + JUMP + " false");
            one.player().inventory.items[0] = null;
            one.player().inventory.items[1] = null;
        });
        rest(60);
    }

    /** Both press jump twice, as one that flies does, and hold it. */
    private void twice() {
        for (String down : new String[] {" true", " false", " true"}) {
            hold(2, () -> both("key " + JUMP + down));
        }
        hold(30, () -> { });
    }

    private void both(String line) {
        a.act(line);
        b.act(line);
    }

    /** Does it, then watches how high both get for so many ticks. */
    private void hold(int ticks, Act act) {
        then(act);
        for (int i = 0; i < ticks; i++) {
            rest(1);
            then(() -> {
                top[0] = Math.max(top[0], a.player().y);
                top[1] = Math.max(top[1], b.player().y);
            });
        }
    }

    /** Both stand on the floor at full health in nothing but a charged piece of that name, or in none. */
    private void wear(int slot, String name) {
        then(() -> {
            for (Mate mate : mates) {
                java.util.Arrays.fill(mate.player().inventory.armor, null);
                mate.player().inventory.armor[slot] = name == null ? null : charged(new ItemStack(item(name), 1, 0));
                mate.player().health = 20;
                new HostedGame(host, mate).teleport(mate == a ? -4.5 : 4.5, LOW, mate == a ? -4.5 : 4.5, 0.0F, 30.0F);
            }
        });
        rest(20);
        then(() -> {
            top[0] = a.player().y;
            top[1] = b.player().y;
            from[0] = top[0];
            from[1] = top[1];
        });
    }

    private double height(Mate mate) {
        int i = mate == a ? 0 : 1;
        return Math.round((top[i] - from[i]) * 100) / 100.0;
    }

    /** The item of that name, or of that class. */
    private static Item item(String name) {
        for (Item item : Item.BY_ID) {
            if (item != null && (item.getClass().getName().endsWith("." + name)
                    || String.valueOf(item.getTranslationKey()).endsWith(name))) {
                return item;
            }
        }
        return null;
    }

    /** Filled as IC2 itself fills it. */
    private static ItemStack charged(ItemStack stack) {
        for (Item item : Item.BY_ID) {
            if (item != null && item.getClass().getName().endsWith("ic2.common.ItemArmorJetpackElectric")) {
                String ic2 = item.getClass().getName().replace("ItemArmorJetpackElectric", "ElectricItem");
                try {
                    Class.forName(ic2, true, item.getClass().getClassLoader()).getMethod("charge", ItemStack.class, int.class,
                            int.class, boolean.class, boolean.class).invoke(null, stack, 200000, 4, true, false);
                    return stack;
                } catch (ReflectiveOperationException error) {
                    throw new IllegalStateException(error);
                }
            }
        }
        throw new IllegalStateException("no IC2 here");
    }

    /** A number of the data of the piece worn there, on the host; -1 for none. */
    private static int number(Mate mate, int slot, String name) {
        NbtCompound saved = new NbtCompound();
        ItemStack stack = mate.player().inventory.armor[slot];
        if (stack != null) {
            stack.writeNbt(saved);
        }
        NbtCompound tag = saved.getCompound("tag");
        String text = tag.contains(name) ? String.valueOf(value(tag, name)) : "-1";
        return text.equals("true") ? 1 : text.equals("false") ? 0 : Integer.parseInt(text);
    }

    private static Object value(NbtCompound tag, String name) {
        return name.equals("charge") ? (Object) tag.getInt(name) : tag.getByte(name);
    }

    /** What a guest whose keys did nothing looks at, and how it is. */
    private static String seen(Mate mate) {
        return " (" + mate.name + "'s screen: " + mate.act("screen") + ", health " + mate.player().health + ")";
    }

    private static void tell(boolean holds, String what) {
        if (holds) {
            ok(what);
        } else {
            fail(what);
        }
    }
}
