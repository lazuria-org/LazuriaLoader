package lazuria.tests.accept.guest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.inventory.menu.InventoryMenu;

/**
 * A guest that visits blocks and uses each one ({@code accept.tour}: lines {@code name x y z blockX blockY blockZ face}).
 * It prints one line per stop: {@code TOUR <name> menu <class> <slots>}, {@code screen <class>}, {@code nothing <block id>},
 * {@code absent} when the block never came, or {@code dead}. A stop waits for what it needs instead of a number of
 * ticks: a teleport arrives before the ground does, and a guest that fell through it died or used blocks it could not
 * see, which a fixed script reported as opened screens.
 */
final class Tour {
    private static final int ARRIVE = 800;
    private static final int SETTLE = 10;
    private static final int OPEN = 60;
    private final List<String> stops;
    private int next;
    private int waited;
    private int seen;
    private int used = -1;
    private int found = -1;
    private String result;
    private boolean retried;
    private InventoryMenu own;

    Tour(String file) throws IOException {
        stops = Files.readAllLines(Paths.get(file), StandardCharsets.UTF_8);
        stops.removeIf(line -> line.trim().isEmpty());
    }

    /** One tick, before the game's own; true when every stop is done. */
    boolean tick(Minecraft mc) {
        if (next >= stops.size()) {
            return true;
        }
        String[] w = stops.get(next).trim().split(" +");
        int[] at = new int[7];
        for (int i = 0; i < 7; i++) {
            at[i] = Integer.parseInt(w[i + 1]);
        }
        if (mc.player.health <= 0) {
            mc.player.respawn();
            mc.openScreen(null);
            if (retried) {
                done(w[0], "dead");
            } else {
                again();
                retried = true;
            }
            return false;
        }
        double x = at[0] + 0.5;
        double z = at[2] + 0.5;
        if (waited % 100 == 0) {
            mc.openScreen(null);
            mc.player.closeMenu();
            own = mc.player.menu;
            mc.player.sendChat("/tele " + at[0] + " " + at[1] + " " + at[2]);
        }
        waited++;
        boolean near = Math.abs(mc.player.x - x) < 3 && Math.abs(mc.player.z - z) < 3;
        int block = near ? mc.world.getBlock(at[3], at[4], at[5]) : 0;
        if (near && mc.world.getBlock(at[0], at[1] - 1, at[2]) == 0 && block == 0) {
            mc.player.setPosition(x, at[1] + 1.7, z); // the ground is not here yet: stay above it
            mc.player.velocityY = 0;
            mc.player.fallDistance = 0;
        }
        if (used < 0) {
            seen = block == 0 ? 0 : seen + 1;
            if (seen > SETTLE) {
                mc.interactionManager.useBlock(mc.player, mc.world, mc.player.inventory.getSelectedItem(), at[3], at[4],
                        at[5], at[6]);
                used = 0;
            } else if (waited > ARRIVE) {
                done(w[0], "absent");
            }
            return false;
        }
        used++;
        waited = 1; // no teleport while a menu may open
        if (found < 0 && (mc.player.menu != own || mc.screen != null)) {
            found = used;
        }
        if (found >= 0 && used > found + SETTLE) {
            result = mc.player.menu != own ? "menu " + mc.player.menu.getClass().getName() + " "
                    + mc.player.menu.slots.size() : mc.screen != null ? "screen " + mc.screen.getClass().getName()
                    : "closed at once";
            done(w[0], result);
        } else if (found < 0 && used > OPEN) {
            done(w[0], "nothing " + block);
        }
        return false;
    }

    private void done(String name, String what) {
        System.out.println("TOUR " + name + " " + what);
        next++;
        retried = false;
        again();
    }

    private void again() {
        waited = 0;
        seen = 0;
        used = -1;
        found = -1;
    }
}
