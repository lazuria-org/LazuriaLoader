package lazuli.loader.tests;

import static lazuli.loader.tests.RunTests.check;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import lazuli.loader.adapter.host.ChatCommandScan;
import lazuli.loader.adapter.host.CommandRoutes;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Command owners: precedence, qualified names, pins, help, and the chat command scan. */
public final class CommandTests {
    private CommandTests() {
    }

    private static CommandRoutes routes(String pins) {
        Map<String, Set<String>> declared = new LinkedHashMap<>();
        declared.put("mod:spc", new TreeSet<>(Arrays.asList("tp", "give", "heal")));
        declared.put("plugin:essentials", new TreeSet<>(Arrays.asList("give", "home")));
        return new CommandRoutes(new HashSet<>(Arrays.asList("tp", "give", "time", "help")), declared,
                CommandRoutes.pins(pins), false);
    }

    public static void testModWinsOverPluginOverBuiltIn() {
        CommandRoutes r = routes("");
        check(r.route("tp a b").owner.equals("mod:spc"), "mod beats vanilla");
        check(r.route("home").owner.equals("plugin:essentials"), "plugin");
        check(r.route("give a 1").owner.equals("mod:spc"), "mod beats plugin");
        check(r.route("time set 0").owner.equals("minecraft"), "built-in");
        check(r.route("nothing").owner.equals("mod:*"), "undeclared goes to the mods when one reads chat");
        check(routes("").collisions().contains("give: minecraft, mod:spc, plugin:essentials -> mod:spc"),
                "collision listed " + r.collisions());
    }

    /** A guest expects the official server's commands: TooManyItems sends "/give <player> <id> <n>". */
    public static void testAGuestGetsThePluginThenTheBuiltInBeforeAMod() {
        CommandRoutes r = routes("");
        check(r.route("tp a b", true).builtIn(), "guest: vanilla beats the mod");
        check(r.route("give a 1", true).owner.equals("plugin:essentials"), "guest: a plugin still wins");
        check(r.route("heal", true).owner.equals("mod:spc"), "guest: a name only a mod has");
        check(r.route("tp a b").owner.equals("mod:spc"), "the host's own player keeps single player's mod");
        check(routes("tp=mod:spc").route("tp a b", true).owner.equals("mod:spc"), "a pin wins for guests too");
    }

    public static void testQualifiedNamesReachEveryOwner() {
        CommandRoutes r = routes("");
        CommandRoutes.Route route = r.route("minecraft:tp a b");
        check(route.builtIn() && route.line.equals("tp a b"), "minecraft:");
        check(r.route("essentials:give x").owner.equals("plugin:essentials"), "plugin:");
        check(r.route("SPC:heal").owner.equals("mod:spc"), "mod id, any case");
        check(r.route("spc:time").owner.equals("none"), "an owner that lacks the command");
    }

    public static void testPinsAndHelp() {
        CommandRoutes r = routes("tp=minecraft;give=plugin:essentials");
        check(r.route("tp a b").builtIn(), "pinned built-in");
        check(r.route("give a").owner.equals("plugin:essentials"), "pinned plugin");
        check(r.help("tp").startsWith("/tp is answered by minecraft") && r.help("tp").contains("/spc:tp"), r.help("tp"));
        CommandRoutes vanilla = new CommandRoutes(Collections.singleton("tp"),
                Collections.<String, Set<String>>emptyMap(), Collections.<String, String>emptyMap(), false);
        check(vanilla.route("nothing").owner.equals("none"), "no chat mod: unknown");
    }

    /** A chat method that calls a mod class whose dispatcher compares the line with words. */
    public static void testScanFollowsChatIntoModClasses() {
        ChatCommandScan scan = new ChatCommandScan();
        scan.add("dc", chatClass());
        scan.add("pkg/PlayerHelper", dispatcher());
        Map<String, Set<String>> owners = scan.owners("dc", "a", "(Ljava/lang/String;)V", name -> name.equals("dc"));
        check(owners.equals(Collections.singletonMap("mod:playerhelper", new TreeSet<>(Arrays.asList("heal", "tp")))),
                "owners " + owners);
        check(scan.overridden("dc", "a", "(Ljava/lang/String;)V", name -> name.equals("dc")), "chat is read by a mod");
    }

    private static byte[] chatClass() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "dc", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "a", "(Ljava/lang/String;)V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "pkg/PlayerHelper", "process", "(Ljava/lang/String;)V", false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        return cw.toByteArray();
    }

    private static byte[] dispatcher() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "pkg/PlayerHelper", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "process", "(Ljava/lang/String;)V",
                null, null);
        mv.visitCode();
        for (String word : new String[] {"/tp", "heal", "Not A Command"}) {
            Label next = new Label();
            mv.visitLdcInsn(word);
            mv.visitVarInsn(Opcodes.ALOAD, 0);
            mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "equalsIgnoreCase", "(Ljava/lang/String;)Z",
                    false);
            mv.visitJumpInsn(Opcodes.IFEQ, next);
            mv.visitLabel(next);
        }
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        return cw.toByteArray();
    }

    /** The loader's tick call site and mods' input checks are rewritten; other calls stay. */
    public static void testSideSplitRewritesHookSitesAndInput() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "ModLoader", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "OnTick", "(LBaseMod;LMc;)Z", null, null);
        mv.visitCode();
        mv.visitIntInsn(Opcodes.BIPUSH, 42);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "org/lwjgl/input/Keyboard", "isKeyDown", "(I)Z", false);
        mv.visitInsn(Opcodes.POP);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "BaseMod", "OnTickInGame", "(LMc;)Z", false);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        byte[] out = lazuli.loader.adapter.host.PlayerTicks.rewrite(cw.toByteArray(), true);
        String text = new String(out, java.nio.charset.StandardCharsets.ISO_8859_1);
        check(text.contains("lazuli/loader/adapter/host/PlayerTicks") && text.contains("inGame"), "hook site");
        check(text.contains("lazuli/loader/adapter/host/game/GuestInput") && text.contains("keyDown"), "input");
        check(lazuli.loader.adapter.host.PlayerTicks.rewrite(chatClass(), true) == null, "unrelated class untouched");
    }
}
