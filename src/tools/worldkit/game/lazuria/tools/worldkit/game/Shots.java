package lazuria.tools.worldkit.game;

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
 * the title screen, then each line {@code LABEL X Y Z YAW PITCH [TIME]} of {@code worldkit.shots} holds
 * the player at that pose (no gravity: the pose is set every tick) for {@code worldkit.shot-ticks} ticks,
 * so the chunks around it render, and saves a picture of the frame. The clock is held at the pose's
 * time of day ({@code TIME} in ticks, default 6000: noon) every tick (a pack may move it), and the
 * window counts as unfocused so a display without a window manager does not pause the game. The
 * process ends after the last picture; pictures land in the game directory's {@code screenshots/}.
 */
final class Shots {
    private final List<String[]> poses = new ArrayList<>();
    private final String world;
    private final int hold;
    private int title;
    private int index;
    private int held;
    private long day = -1;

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
    boolean tick(Minecraft mc, File gameDir) throws IOException {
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
        String[] p = poses.get(index);
        if (day < 0) {
            day = mc.world.getTime() / 24000 * 24000 + 24000;
        }
        mc.world.setTime(day + (p.length > 6 ? Long.parseLong(p[6]) : 6000));
        mc.focused = false;
        if (mc.screen != null) {
            mc.openScreen(null);
        }
        mc.player.setPositionAndAngles(Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]),
                Float.parseFloat(p[4]), Float.parseFloat(p[5]));
        mc.player.velocityX = 0;
        mc.player.velocityY = 0;
        mc.player.velocityZ = 0;
        mc.player.fallDistance = 0;
        mc.options.hideGui = true;
        if (++held == hold - 40) {
            System.out.println("[worldkit] hold " + p[0]);
        }
        if (held >= hold) {
            System.out.println("[worldkit] shot " + p[0] + ": " + shot(mc, gameDir));
            held = 0;
            index++;
        }
        return false;
    }

    /**
     * Reads the back buffer (the last frame drawn) through LWJGL, by reflection since the game-linked
     * half is compiled without it, and writes {@code screenshots/worldkit-N.png}; the game's own screenshot class is avoided, since
     * a pack may patch it.
     */
    private String shot(Minecraft mc, File gameDir) throws IOException {
        File dir = new File(gameDir, "screenshots");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("cannot make " + dir);
        }
        return save(mc, new File(dir, "worldkit-" + index + ".png"));
    }

    static String save(Minecraft mc, File out) throws IOException {
        int w = mc.width;
        int h = mc.height;
        java.nio.ByteBuffer pixels = java.nio.ByteBuffer.allocateDirect(w * h * 3).order(java.nio.ByteOrder.nativeOrder());
        try {
            Class<?> gl = Class.forName("org.lwjgl.opengl.GL11");
            gl.getMethod("glReadBuffer", int.class).invoke(null, 0x0405);
            gl.getMethod("glPixelStorei", int.class, int.class).invoke(null, 0x0D05, 1);
            gl.getMethod("glReadPixels", int.class, int.class, int.class, int.class, int.class, int.class,
                    java.nio.ByteBuffer.class).invoke(null, 0, 0, w, h, 0x1907, 0x1401, pixels);
        } catch (ReflectiveOperationException error) {
            throw new IOException("glReadPixels: " + error, error);
        }
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = ((h - 1 - y) * w + x) * 3;
                image.setRGB(x, y, (pixels.get(i) & 255) << 16 | (pixels.get(i + 1) & 255) << 8 | pixels.get(i + 2) & 255);
            }
        }
        javax.imageio.ImageIO.write(image, "png", out);
        return out.toString();
    }
}
