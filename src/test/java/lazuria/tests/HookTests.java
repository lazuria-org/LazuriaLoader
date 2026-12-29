package lazuria.tests;

import static lazuria.tests.RunTests.check;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import lazuria.core.archive.Jars;
import lazuria.core.hooks.SiteInfo;
import lazuria.core.hooks.SiteSet;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/** Every generated b1.7.3 site patches the official classes (in intermediary names) and verifies. */
public final class HookTests {
    private HookTests() {
    }

    private static SiteSet sites() throws Exception {
        return (SiteSet) Class.forName("lazuria.hooks.b173.SitePatches").newInstance();
    }

    public static void testEverySitePatchesAndVerifiesOnItsSides() throws Exception {
        Map<String, byte[]> server = Jars.read(Paths.get(RunTests.inputs[0]));
        Map<String, byte[]> client = Jars.read(Paths.get(RunTests.inputs[1]));
        SiteSet sites = sites();
        check(sites.game().equals("b1.7.3"), "game");
        for (SiteInfo site : sites.sites()) {
            if (!site.side.equals("client")) {
                patchAndVerify(sites, site, server);
            }
            if (!site.side.equals("server")) {
                patchAndVerify(sites, site, client);
            }
        }
    }

    private static void patchAndVerify(SiteSet sites, SiteInfo site, Map<String, byte[]> jar) throws Exception {
        byte[] bytes = jar.get(site.owner + ".class");
        check(bytes != null, site.id + ": no class " + site.owner);
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        sites.apply(site.id, node);
        int calls = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() == Opcodes.INVOKESTATIC
                        && ((MethodInsnNode) insn).owner.equals("lazuria/hooks/b173/Sites")) {
                    calls++;
                }
            }
            try {
                new Analyzer<BasicValue>(new BasicVerifier()).analyze(node.name, method);
            } catch (AnalyzerException error) {
                throw new AssertionError(site.id + ": " + method.name + method.desc + " does not verify: " + error);
            }
        }
        check(calls > 0, site.id + ": no dispatcher call in " + site.owner);
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        check(writer.toByteArray().length > 0, site.id + ": write");
    }

    /** A {@code cancel} site returns from its void method when the dispatcher says so, before the body. */
    public static void testCancelSiteReturnsBeforeTheBody() throws Exception {
        Map<String, byte[]> client = Jars.read(Paths.get(RunTests.inputs[1]));
        SiteSet sites = sites();
        for (SiteInfo site : sites.sites()) {
            if (!site.id.equals("client.screen-open")) {
                continue;
            }
            ClassNode node = new ClassNode();
            new ClassReader(client.get(site.owner + ".class")).accept(node, 0);
            sites.apply(site.id, node);
            for (MethodNode method : node.methods) {
                AbstractInsnNode call = method.instructions.getFirst();
                while (call != null && !(call instanceof MethodInsnNode
                        && ((MethodInsnNode) call).name.equals("client_screen_open"))) {
                    call = call.getNext();
                }
                if (call != null) {
                    check(call.getNext().getOpcode() == Opcodes.IFEQ, "cancel tests the dispatcher's answer");
                    check(call.getNext().getNext().getOpcode() == Opcodes.RETURN, "cancel returns at once");
                    return;
                }
            }
        }
        throw new AssertionError("no client.screen-open site");
    }

    /**
     * The dedicated host's world draw is a wrapped call: the frame draws the world only when the
     * dispatcher did not handle it (a dedicated host handles it by drawing nothing).
     */
    public static void testTheWorldDrawIsWrapped() throws Exception {
        Map<String, byte[]> client = Jars.read(Paths.get(RunTests.inputs[1]));
        SiteSet sites = sites();
        for (SiteInfo site : sites.sites()) {
            if (!site.id.equals("client.world-render")) {
                continue;
            }
            ClassNode node = new ClassNode();
            new ClassReader(client.get(site.owner + ".class")).accept(node, 0);
            sites.apply(site.id, node);
            for (MethodNode method : node.methods) {
                for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("client_world_render")) {
                        check(insn.getNext().getOpcode() == Opcodes.IFNE, "the draw is skipped when handled");
                        AbstractInsnNode draw = insn.getNext();
                        while (draw != null && draw.getOpcode() != Opcodes.INVOKEVIRTUAL) {
                            draw = draw.getNext();
                        }
                        check(draw != null && ((MethodInsnNode) draw).desc.equals("(FJ)V"), "the draw stays for a client");
                        return;
                    }
                }
            }
        }
        throw new AssertionError("no client.world-render site");
    }

    public static void testLazuriaTableHasARowPerSiteAndSide() throws Exception {
        List<String> rows = Files.readAllLines(Paths.get(RunTests.inputs[2]), StandardCharsets.UTF_8);
        check(rows.get(0).equals("lazuria-hook-sites 0 b1.7.3"), "header " + rows.get(0));
        int expected = 0;
        for (SiteInfo site : sites().sites()) {
            expected += site.side.equals("both") ? 2 : 1;
        }
        int found = 0;
        for (String row : rows.subList(1, rows.size())) {
            String[] cells = row.split("\t");
            if (cells[0].equals("site")) {
                check(cells.length == 12, "site row has 12 cells: " + row);
                found++;
            }
        }
        check(found == expected, "site rows " + found + " != " + expected);
    }

    /** A mod's mixin took the call a site wraps: the error says which mod's, so an owner knows what met. */
    public static void testAMissingPointNamesTheModThatTookIt() {
        org.objectweb.asm.tree.MethodNode m = new org.objectweb.asm.tree.MethodNode(1, "tick", "()V", null, null);
        m.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, "Connection", "redirect$bkn000$station-networking-v0$take",
                "(LPacket;LHandler;)V", false);
        m.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, "Connection", "access$000", "()V", false);
        m.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        try {
            lazuria.core.hooks.Patching.points(m, "wrap-invoke", "Packet", "handle", "(LHandler;)V", -1, -1, "a.site");
            throw new AssertionError("a point that is not there");
        } catch (lazuria.api.LoaderException missing) {
            if (!missing.getMessage().endsWith("; changed there by station-networking-v0")) {
                throw new AssertionError(missing.getMessage());
            }
        }
    }
}
