package lazuria.tests.accept.guest.together;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.locale.Language;

/**
 * The names of 1.2.5's machines and items where Beta and its mods look for them, by {@code <key>.name} ({@code guests125
 * --play=names}): What's This shows over a block what it finds there, and showed "tile.harvester.0.name". Each kind of
 * item that tells its own name has it there, on a guest's client.
 */
final class NamesPlay extends Script {
    NamesPlay(Host host, List<Mate> mates) {
        super(host, mates);
        then(this::floor);
        join(mates.get(0), 0.5, -1.5);
        then(() -> {
            String[] told = mates.get(0).act("names").split("\n");
            String what = "names: " + told[0];
            System.out.println("PLAY note names: " + String.join(" | ", java.util.Arrays.asList(told).subList(1, Math.min(told.length, 25))));
            if (told.length == 1) {
                ok(what);
            } else {
                fail(what);
            }
        });
    }

    static String nameless() {
        try {
            Class<?> tips = Class.forName("lazuria.mods.bridge125.api.era.Tooltips");
            Class<?> probes = Class.forName("lazuria.mods.bridge125.api.era.ItemProbes");
            java.lang.reflect.Method own = tips.getMethod("displayName", Item.class, ItemStack.class);
            java.lang.reflect.Method era = probes.getMethod("isEra125", Item.class);
            Set<String> without = new TreeSet<>();
            java.util.Map<String, Set<String>> names = new java.util.TreeMap<>();
            int kinds = 0;
            for (Item item : Item.BY_ID) {
                for (int damage = 0; item != null && (Boolean) era.invoke(null, item) && damage < (item.hasCustomData() ? 16 : 1); damage++) {
                    try {
                        ItemStack stack = new ItemStack(item, 1, damage);
                        String key = item.getTranslationKey(stack);
                        String name = (String) own.invoke(null, item, stack);
                        String found = Language.getInstance().translate(key + ".name");
                        boolean named = name != null && !name.trim().isEmpty() && !name.equals(key) && !name.equals(key + ".name");
                        kinds += named ? 1 : 0;
                        if (named && found.equals(key + ".name")) {
                            names.computeIfAbsent(found, any -> new TreeSet<>()).add(name.trim());
                        }
                    } catch (RuntimeException | java.lang.reflect.InvocationTargetException unknown) {
                        // a damage the item does not know
                    }
                }
            }
            int shared = names.size();
            names.values().removeIf(several -> several.size() > 1); // one line cannot name them all
            shared -= names.size();
            names.forEach((line, name) -> without.add(line + " is " + name));
            return without.size() + " of " + kinds + " named kinds have no name there, and " + shared + " lines stand for several" + (without.isEmpty() ? "" : "\n"
                    + String.join("\n", without));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }
}
