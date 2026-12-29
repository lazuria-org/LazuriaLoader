package lazuria.mods.patches.portal;

import java.io.InputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

public final class PortalInputTests {
    private static boolean leftMouseDown;
    private static boolean rightMouseDown;

    private static boolean isButtonDown(int button) {
        return false;
    }

    private static void sendPacket(int kind) {
    }

    private static void worldTick() {
    }

    public boolean PortalGunTick(Object screen) {
        if (screen == null) {
            if (!leftMouseDown && isButtonDown(0)) {
                sendPacket(2);
                sendPacket(3);
                sendPacket(3);
                sendPacket(3);
                sendPacket(3);
            }
            if (!rightMouseDown && isButtonDown(1)) {
                sendPacket(3);
                sendPacket(3);
                sendPacket(3);
                sendPacket(3);
            }
            for (int i = 0; i < 3; i++) {
                leftMouseDown = isButtonDown(0);
                rightMouseDown = isButtonDown(1);
                leftMouseDown = isButtonDown(0);
                rightMouseDown = isButtonDown(1);
                leftMouseDown = isButtonDown(0);
                rightMouseDown = isButtonDown(1);
            }
        }
        worldTick();
        return true;
    }

    public static void testSwapAndShotAreOnePressAndNoSecondWorldTick() throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = PortalInputTests.class.getResourceAsStream("PortalInputTests.class")) {
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.EXPAND_FRAMES);
        }
        if (!PortalInputPatch.route(node)) {
            throw new AssertionError("input block missing");
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        node = new ClassNode();
        new ClassReader(writer.toByteArray()).accept(node, 0);
        int sent = 0;
        int tested = 0;
        for (MethodNode m : node.methods) {
            new Analyzer<>(new BasicVerifier()).analyze(node.name, m);
            for (AbstractInsnNode i : m.instructions) {
                if (i instanceof MethodInsnNode) {
                    String name = ((MethodInsnNode) i).name;
                    if (m.name.equals("PortalGunTick") && name.equals("sent")) {
                        sent++;
                    }
                    if (m.name.equals("lazuria$control")) {
                        if (name.equals("isButtonDown") || name.equals("worldTick")) {
                            throw new AssertionError("local tick in guest input");
                        }
                        if (name.equals("pressed")) {
                            tested++;
                        }
                    }
                }
            }
        }
        if (sent != 8 || tested != 8 || PortalInputPatch.pressed(1, 0) || !PortalInputPatch.pressed(1, 1)) {
            throw new AssertionError("one action per press");
        }
    }
}
