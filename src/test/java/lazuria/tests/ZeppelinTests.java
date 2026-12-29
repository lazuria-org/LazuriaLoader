package lazuria.tests;

import lazuria.mods.patches.zeppelin.ZeppelinCargoPatch;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/** Zeppelin's own faults with other mods' machines, which the loader mends. */
public final class ZeppelinTests {
    private ZeppelinTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static byte[] type(String name, String method, String desc) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, method, desc, null, null);
        m.visitCode();
        m.visitInsn(Opcodes.ICONST_1);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    /** The question goes to the loader, which asks a new one of the machine's class; a class without it is left alone. */
    public static void testAShipAsksWhetherAMachineCanBeCopied() throws Exception {
        byte[] tile = type("Zeppelin/CraftTileEntity", "isSupportedTile", "(Ljava/lang/Object;)Z");
        byte[] patched = ZeppelinCargoPatch.supports(tile, "(Ljava/lang/Object;)Z");
        Object says = new ClassLoader(ZeppelinTests.class.getClassLoader()) {
            Class<?> type() {
                return defineClass("Zeppelin.CraftTileEntity", patched, 0, patched.length);
            }
        }.type().getMethod("isSupportedTile", Object.class).invoke(null, (Object) null);
        check(says.equals(false), "no machine is none to copy: the loader answers now");
        check(ZeppelinCargoPatch.supports(type("Zeppelin/CraftTileEntity", "other", "(Ljava/lang/Object;)Z"),
                "(Ljava/lang/Object;)Z") == null, "a class without the question is left alone");
    }

    /** A ship's world finds no entities, unless Zeppelin has a search of its own. */
    public static void testAShipsWorldHasNoEntities() {
        String desc = "(Ljava/lang/Class;Leq;)Ljava/util/List;";
        byte[] grid = ZeppelinCargoPatch.empty(type("Zeppelin/BlockGrid", "size", "()I"), "a", desc);
        ClassNode node = new ClassNode();
        new ClassReader(grid).accept(node, 0);
        check(node.methods.stream().anyMatch(m -> m.name.equals("a") && m.desc.equals(desc)), "the search is there");
        check(ZeppelinCargoPatch.empty(grid, "a", desc) == null, "its own is left alone");
    }

    /** A clocker's lamp asks the loader whether the clocker stands there; a class without a lamp is left alone. */
    public static void testAClockerSwitchesWhereItStandsAlone() {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, "BlockRedstoneWirelessClocker", null, "java/lang/Object", null);
        MethodVisitor set = w.visitMethod(Opcodes.ACC_PUBLIC, "setState", "(Lfd;IIIZ)V", null, null);
        set.visitCode();
        set.visitInsn(Opcodes.RETURN);
        set.visitMaxs(0, 0);
        set.visitEnd();
        byte[] half = w.toByteArray();
        check(lazuria.mods.patches.zeppelin.ClockerPlacePatch.guarded(half, "(Lfd;IIIZ)V", "(Lfd;III)Z") == null,
                "a clocker of another make is left alone");
        MethodVisitor get = w.visitMethod(Opcodes.ACC_PUBLIC, "getState", "(Lfd;III)Z", null, null);
        get.visitCode();
        get.visitInsn(Opcodes.ICONST_1);
        get.visitInsn(Opcodes.IRETURN);
        get.visitMaxs(0, 0);
        get.visitEnd();
        ClassNode node = new ClassNode();
        new ClassReader(lazuria.mods.patches.zeppelin.ClockerPlacePatch.guarded(w.toByteArray(), "(Lfd;IIIZ)V", "(Lfd;III)Z"))
                .accept(node, 0);
        long asked = node.methods.stream().filter(m -> java.util.Arrays.stream(m.instructions.toArray())
                .anyMatch(insn -> insn instanceof org.objectweb.asm.tree.MethodInsnNode
                        && ((org.objectweb.asm.tree.MethodInsnNode) insn).name.equals("stands"))).count();
        check(asked == 2, "its switch and its look at the lamp ask first: " + asked);
    }

    /** A block of a ship asks for its grid's controller in a guest's world alone; another class is left alone. */
    public static void testAGuestsShipLooksForItsGrid() {
        org.objectweb.asm.tree.FieldInsnNode world = new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETFIELD,
                "Zeppelin/BlockGridEntity", "world", "Lfd;");
        org.objectweb.asm.tree.FieldInsnNode guest = new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETFIELD, "fd", "B", "Z");
        org.objectweb.asm.tree.FieldInsnNode entities = new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETFIELD, "fd", "b",
                "Ljava/util/List;");
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, "Zeppelin/BlockGridEntity", null, "java/lang/Object", null);
        w.visitField(Opcodes.ACC_PRIVATE, "grid", "LZeppelin/BlockGrid;", null, null).visitEnd();
        MethodVisitor get = w.visitMethod(Opcodes.ACC_PUBLIC, "getGrid", "()LZeppelin/BlockGrid;", null, null);
        get.visitCode();
        get.visitVarInsn(Opcodes.ALOAD, 0);
        get.visitFieldInsn(Opcodes.GETFIELD, "Zeppelin/BlockGridEntity", "grid", "LZeppelin/BlockGrid;");
        get.visitInsn(Opcodes.ARETURN);
        get.visitMaxs(0, 0);
        get.visitEnd();
        ClassNode node = new ClassNode();
        new ClassReader(lazuria.mods.patches.zeppelin.GuestShipPatch.joining(w.toByteArray(), world, guest, entities)).accept(node, 0);
        check(java.util.Arrays.stream(node.methods.get(0).instructions.toArray()).anyMatch(insn ->
                insn instanceof org.objectweb.asm.tree.FieldInsnNode && ((org.objectweb.asm.tree.FieldInsnNode) insn).name.equals("B")),
                "it asks whether the world is a guest's");
        check(lazuria.mods.patches.zeppelin.GuestShipPatch.joining(type("Zeppelin/BlockGrid", "size", "()I"), world, guest,
                entities) == null, "a class without a grid is left alone");
    }

    /** A key press goes to the host first; a class that takes none is left alone. */
    public static void testAGuestsKeyGoesToTheHostFirst() {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, "mod_Zeppelin", null, "java/lang/Object", null);
        MethodVisitor key = w.visitMethod(Opcodes.ACC_PUBLIC, "KeyboardEvent", "(Lqb;)V", null, null);
        key.visitCode();
        key.visitInsn(Opcodes.RETURN);
        key.visitMaxs(0, 0);
        key.visitEnd();
        ClassNode node = new ClassNode();
        new ClassReader(lazuria.mods.patches.zeppelin.GuestSteeringPatch.telling(w.toByteArray(), "(Lqb;)V")).accept(node, 0);
        check(java.util.Arrays.stream(node.methods.get(0).instructions.toArray()).anyMatch(insn ->
                insn instanceof org.objectweb.asm.tree.MethodInsnNode
                        && ((org.objectweb.asm.tree.MethodInsnNode) insn).name.equals("told")), "the host is told");
        check(lazuria.mods.patches.zeppelin.GuestSteeringPatch.telling(type("mod_Zeppelin", "Version", "()I"), "(Lqb;)V") == null,
                "a mod without keys is left alone");
    }

    /** What a rider and a ship have of the game's entity. */
    public static class Body {
        public double x;
        public double y;
        public double z;
        public float yaw;

        public void place(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    /** A ship with two aboard: the client's own player, and another. */
    public static class Ship extends Body {
        public final Own own = new Own();
        public final Body other = new Body();

        public java.util.ArrayList<Body> getEntitiesOnCraft() {
            return new java.util.ArrayList<>(java.util.Arrays.asList(own, other));
        }
    }

    /** The client's own player. */
    public static class Own extends Body {
    }

    /** A guest's ship reaches the host's place in the ticks given, its own player with it and round it, no other. */
    public static void testAGuestStaysOnAShipsDeck() {
        lazuria.mods.patches.zeppelin.GuestRidersPatch.names("x", "y", "z", "yaw", "place", Own.class.getName());
        Ship ship = new Ship();
        ship.own.place(0, 1, 2);
        lazuria.mods.patches.zeppelin.GuestRidersPatch.go(ship);
        check(ship.x == 0 && ship.own.z == 2, "a ship no host places goes by itself");
        lazuria.mods.patches.zeppelin.GuestRidersPatch.told(ship, 3, 6, 0, 90, 3);
        for (int tick = 1; tick <= 4; tick++) {
            lazuria.mods.patches.zeppelin.GuestRidersPatch.go(ship);
            check(Math.abs(ship.x - Math.min(3, tick)) < 1e-6, "a third of the way each tick, then no more: " + ship.x);
        }
        double away = Math.hypot(ship.own.x - ship.x, ship.own.z - ship.z);
        check(Math.abs(away - 2) < 1e-4 && Math.abs(ship.own.x - 5) < 1e-4 && Math.abs(ship.own.y - 7) < 1e-4,
                "its player is where it stood on the deck: " + ship.own.x + " " + ship.own.y + " " + ship.own.z);
        check(ship.own.yaw == -90 && ship.yaw == 90 && ship.other.x == 0, "turned with it; the other has the host's place");
        check(lazuria.mods.patches.zeppelin.GuestRidersPatch.carrying(type(SHIP, "size", "()I"), "told", "tick", "before", null,
                null, null) == null,
                "a ship without the tick is left alone");
    }

    /** A block of a guest's ship takes its place once its ship is there, and only then. */
    public static class Part {
        public Object grid;
        public int placed;

        public Object getGrid() {
            return grid;
        }

        public void updatePositionBasedOnParent() {
            placed++;
        }
    }

    public static void testAGuestsShipIsSolidAtRest() {
        Part part = new Part();
        for (int tick = 0; tick < 25; tick++) {
            lazuria.mods.patches.zeppelin.GuestShipPatch.findItsShip(part);
        }
        check(part.placed == 0, "no ship yet, no place");
        part.grid = part;
        for (int tick = 0; tick < 25; tick++) {
            lazuria.mods.patches.zeppelin.GuestShipPatch.findItsShip(part);
        }
        check(part.placed == 1, "its place is by its ship's, given once: " + part.placed);
        check(lazuria.mods.patches.zeppelin.GuestShipPatch.hasItsShip(part)
                && !lazuria.mods.patches.zeppelin.GuestShipPatch.hasItsShip(new Part()), "from then on the host's is not taken");
    }

    private static final String SHIP = "Zeppelin/MasterCraftEntity";
}
