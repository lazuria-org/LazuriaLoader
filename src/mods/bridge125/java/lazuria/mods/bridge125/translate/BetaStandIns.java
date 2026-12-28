package lazuria.mods.bridge125.translate;

import java.util.HashMap;
import java.util.Map;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Where a mod's own code hands out or takes one of 1.2.5's own items and the swap cannot be made once the mods are
 * loaded ({@code api/BetaIngredients}, {@code api/BetaContent}): these methods read a Beta item instead. In a crusher or
 * a smelter the item in its place would come out again as more of itself, so those are not here: their recipes are taken
 * out. In 1.2.5 names, before the class is renamed.
 */
public final class BetaStandIns extends ClassVisitor {
    private static final String CONTENT = "lazuria/mods/bridge125/api/BetaContent";
    /** {@code <class>.<method>}, then what it reads and what it is given: {@code yr} is an item, {@code pb} a block. */
    private static final String[][] ROWS = {
        // an ender pearl: a diamond; a gold nugget: a gold ingot; a glass pane: glass
        {"forestry/factory/MachineCarpenter.initialize", "yr.bn", "n", "yr.bq", "p", "pb.bq", "M"},
        // and a bottle of water: a bucket of it, as Thaumcraft's own urn is made with
        {"thaumcraft/Config.initInfusing", "yr.bn", "n", "yr.bq", "p", "pb.bq", "M", "yr.bs", "ax"},
        // rotten flesh: a bone; steak and cooked chicken: cooked porkchop
        {"ic2/common/ItemScrapbox.init", "yr.bm", "aX", "yr.bj", "ar", "yr.bl", "ar"},
        // rotten flesh: a feather, as Beta's zombies drop
        {"thaumcraft/world/EntityBrainyZombie.a", "yr.bm", "L"},
        // mycelium: dirt
        {"forestry/apiculture/FlowerProviderMushroom.growFlower", "pb.by", "v"},
    };
    /** 1.2.5's own mobs and the Beta mob in the place of each. */
    private static final String[][] MOBS = {
        {"tl", "yo"}, {"uo", "yo"}, {"ed", "qr"}, {"of", "un"}, // golem and ocelot: wolf; villager: pig; mooshroom: cow
        {"jg", "ajg"}, {"fn", "cb"}, {"adg", "alt"}, {"aic", "aja"}, // enderman, cave spider, blaze, magma cube
    };
    private static final Map<String, Map<String, String>> SWAPS = new HashMap<>();
    /** Set by the adapter from {@code bridge125.beta-only}. */
    public static boolean on = true;

    static {
        for (String[] row : ROWS) {
            Map<String, String> swaps = new HashMap<>();
            for (int i = 1; i < row.length; i += 2) {
                swaps.put(row[i], row[i + 1]);
            }
            SWAPS.put(row[0], swaps);
        }
    }

    private String self;

    public BetaStandIns(ClassVisitor next) {
        super(Opcodes.ASM9, next);
    }

    @Override
    public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
        self = name.startsWith(Namespace125.PREFIX) ? name.substring(Namespace125.PREFIX.length()) : name;
        super.visit(version, access, name, signature, superName, interfaces);
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
        MethodVisitor next = super.visitMethod(access, name, desc, signature, exceptions);
        Map<String, String> swaps = SWAPS.get(self + "." + name);
        if (!on) {
            return next;
        } else if (swaps != null) {
            return new MethodVisitor(Opcodes.ASM9, next) {
                @Override
                public void visitFieldInsn(int opcode, String owner, String field, String type) {
                    String beta = opcode == Opcodes.GETSTATIC ? swaps.get(owner + "." + field) : null;
                    if (beta == null) {
                        super.visitFieldInsn(opcode, owner, field, type);
                    } else { // declared as an item or a block, though the one it stands for may have a class of its own
                        super.visitFieldInsn(opcode, owner, beta, "L" + owner + ";");
                    }
                }
            };
        } else if (self.startsWith("ic2/common/Crop") && (name.equals("getGain") || name.equals("getSeeds"))) {
            return crop(next);
        } else if (self.startsWith("ee/TileCollector") && name.equals("getNextFuel")) {
            return collector(next);
        }
        return self.equals("ee/EntityPhilosopherEssence") && name.equals("transmuteMob") ? mobs(next) : next;
    }

    /** What a crop gives goes through {@code BetaContent.crop}. */
    private static MethodVisitor crop(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitInsn(int opcode) {
                if (opcode == Opcodes.ARETURN) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, CONTENT, "crop", "(Laan;)Laan;", false);
                }
                super.visitInsn(opcode);
            }
        };
    }

    /**
     * An energy collector turns alchemical coal into blaze powder and that into glowstone; it makes the glowstone at once,
     * for the energy both steps took (it asks for the difference of what the two items are worth).
     */
    private static MethodVisitor collector(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            private boolean made;
            private boolean block;

            @Override
            public void visitFieldInsn(int opcode, String owner, String field, String type) {
                if (!made && opcode == Opcodes.GETSTATIC && owner.equals("yr") && field.equals("bw")) {
                    made = true;
                    block = true;
                    super.visitFieldInsn(opcode, "pb", "bd", "Lpb;");
                } else if (block && opcode == Opcodes.GETFIELD) {
                    block = false;
                    super.visitFieldInsn(opcode, "pb", "bO", "I");
                } else {
                    super.visitFieldInsn(opcode, owner, field, type);
                }
            }
        };
    }

    /** The mob a philosopher's essence makes is one of Beta's. */
    private static MethodVisitor mobs(MethodVisitor next) {
        return new MethodVisitor(Opcodes.ASM9, next) {
            @Override
            public void visitTypeInsn(int opcode, String type) {
                super.visitTypeInsn(opcode, opcode == Opcodes.INSTANCEOF ? type : beta(type));
            }

            @Override
            public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                super.visitMethodInsn(opcode, beta(owner), name, desc, itf);
            }
        };
    }

    private static String beta(String type) {
        for (String[] mob : MOBS) {
            if (mob[0].equals(type)) {
                return mob[1];
            }
        }
        return type;
    }
}
