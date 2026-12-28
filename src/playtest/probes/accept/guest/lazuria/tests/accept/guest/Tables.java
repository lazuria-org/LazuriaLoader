package lazuria.tests.accept.guest;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collection;
import java.util.Map;
import java.util.TreeSet;
import net.minecraft.block.Block;
import net.minecraft.item.Item;

/**
 * Every number and name the game's tables hold once all mods are loaded, a line each: two packs' lists side by side
 * show what a mod of the larger one took from the smaller ({@code accept.tables}, the file to write).
 */
final class Tables {
    private Tables() {
    }

    static void write(String file) throws IOException {
        TreeSet<String> out = new TreeSet<>();
        for (int id = 0; id < Block.BY_ID.length; id++) {
            if (Block.BY_ID[id] != null) {
                out.add("block " + id + " " + Block.BY_ID[id].getClass().getName() + " " + Block.BY_ID[id].getTranslationKey());
            }
        }
        for (int id = 0; id < Item.BY_ID.length; id++) {
            if (Item.BY_ID[id] != null) {
                out.add("item " + id + " " + Item.BY_ID[id].getClass().getName() + " " + Item.BY_ID[id].getTranslationKey());
            }
        }
        maps("entity", net.minecraft.entity.Entities.class, out);
        maps("block-entity", net.minecraft.block.entity.BlockEntity.class, out);
        maps("packet", net.minecraft.network.packet.Packet.class, out);
        maps("stat", net.minecraft.stat.Stats.class, out);
        Files.write(Paths.get(file), out, StandardCharsets.UTF_8);
        System.out.println("GUEST tables " + out.size() + " in " + file);
    }

    /** Each entry of a class's static maps and lists, under the field's place in the class. */
    private static void maps(String table, Class<?> type, TreeSet<String> out) {
        int place = 0;
        for (Field field : type.getDeclaredFields()) {
            place++;
            if (!Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            try {
                field.setAccessible(true);
                Object held = field.get(null);
                if (held instanceof Map) {
                    for (Map.Entry<?, ?> e : ((Map<?, ?>) held).entrySet()) {
                        out.add(table + "." + place + " " + text(e.getKey()) + " " + text(e.getValue()));
                    }
                } else if (held instanceof Collection) {
                    for (Object each : (Collection<?>) held) {
                        out.add(table + "." + place + " " + text(each));
                    }
                }
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            }
        }
    }

    private static String text(Object o) {
        if (o instanceof net.minecraft.stat.Stat) {
            net.minecraft.stat.Stat stat = (net.minecraft.stat.Stat) o;
            return stat.id + " " + stat.getClass().getName() + " " + stat.key;
        }
        return o instanceof Class ? ((Class<?>) o).getName() : String.valueOf(o).replaceAll("@[0-9a-f]+$", "");
    }
}
