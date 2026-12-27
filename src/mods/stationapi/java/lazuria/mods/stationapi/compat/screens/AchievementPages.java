package lazuria.mods.stationapi.compat.screens;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import lazuria.mods.stationapi.compat.start.LaunchFindings;
import lazuria.mods.stationapi.compat.textures.SheetPlaces;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Rule {@code classes.achievements-owner} (docs/resolver/classes.md, "Class ownership"): a jar-mod's achievements
 * screen with its own page list (a classic pack's, on Shockah's {@code ACPage}) owns the screen, and StationAPI's
 * achievements screen mixin stays out of it (the Ornithe host's {@code AchievementsOwner}). StationAPI's mods put
 * their achievements on StationAPI's pages ({@code AchievementPage}); the first time the screen is made, each of
 * those pages but the game's own (the copy's first page holds those) becomes a page of the copy's
 * list, with its title and achievements, so a StationAPI mod's achievements keep their own page. Read through
 * reflection: the loader links against neither.
 */
public final class AchievementPages {
    /** The game's achievements screen (Feather {@code AchievementsScreen}, official {@code xm}). */
    public static final String SCREEN = "net/minecraft/unmapped/C_15891356";
    private static final String PAGE = "ACPage";
    /** The game's drawing of a piece of the bound image ({@code DrawContext}, official {@code ub.b}). */
    private static final String BLIT = "m_66359748";
    private static final String STATION_PAGE = "net.modificationstation.stationapi.api.client.gui.screen.achievement"
            + ".AchievementPage";
    /** The game's translation ({@code I18n.translate}, official {@code do.a(String)}). */
    private static final String I18N = "net.minecraft.unmapped.C_76536438";
    private static final String TRANSLATE = "m_79832914";
    /** StationAPI's page of the game's own achievements ({@code stationapi:minecraft}): the copy's first page. */
    private static final String GAME_PAGE = "stationapi.minecraft";
    private static final String SELF = AchievementPages.class.getName().replace('.', '/');
    private static boolean joined;

    private AchievementPages() {
    }

    /** The screen calling {@link #joinStationPages} first in each constructor; null when it keeps no pages. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        if (!pagedCopy(node)) {
            return null;
        }
        for (MethodNode method : node.methods) {
            tiles(method);
            if (method.name.equals("<init>")) {
                method.instructions.insert(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "joinStationPages", "()V",
                        false));
            }
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** The background's blocks drawn by {@link #backgroundTile}: the blit after the copy asks for a block's sprite. */
    private static void tiles(MethodNode method) {
        boolean sprite = false;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (!(insn instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) insn;
            if (call.name.equals("bgGetSprite")) {
                sprite = true;
            } else if (sprite && call.name.equals(BLIT) && call.desc.equals("(IIIIII)V")) {
                method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "backgroundTile",
                        "(Ljava/lang/Object;IIIIII)V", false));
                sprite = false;
            }
        }
    }

    /** A block of the background: the game's blit, its coordinates a place in the terrain sheet, from the atlas. */
    public static void backgroundTile(Object screen, int x, int y, int u, int v, int width, int height)
            throws Throwable {
        float left = u / 256F;
        float top = v / 256F;
        float right = (u + width) / 256F;
        float bottom = (v + height) / 256F;
        SheetPlaces.quad(x, y, width, height, new float[] {left, top, right, bottom});
    }

    private static boolean pagedCopy(ClassNode copy) {
        for (MethodNode method : copy.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof MethodInsnNode && (((MethodInsnNode) insn).owner.equals(PAGE)
                        || ((MethodInsnNode) insn).owner.equals("SAPI"))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Once: each StationAPI page but the game's own becomes a page of the copy's list. */
    public static synchronized void joinStationPages() {
        if (joined) {
            return;
        }
        joined = true;
        try {
            ClassLoader loader = AchievementPages.class.getClassLoader();
            Class<?> station = Class.forName(STATION_PAGE, true, loader);
            Field all = station.getDeclaredField("PAGES");
            all.setAccessible(true);
            List<?> pages = (List<?>) all.get(null);
            Class<?> page = Class.forName(PAGE, true, loader);
            Method add = null;
            for (Method method : page.getMethods()) {
                if (method.getName().equals("addAchievements") && method.getParameterCount() == 1) {
                    add = method;
                }
            }
            Method translate = Class.forName(I18N, true, loader).getMethod(TRANSLATE, String.class);
            Class<?> achievement = add.getParameterTypes()[0].getComponentType();
            for (Object each : pages) {
                String name = (String) station.getMethod("name").invoke(each);
                if (name.equals(GAME_PAGE)) {
                    continue;
                }
                List<?> achievements = (List<?>) station.getMethod("getAchievements").invoke(each);
                Object array = Array.newInstance(achievement, achievements.size());
                for (int i = 0; i < achievements.size(); i++) {
                    Array.set(array, i, achievements.get(i));
                }
                Object title = translate.invoke(null, "gui.stationapi.achievementPage." + name);
                add.invoke(page.getConstructor(String.class).newInstance(title), array);
                LaunchFindings.recordFinding("classes.achievements-pages: StationAPI's achievement page " + name
                        + " joins the jar-mod's pages with " + achievements.size() + " achievements");
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            throw new IllegalStateException("classes.achievements-owner: StationAPI's pages unreadable: " + error,
                    error);
        }
    }
}
