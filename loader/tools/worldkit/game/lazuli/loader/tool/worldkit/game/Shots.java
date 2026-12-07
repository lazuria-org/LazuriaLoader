package lazuli.loader.tool.worldkit.game;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.SurvivalInteractionManager;

/**
 * Overview pictures of a world in a windowed client: {@code worldkit.open=WORLD} opens that save from
 * the title screen, then each line {@code LABEL X Y Z YAW PITCH} of {@code worldkit.shots} holds the
 * player at that pose (no gravity: the pose is set every tick) for {@code worldkit.shot-ticks} ticks,
 * so the chunks around it render, and saves the game's own screenshot; the process ends after the
 * last one. Screenshots land in the game directory's {@code screenshots/}.
 */
final class Shots {
    private final List<String[]> poses = new ArrayList<>();
    private final String world;
    private final int hold;
    private int title;
    private int index;
    private int held;

    Shots(String world, Path file, int hold) throws IOException {
        this.world = world;
        this.hold = hold;
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (!line.trim().isEmpty() && !line.startsWith("#")) {
                poses.add(line.trim().split("\\s+"));
            }
        }
    }

    /** Called every client tick, world or not; true once the last picture is saved. */
    boolean tick(Minecraft mc, File gameDir) {
        if (mc.world == null) {
            if (!world.isEmpty() && ++title == 40) {
                System.out.println("[worldkit] opening " + world);
                mc.interactionManager = new SurvivalInteractionManager(mc);
                mc.startGame(world, world, 0L);
                mc.openScreen(null);
            }
            return false;
        }
        if (mc.player == null || index >= poses.size()) {
            return index >= poses.size();
        }
        if (mc.screen != null) {
            mc.openScreen(null);
        }
        String[] p = poses.get(index);
        mc.player.setPositionAndAngles(Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]),
                Float.parseFloat(p[4]), Float.parseFloat(p[5]));
        mc.player.velocityX = 0;
        mc.player.velocityY = 0;
        mc.player.velocityZ = 0;
        mc.player.fallDistance = 0;
        mc.options.hideGui = true;
        if (++held >= hold) {
            System.out.println("[worldkit] shot " + p[0] + ": " + shot(mc, gameDir));
            held = 0;
            index++;
        }
        return false;
    }

    private static String shot(Minecraft mc, File gameDir) {
        return net.minecraft.client.Screenshot.take(gameDir, mc.width, mc.height);
    }
}
