package lazuli.loader.adapter.bridge125;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.tools.ToolProvider;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.Side;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Inputs of the bridge tests: a 1.2.5 mod class that names what Beta or the bridge lacks, and a client. */
final class Refusals {
    private Refusals() {
    }

    /**
     * {@code mod_Broken extends BaseMod}, in the 1.2.5 client's names: it reads a 1.2.5-only item
     * ({@code yr.bx}), builds a 1.2.5-only class ({@code aic}), calls a ModLoader method the bridge
     * lacks, calls the Forge API, and overrides {@code onTickInGame}.
     */
    static byte[] broken() {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "mod_Broken", null, "BaseMod", null);
        MethodVisitor version = w.visitMethod(Opcodes.ACC_PUBLIC, "getVersion", "()Ljava/lang/String;", null, null);
        version.visitCode();
        version.visitLdcInsn("1");
        version.visitInsn(Opcodes.ARETURN);
        version.visitMaxs(0, 0);
        version.visitEnd();
        MethodVisitor tick = w.visitMethod(Opcodes.ACC_PUBLIC, "onTickInGame", "(FLnet/minecraft/client/Minecraft;)Z",
                null, null);
        tick.visitCode();
        tick.visitInsn(Opcodes.ICONST_1);
        tick.visitInsn(Opcodes.IRETURN);
        tick.visitMaxs(0, 0);
        tick.visitEnd();
        MethodVisitor load = w.visitMethod(Opcodes.ACC_PUBLIC, "load", "()V", null, null);
        load.visitCode();
        load.visitFieldInsn(Opcodes.GETSTATIC, "yr", "bx", "Lyr;");
        load.visitInsn(Opcodes.POP);
        load.visitTypeInsn(Opcodes.NEW, "aic");
        load.visitInsn(Opcodes.POP);
        load.visitLdcInsn("/terrain.png");
        load.visitLdcInsn("/ruby.png");
        load.visitMethodInsn(Opcodes.INVOKESTATIC, "ModLoader", "addOverride", "(Ljava/lang/String;Ljava/lang/String;)I",
                false);
        load.visitInsn(Opcodes.POP);
        load.visitMethodInsn(Opcodes.INVOKESTATIC, "forge/MinecraftForge", "getVersionString", "()Ljava/lang/String;",
                false);
        load.visitInsn(Opcodes.POP);
        load.visitInsn(Opcodes.RETURN);
        load.visitMaxs(0, 0);
        load.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    /**
     * The fixture mod's classes: {@code mod/} compiled for Java 8 against the compile-only 1.2.5
     * shapes in {@code stubs/}, which are left out.
     */
    static TreeMap<String, byte[]> compileFixture(Path dir) throws IOException {
        Path classes = Files.createTempDirectory("lazuli-mod125");
        List<String> args = new ArrayList<>(Arrays.asList("--release", "8", "-Xlint:-options", "-proc:none", "-d", classes.toString()));
        List<String> mod = new ArrayList<>();
        for (String part : Arrays.asList("stubs", "mod")) {
            try (Stream<Path> files = Files.list(dir.resolve(part))) {
                for (Path file : files.sorted().collect(Collectors.toList())) {
                    args.add(file.toString());
                    if (part.equals("mod")) {
                        mod.add(file.getFileName().toString().replace(".java", ""));
                    }
                }
            }
        }
        if (ToolProvider.getSystemJavaCompiler().run(null, null, null, args.toArray(new String[0])) != 0) {
            throw new IOException("the 1.2.5 fixture mod does not compile");
        }
        TreeMap<String, byte[]> out = new TreeMap<>();
        for (String name : mod) {
            out.put(name + ".class", Files.readAllBytes(classes.resolve(name + ".class")));
        }
        return out;
    }

    static Environment client() {
        Path game = Paths.get("game");
        return new Environment() {
            @Override
            public String gameVersion() {
                return "b1.7.3";
            }

            @Override
            public Side side() {
                return Side.CLIENT;
            }

            @Override
            public String host() {
                return "test";
            }

            @Override
            public Path gameDir() {
                return game;
            }

            @Override
            public Path modsDir() {
                return game.resolve("mods");
            }

            @Override
            public Path configDir() {
                return game.resolve("config");
            }

            @Override
            public Path cacheDir() {
                return game.resolve(".lazuli");
            }

            @Override
            public String property(String key, String fallback) {
                return fallback;
            }
        };
    }
}
