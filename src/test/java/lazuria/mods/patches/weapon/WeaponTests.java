package lazuria.mods.patches.weapon;

import java.io.InputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

public final class WeaponTests extends ClassLoader {
    private WeaponTests() {
        super(WeaponTests.class.getClassLoader());
    }

    public static final class Weapon {
        public boolean reloadDone = true;
        public int reloadProgress;
        public Object itemStack;

        public boolean shoot(Object stack) {
            if (!reloadDone) {
                return false;
            }
            itemStack = stack;
            reloadDone = false;
            reloadProgress = 0;
            return true;
        }

        public void tick(Object stack) {
            if (stack == itemStack) {
                cycleReloadProgress(++reloadProgress, null);
            }
        }

        public void cycleReloadProgress(int ticks, Object world) {
            reloadDone = ticks >= 2;
        }
    }

    public static void testWeaponsReloadOnTheirOwnStack() throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = Weapon.class.getResourceAsStream("WeaponTests$Weapon.class")) {
            new ClassReader(in).accept(node, 0);
        }
        if (!WeaponPatch.separate(node)) {
            throw new AssertionError("weapon missed");
        }
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(out);
        byte[] bytes = out.toByteArray();
        Class<?> type = new WeaponTests().defineClass(null, bytes, 0, bytes.length);
        Object gun = type.getConstructor().newInstance();
        Object a = new Object();
        Object b = new Object();
        java.lang.reflect.Method shoot = type.getMethod("shoot", Object.class);
        java.lang.reflect.Method tick = type.getMethod("tick", Object.class);
        if (!(Boolean) shoot.invoke(gun, a) || !(Boolean) shoot.invoke(gun, b)) {
            throw new AssertionError("both start loaded");
        }
        tick.invoke(gun, a);
        tick.invoke(gun, b);
        tick.invoke(gun, a);
        if (!(Boolean) shoot.invoke(gun, a) || (Boolean) shoot.invoke(gun, b)) {
            throw new AssertionError("only the first has reloaded");
        }
    }
}
