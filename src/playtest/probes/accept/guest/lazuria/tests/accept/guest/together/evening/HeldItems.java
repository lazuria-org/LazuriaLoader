package lazuria.tests.accept.guest.together.evening;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.item.ItemStack;

/** What each of the two holds as the host stops, slot by slot, and again as they come back. */
final class HeldItems {
    private final Hands h;

    HeldItems(Hands h) {
        this.h = h;
    }

    private List<String> now() {
        List<String> out = new ArrayList<>();
        for (int guest : new int[] {Clicks.BUILDER, Clicks.OTHER}) {
            h.act(guest, "close");
            for (ItemStack[] part : new ItemStack[][] {h.player(guest).inventory.items, h.player(guest).inventory.armor}) {
                for (int i = 0; i < part.length; i++) {
                    out.add("guest " + guest + (part.length > 4 ? " slot " : " worn ") + i + ": " + (part[i] == null ? "nothing"
                            : part[i].id + ":" + part[i].getMetadata() + "*" + part[i].size));
                }
            }
        }
        return out;
    }

    void write() throws IOException {
        Files.write(file(), now(), StandardCharsets.UTF_8);
    }

    void compare() throws IOException {
        List<String> before = Files.readAllLines(file(), StandardCharsets.UTF_8);
        List<String> now = now();
        int stacks = 0;
        for (int i = 0; i < before.size(); i++) {
            stacks += before.get(i).endsWith("nothing") ? 0 : 1;
            if (!before.get(i).equals(now.get(i))) {
                h.fail("over the start " + before.get(i) + " became " + now.get(i));
            }
        }
        h.ok("evening: looked at the " + stacks + " stacks both held as the host stopped");
    }

    private static Path file() {
        return Paths.get(System.getProperty("accept.kept") + ".evening");
    }
}
