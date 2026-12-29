package lazuria.mods.patches.zeppelin;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.Mappings;
import lazuria.api.Severity;
import lazuria.api.Side;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A guest stays on the deck of a Zeppelin's ship under way. The mod moves a ship and, with it, whoever stands on it; a
 * guest's copy does neither: the host's places for it come every third tick, and each set the ship under or through the
 * guest that stood on it, who fell. The copy now goes to each place in the three ticks between them, and takes its
 * client's own player along and round as the mod does. The others aboard have places of their own from the host.
 */
public final class GuestRidersPatch implements Adapter {
    private static final String SHIP = "Zeppelin/MasterCraftEntity";
    private static final String SELF = "lazuria/mods/patches/zeppelin/GuestRidersPatch";
    /** On a guest, each ship's place from the host: x, y, z, yaw, and the ticks left to it. */
    private static final Map<Object, double[]> GOING = Collections.synchronizedMap(new WeakHashMap<>());
    private static String x;
    private static String y;
    private static String z;
    private static String yaw;
    private static String place;
    private static String own;

    @Override
    public String id() {
        return "mod-patch.guest-riders";
    }

    @Override
    public int priority() {
        return 900;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        if (context.environment().side() != Side.CLIENT) {
            return;
        }
        Mappings names = context.mappings();
        names(names.mapField("official", "sn", "aM", "D"), names.mapField("official", "sn", "aN", "D"),
                names.mapField("official", "sn", "aO", "D"), names.mapField("official", "sn", "aS", "F"),
                names.mapMethod("official", "sn", "e", "(DDD)V"), names.mapClass("official", "dc").replace('/', '.'));
        String told = names.mapMethod("official", "sn", "a", "(DDDFFI)V");
        String tick = names.mapMethod("official", "sn", "w_", "()V");
        String before = names.mapMethod("official", "sn", "U", "()V");
        String type = names.mapClass("official", "fd");
        FieldInsnNode world = new FieldInsnNode(Opcodes.GETFIELD, SHIP, names.mapField("official", "sn", "aI", "Lfd;"),
                "L" + type + ";");
        FieldInsnNode guest = new FieldInsnNode(Opcodes.GETFIELD, type, names.mapField("official", "fd", "B", "Z"), "Z");
        FieldInsnNode entities = new FieldInsnNode(Opcodes.GETFIELD, type, names.mapField("official", "fd", "b",
                "Ljava/util/List;"), "Ljava/util/List;");
        context.transforms().register("guest-riders", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Collections.singletonList(SHIP), (name, bytes) -> {
                    byte[] out = carrying(bytes, told, tick, before, world, guest, entities);
                    context.diagnostics().log(out == null ? Severity.WARNING : Severity.INFO, name + ": " + (out == null
                            ? "a ship's tick not found; guests fall off its deck" : "a guest stays on a ship's deck"));
                    return out;
                });
    }

    /** The game's names for an entity's place and yaw, for setting its place, and for a client's own player. */
    public static void names(String x, String y, String z, String yaw, String place, String own) {
        GuestRidersPatch.x = x;
        GuestRidersPatch.y = y;
        GuestRidersPatch.z = z;
        GuestRidersPatch.yaw = yaw;
        GuestRidersPatch.place = place;
        GuestRidersPatch.own = own;
    }

    /**
     * The ship keeping the host's places, and going there, in a guest's world, once its tick has kept its last one; null
     * without that tick.
     */
    public static byte[] carrying(byte[] bytes, String told, String tick, String before, FieldInsnNode world,
            FieldInsnNode guest, FieldInsnNode entities) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        AbstractInsnNode kept = null;
        for (MethodNode method : node.methods) {
            if (method.name.equals(told) && method.desc.equals("(DDDFFI)V")) {
                return null; // it goes there itself
            }
            for (AbstractInsnNode insn : method.name.equals(tick) && method.desc.equals("()V")
                    ? method.instructions.toArray() : new AbstractInsnNode[0]) {
                if (kept == null && insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals(before)
                        && ((MethodInsnNode) insn).desc.equals("()V")) {
                    kept = insn;
                    InsnList go = new InsnList();
                    LabelNode own = new LabelNode();
                    go.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    go.add(world.clone(null));
                    go.add(guest.clone(null));
                    go.add(new JumpInsnNode(Opcodes.IFEQ, own));
                    go.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    go.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    go.add(world.clone(null));
                    go.add(entities.clone(null));
                    go.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "go", "(Ljava/lang/Object;Ljava/util/List;)V", false));
                    go.add(own);
                    method.instructions.insert(insn, go);
                    method.maxStack = Math.max(method.maxStack, 2);
                }
            }
        }
        if (kept == null) {
            return null;
        }
        MethodNode keep = new MethodNode(Opcodes.ACC_PUBLIC, told, "(DDDFFI)V", null, null);
        keep.visitVarInsn(Opcodes.ALOAD, 0);
        keep.visitVarInsn(Opcodes.DLOAD, 1);
        keep.visitVarInsn(Opcodes.DLOAD, 3);
        keep.visitVarInsn(Opcodes.DLOAD, 5);
        keep.visitVarInsn(Opcodes.FLOAD, 7);
        keep.visitVarInsn(Opcodes.ILOAD, 9);
        keep.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "told", "(Ljava/lang/Object;DDDFI)V", false);
        keep.visitInsn(Opcodes.RETURN);
        keep.visitMaxs(9, 10);
        node.methods.add(keep);
        ClassWriter writer = new ClassWriter(0); // its class files have no stack map frames
        node.accept(writer);
        return writer.toByteArray();
    }

    /** The host's place for the ship, on a guest. */
    public static void told(Object ship, double x, double y, double z, float yaw, int ticks) {
        GOING.put(ship, new double[] {x, y, z, yaw, Math.max(1, ticks)});
    }

    /** A guest's ship's tick: its blocks are with it, and it goes on its way to the host's place. */
    public static void go(Object ship, List<?> entities) {
        try {
            GuestShipPatch.gather(ship, entities);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Zeppelin's ship", error);
        }
        go(ship);
    }

    /** One tick of the ship's way to the host's place, with the client's own player when it is aboard. */
    public static void go(Object ship) {
        double[] to = GOING.get(ship);
        if (to == null) {
            return; // it is there
        }
        try {
            double[] from = {number(ship, x), number(ship, y), number(ship, z), number(ship, yaw)};
            double turn = ((to[3] - from[3]) % 360 + 540) % 360 - 180;
            double[] step = {(to[0] - from[0]) / to[4], (to[1] - from[1]) / to[4], (to[2] - from[2]) / to[4], turn / to[4]};
            if (--to[4] < 1) {
                GOING.remove(ship);
            }
            if (step[0] == 0 && step[1] == 0 && step[2] == 0 && step[3] == 0) {
                return;
            }
            for (Object rider : (List<?>) ship.getClass().getMethod("getEntitiesOnCraft").invoke(ship)) {
                if (owns(rider.getClass())) {
                    carry(rider, from, step);
                }
            }
            field(ship, yaw).setFloat(ship, (float) (from[3] + step[3]));
            put(ship, from[0] + step[0], from[1] + step[1], from[2] + step[2]); // its blocks follow it
        } catch (InvocationTargetException error) {
            throw new IllegalStateException("Zeppelin's ship", error.getCause());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Zeppelin's ship", error);
        }
    }

    /** As the mod does: round the ship by its turn, then along by its step, a hair higher so it still stands on the deck. */
    private static void carry(Object rider, double[] from, double[] step) throws ReflectiveOperationException {
        double angle = -Math.toRadians(step[3]);
        double dx = number(rider, x) - from[0];
        double dz = number(rider, z) - from[2];
        put(rider, from[0] + dx * Math.cos(angle) - dz * Math.sin(angle) + step[0], number(rider, y) + step[1] + 1.0E-6,
                from[2] + dx * Math.sin(angle) + dz * Math.cos(angle) + step[2]);
        field(rider, yaw).setFloat(rider, (float) (number(rider, yaw) - step[3]));
    }

    private static boolean owns(Class<?> type) {
        return type != null && (type.getName().equals(own) || owns(type.getSuperclass()));
    }

    private static double number(Object entity, String name) throws ReflectiveOperationException {
        return ((Number) field(entity, name).get(entity)).doubleValue();
    }

    private static Field field(Object entity, String name) throws ReflectiveOperationException {
        return entity.getClass().getField(name);
    }

    private static void put(Object entity, double x, double y, double z) throws ReflectiveOperationException {
        Method method = entity.getClass().getMethod(place, double.class, double.class, double.class);
        method.invoke(entity, x, y, z);
    }
}
