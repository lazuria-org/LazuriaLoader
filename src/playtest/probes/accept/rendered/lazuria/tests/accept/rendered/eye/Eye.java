package lazuria.tests.accept.rendered.eye;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.nio.file.Paths;
import javax.imageio.ImageIO;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * The eye inside a rendered client: LWJGL calls it with each finished frame ({@code LwjglEyes}). It runs the
 * script ({@code eye.script}), saves frames as PNG files ({@code eye.out}) and watches for a game that stops drawing
 * ({@code eye.hang} seconds), closes its window or ends its game thread. Any of those ends the process with a status
 * that is not 0 and the stacks of the threads.
 */
public final class Eye {
    private static final Path OUT = Paths.get(System.getProperty("eye.out", "."));
    private static EyeScript script;
    private static volatile Thread drawing;
    private static volatile long lastFrame = System.currentTimeMillis();
    private static int frames;

    private Eye() {
    }

    /** A finished frame, in the back buffer. */
    public static void frame() {
        lastFrame = System.currentTimeMillis();
        frames++;
        try {
            if (script == null) {
                drawing = Thread.currentThread();
                EyeGame game = new EyeGame(new EyeNames(System.getProperty("eye.calamus"),
                        System.getProperty("eye.feather"), System.getProperty("eye.names", "")));
                script = new EyeScript(Paths.get(System.getProperty("eye.script")), game);
                Thread watch = new Thread(Eye::watch, "eye-watch");
                watch.setDaemon(true);
                watch.start();
                say(driver());
            }
            drawing = Thread.currentThread();
            script.frame();
        } catch (IOException | RuntimeException error) {
            error.printStackTrace(System.out);
            shot("failed");
            if (Boolean.getBoolean("eye.live")) { // somebody types the commands: the next one may do better
                return;
            }
            quit(5, "the script failed: " + error.getMessage());
        }
    }

    /** The game closes its window: with no {@code quit} in the script, it crashed or gave up. */
    public static void closing() {
        new Throwable("[eye] who closes the window").printStackTrace(System.out);
        quit(4, "the game closed its window");
    }

    private static void watch() {
        long hang = 1000L * Integer.getInteger("eye.hang", 180);
        while (true) {
            try {
                Thread.sleep(500);
            } catch (InterruptedException stop) {
                return;
            }
            Thread game = drawing;
            if (game != null && !game.isAlive()) {
                quit(4, "the game thread " + game.getName() + " ended");
            }
            if (System.currentTimeMillis() - lastFrame > hang) {
                for (java.util.Map.Entry<Thread, StackTraceElement[]> e : Thread.getAllStackTraces().entrySet()) {
                    say("thread " + e.getKey().getName() + " " + e.getKey().getState());
                    for (StackTraceElement at : e.getValue()) {
                        say("    at " + at);
                    }
                }
                quit(3, "no frame for " + hang / 1000 + " s");
            }
        }
    }

    static void say(String line) {
        System.out.println("[eye] " + line);
    }

    static void quit(int status, String why) {
        say((status == 0 ? "done: " : "FAILED: ") + why + " (" + frames + " frames)");
        System.out.flush();
        Runtime.getRuntime().halt(status);
    }

    static String driver() {
        return "gl " + GL11.glGetString(GL11.GL_RENDERER) + " " + GL11.glGetString(GL11.GL_VERSION) + " window "
                + Display.getWidth() + "x" + Display.getHeight();
    }

    /** The GL state a frame ended with: what a mod left on or off shows here. */
    static String state() {
        int[] names = {GL11.GL_DEPTH_TEST, GL11.GL_BLEND, GL11.GL_ALPHA_TEST, GL11.GL_TEXTURE_2D, GL11.GL_LIGHTING,
            GL11.GL_FOG, GL11.GL_CULL_FACE, GL11.GL_SCISSOR_TEST, GL11.GL_STENCIL_TEST, GL11.GL_COLOR_LOGIC_OP};
        String[] words = {"depth", "blend", "alpha", "texture", "lighting", "fog", "cull", "scissor", "stencil", "logic"};
        StringBuilder out = new StringBuilder("state");
        for (int i = 0; i < names.length; i++) {
            out.append(GL11.glIsEnabled(names[i]) ? " +" : " -").append(words[i]);
        }
        int[] values = {GL11.GL_DEPTH_FUNC, GL11.GL_DEPTH_WRITEMASK, GL11.GL_COLOR_WRITEMASK, GL11.GL_ALPHA_TEST_FUNC,
            GL13.GL_ACTIVE_TEXTURE, GL11.GL_TEXTURE_BINDING_2D, GL11.GL_POLYGON_MODE, GL11.GL_VIEWPORT,
            GL15.GL_ARRAY_BUFFER_BINDING, GL30.GL_VERTEX_ARRAY_BINDING, GL11.GL_SHADE_MODEL};
        String[] called = {"depthfunc", "depthmask", "colormask", "alphafunc", "unit", "bound", "polygon", "viewport",
            "vbo", "vao", "shade"};
        for (int i = 0; i < called.length; i++) {
            java.nio.IntBuffer value = BufferUtils.createIntBuffer(16);
            GL11.glGetInteger(values[i], value);
            out.append(' ').append(called[i]).append(' ').append(value.get(0));
            for (int more = 1; more < 4 && (values[i] == GL11.GL_VIEWPORT || values[i] == GL11.GL_COLOR_WRITEMASK); more++) {
                out.append(',').append(value.get(more));
            }
        }
        java.nio.FloatBuffer matrix = BufferUtils.createFloatBuffer(16);
        GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF, matrix);
        out.append(" alpharef ").append(matrix.get(0));
        GL11.glGetFloat(GL11.GL_CURRENT_COLOR, matrix);
        out.append(" color ").append(matrix.get(0)).append(',').append(matrix.get(3));
        GL11.glGetFloat(GL11.GL_DEPTH_RANGE, matrix);
        out.append(" range ").append(matrix.get(0)).append(',').append(matrix.get(1));
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, matrix);
        out.append(" projection ").append(matrix.get(0)).append(',').append(matrix.get(5)).append(',').append(
                matrix.get(10)).append(" depth ").append(GL11.glGetInteger(GL11.GL_PROJECTION_STACK_DEPTH)).append('/')
                .append(GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH));
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, matrix);
        return out.append(" view ").append(matrix.get(12)).append(',').append(matrix.get(13)).append(',').append(
                matrix.get(14)).append(" error ").append(GL11.glGetError()).append(" program ").append(
                GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM)).append(" draw ").append(GL11.glGetInteger(
                GL30.GL_DRAW_FRAMEBUFFER_BINDING)).append('/').append(GL11.glGetInteger(GL11.GL_DRAW_BUFFER)).append(
                " read ").append(GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING)).append('/').append(
                GL11.glGetInteger(GL11.GL_READ_BUFFER)).toString();
    }

    static void shot(String name) {
        int width = Display.getWidth();
        int height = Display.getHeight();
        ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
        int reading = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0); // what the swap shows, whatever a mod left bound
        int buffer = GL11.glGetInteger(GL11.GL_READ_BUFFER);
        GL11.glReadBuffer(GL11.GL_BACK);
        GL11.glPushClientAttrib(GL11.GL_CLIENT_PIXEL_STORE_BIT);
        GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
        GL11.glReadPixels(0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        GL11.glPopClientAttrib();
        GL11.glReadBuffer(buffer);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, reading);
        save(name, width, height, pixels, true);
    }

    /** Saves a texture's picture: an atlas shows here which sprite holds what. */
    static void texture(int texture, String name) {
        int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        ByteBuffer pixels = BufferUtils.createByteBuffer(Math.max(1, width * height * 4));
        GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, bound);
        say("texture " + texture + " " + width + "x" + height);
        save(name, width, height, pixels, false);
    }

    /** Names each texture at least {@code size} wide. */
    static void textures(int size) {
        int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        for (int texture = 1; texture < 4096; texture++) {
            if (GL11.glIsTexture(texture)) {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
                int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
                if (width >= size) {
                    say("texture " + texture + " " + width + "x" + GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0,
                            GL11.GL_TEXTURE_HEIGHT));
                }
            }
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, bound);
    }

    private static void save(String name, int width, int height, ByteBuffer pixels, boolean flip) {
        BufferedImage image = new BufferedImage(width, height, flip ? BufferedImage.TYPE_INT_RGB
                : BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int at = ((flip ? height - 1 - y : y) * width + x) * 4;
                image.setRGB(x, y, (pixels.get(at + 3) & 255) << 24 | (pixels.get(at) & 255) << 16
                        | (pixels.get(at + 1) & 255) << 8 | pixels.get(at + 2) & 255);
            }
        }
        try {
            ImageIO.write(image, "png", OUT.resolve(name + ".png").toFile());
        } catch (IOException error) {
            throw new IllegalStateException("frame " + name, error);
        }
    }

    /** Resizes the window as a player drags its edge: the display server tells the game. */
    static void resize(int width, int height) {
        try {
            Field field = Display.class.getDeclaredField("display_impl");
            field.setAccessible(true);
            Object window = field.get(null);
            Method reshape = window.getClass().getDeclaredMethod("reshape", int.class, int.class, int.class, int.class);
            reshape.setAccessible(true);
            reshape.invoke(window, 0, 0, width, height);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("resize", error);
        }
    }
}
