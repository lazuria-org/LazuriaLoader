package lazuli.loader.host.ornithe;

import java.lang.reflect.Field;
import java.util.Collection;
import java.util.Iterator;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;

/**
 * Rule {@code classes.achievements-owner} (loader/docs/RESOLVER.md, "Class ownership"): with several ecosystems,
 * a jar-mod's achievements screen that keeps its own page list (MangoPack's, on Shockah's {@code ACPage}) owns the
 * screen. StationAPI's achievements screen mixin adds a second page list to it (its own previous and next buttons,
 * title and per-page drawing) whose drawing hooks look for the game's code the copy rewrote: three of them found
 * nothing or other places. That mixin stays out of the copy, each removal logged; StationAPI's pages join the copy's
 * page list instead (the stationapi adapter's {@code AchievementPages}). Any other mixin into the screen, a screen
 * without its own page list and a single-ecosystem launch are unchanged.
 */
final class AchievementsOwner {
    /** The game's achievements screen (Feather {@code AchievementsScreen}, official {@code xm}). */
    static final String SCREEN = "net/minecraft/unmapped/C_15891356";
    private static final String STATION = "net.modificationstation.stationapi.mixin.achievement.";
    /** Shockah's page list: the class of a page, and the class whose {@code ac*} methods keep the list. */
    private static final String PAGE = "ACPage";
    private static final String PAGES = "SAPI";

    private AchievementsOwner() {
    }

    /** Before Mixin applies the screen's mixins: StationAPI's achievements screen mixin leaves the list. */
    static void keepOut(ITargetClassContext context) {
        ClassNode target = context.getClassNode();
        if (System.getProperty("lazuli.loader.resolve.ids") == null || !SCREEN.equals(target.name)
                || !ReplaceFirst.replacedGame(target.name) || !keepsShockahPages(target)) {
            return;
        }
        try {
            Field field = context.getClass().getDeclaredField("mixins");
            field.setAccessible(true);
            for (Iterator<?> each = ((Collection<?>) field.get(context)).iterator(); each.hasNext(); ) {
                String mixin = ((IMixinInfo) each.next()).getClassName();
                if (mixin.startsWith(STATION)) {
                    each.remove();
                    System.err.println("lazuli-loader: classes.achievements-owner: " + target.name + ": " + mixin
                            + " stays out of the jar-mod's achievements screen, which keeps its own pages");
                }
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            throw new IllegalStateException("classes.achievements-owner: the screen's mixins unreadable: " + error,
                    error);
        }
    }

    /** Whether the copy keeps its own page list: it calls Shockah's page list ({@code SAPI.ac*}) or a page. */
    static boolean keepsShockahPages(ClassNode copy) {
        for (MethodNode method : copy.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                if (!(insn instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) insn;
                if (call.owner.equals(PAGE) || call.owner.equals(PAGES) && call.name.startsWith("ac")) {
                    return true;
                }
            }
        }
        return false;
    }
}
