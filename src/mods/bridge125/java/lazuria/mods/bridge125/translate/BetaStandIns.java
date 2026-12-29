package lazuria.mods.bridge125.translate;

import java.util.HashMap;
import java.util.Map;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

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
        {"thaumcraft/Config.initInfusing", "yr.bn", "n", "yr.bq", "p", "pb.bq", "M", "yr.bs", "ax:Lyr;"},
        // rotten flesh: a bone; steak and cooked chicken: cooked porkchop
        {"ic2/common/ItemScrapbox.init", "yr.bm", "aX", "yr.bj", "ar", "yr.bl", "ar"},
        // rotten flesh: a feather, as Beta's zombies drop
        {"thaumcraft/world/EntityBrainyZombie.a", "yr.bm", "L"},
        // mycelium: dirt
        {"forestry/apiculture/FlowerProviderMushroom.growFlower", "pb.by", "v:Lpb;"},
    };
    /** 1.2.5's own mobs and the Beta mob in the place of each. */
    private static final String[][] MOBS = {
        {"tl", "yo"}, {"uo", "yo"}, {"ed", "qr"}, {"of", "un"}, // golem and ocelot: wolf; villager: pig; mooshroom: cow
        {"jg", "ajg"}, {"fn", "cb"}, {"adg", "alt"}, {"aic", "aja"}, // enderman, cave spider, blaze, magma cube
    };
    /** Of those methods, the ones that build recipes: only what a recipe asks for is given another. */
    private static final java.util.Set<String> RECIPES = new java.util.HashSet<>(java.util.Arrays.asList(
            "forestry/factory/MachineCarpenter.initialize", "thaumcraft/Config.initInfusing"));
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
            boolean recipes = RECIPES.contains(self + "." + name);
            return new MethodNode(Opcodes.ASM9, access, name, desc, signature, exceptions) {
                @Override
                public void visitEnd() {
                    for (AbstractInsnNode insn : instructions.toArray()) {
                        FieldInsnNode read = insn.getOpcode() == Opcodes.GETSTATIC ? (FieldInsnNode) insn : null;
                        String beta = read == null ? null : swaps.get(read.owner + "." + read.name);
                        if (beta != null && (!recipes || ingredient(insn))) {
                            int typed = beta.indexOf(':'); // the potion has a class of its own, the bucket none
                            String was = read.desc;
                            read.name = typed < 0 ? beta : beta.substring(0, typed);
                            read.desc = typed < 0 ? read.desc : beta.substring(typed + 1);
                            if (insn.getNext() instanceof FieldInsnNode) { // its number, asked of the class it had
                                FieldInsnNode asked = (FieldInsnNode) insn.getNext();
                                asked.owner = was.equals("L" + asked.owner + ";") ? read.desc.substring(1, read.desc.length() - 1) : asked.owner;
                            }
                        }
                    }
                    accept(next);
                }
            };
        } else if (self.startsWith("ic2/common/Crop") && (name.equals("getGain") || name.equals("getSeeds"))) {
            return crop(next);
        } else if (self.startsWith("ee/TileCollector") && name.equals("getNextFuel")) {
            return collector(next);
        }
        return self.equals("ee/EntityPhilosopherEssence") && name.equals("transmuteMob") ? mobs(next) : next;
    }

    /**
     * Whether what is read goes into a list, as a recipe's ingredients do. What a recipe makes is handed over by itself:
     * nothing stands for it, or a mod's way to one of 1.2.5's things would be a way to Beta's (Forestry's carpenter made a
     * diamond of what bees give, for an ender pearl). Such a recipe names 1.2.5's own and goes ({@code BetaContent}).
     */
    private static boolean ingredient(AbstractInsnNode read) {
        for (AbstractInsnNode insn = read.getNext(); insn != null; insn = insn.getNext()) {
            boolean built = insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("<init>");
            if (insn.getOpcode() == Opcodes.AASTORE) {
                return true;
            } else if (insn.getOpcode() == Opcodes.ANEWARRAY || insn instanceof MethodInsnNode && !built) {
                return false;
            }
        }
        return false;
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
