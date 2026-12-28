package lazuria.mods.bridge125.translate;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import lazuria.mods.bridge125.sites.ForgeSites;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * Mod methods overriding a 1.2.5 game method Beta lacks, which Beta's code would never call. Each is
 * either adapted here, so Beta calls it, or left out because 1.2.5's game only calls it for what
 * Beta has no form of; any other is refused by the reference check.
 *
 * <ul>
 *   <li>A 1.2.5 method whose Beta form takes fewer arguments ({@link #ADAPTED}): the mod class gets
 *       the Beta method, which calls the mod's with the missing arguments: for
 *       {@code GuiContainer.drawGuiContainerBackgroundLayer(partial, mouseX, mouseY)} the mouse
 *       position Beta's menu screen had when it began drawing ({@code api/era/Screens}), for
 *       {@code Block.idDropped(metadata, random, fortune)} a fortune of 0 (Beta has no fortune), for
 *       {@code ModelBase.render(entity, ...)} the entity being drawn ({@code api/era/EntityModels}).
 *   <li>{@code RenderLiving.shouldRenderPass} and {@code inheritRenderPass}, whose Beta form answers whether to draw
 *       the pass: the mod's pass number is above 0.
 *   <li>{@code TileEntity.receiveClientEvent(a, b)}: Beta's block with a block entity hands a block
 *       event to it ({@link ForgeSites}).
 *   <li>{@code Entity.attackEntityFrom(source, amount)}: Beta's damage by an attacker calls it with the
 *       attacker's 1.2.5 source ({@link DamageOverrides}).
 * </ul>
 */
public final class OverrideAdapters {
    private static final String U = "net/minecraft/unmapped/";

    /**
     * {1.2.5 class, 1.2.5 method, Beta class (intermediary), Beta method (intermediary), Beta
     * descriptor (intermediary), what fills the arguments Beta lacks}.
     */
    private static final String[][] ADAPTED = {
        {"gb", "a(FII)V", U + "C_87711245", "m_98661498", "(F)V", "mouse"},
        {"pb", "a(ILjava/util/Random;I)I", U + "C_81592558", "m_78174230", "(ILjava/util/Random;)I", "zero"},
        {"pb", "a(Lxd;IIIIFI)V", U + "C_81592558", "m_86108397", "(L" + U + "C_64041439;IIIIF)V", "zero"},
        {"yr", "b(II)I", U + "C_98888256", "m_73217034", "(I)I", "pass"},
        {"pb", "a(ILjava/util/Random;)I", U + "C_81592558", "m_23574716", "(Ljava/util/Random;)I", "zeroFirst"},
        {"ho", "a(Lnn;FFFFFF)V", U + "C_36076665", "m_61514729", "(FFFFFF)V", "entityFirst"},
        {"acq", "a(ZI)V", U + "C_74425583", "m_88345579", "()V", "hitNoLooting"},
        {"fe", "b(Lacq;IF)I", U + "C_71252617", "m_06181004", "(L" + U + "C_74425583;IF)Z", "positive"},
        {"fe", "a(Lacq;IF)I", U + "C_71252617", "m_92745084", "(L" + U + "C_74425583;IF)Z", "positive"}};

    /** Forge hooks of a block's drops: a class declaring one gets Beta's {@code dropItems}, which asks them. */
    private static final String[] DROP_HOOKS = {"getBlockDropped(Lxd;IIIII)Ljava/util/ArrayList;",
        "quantityDropped(IILjava/util/Random;)I"};

    /**
     * 1.2.5 methods (declaring class, name, descriptor) whose override Beta never needs: 1.2.5 calls
     * them only for what Beta lacks: an inventory's item on closing (1.2.5 asks its own crafting
     * grids only), an item's rarity colour, enchantment glint and whether its tag
     * goes to multiplayer clients, a block's colour (1.2.5 draws only a lily pad with it), a block's silk
     * touch drop (Beta has no enchanting), and the
     * length and animation of a timed item use (Beta uses an item at once: {@code api/era/Players}),
     * and a slot's crafted count and crafting callback, which 1.2.5 calls from its own result slots
     * and from {@code onSlotChange} only (a mod that calls that is refused for it), and whether a world view is
     * empty, which 1.2.5's chunk renderer asks of its own chunk caches only, and an entity's light map coordinates
     * ({@code getBrightnessForRender}): Beta has no light map; and an animal's child, as Beta's animals do not breed.
     */
    private static final Set<String> UNUSED = new HashSet<>(Arrays.asList("io.b(I)Laan;", "yr.f(Laan;)Lfo;",
            "yr.e(Laan;)Z", "yr.k()Z", "pb.i()I", "yr.b(Laan;)I", "yr.c(Laan;)Laaq;", "yu.c(Laan;)V",
            "yu.a(Laan;I)V", "pb.b(I)Laan;", "ali.a()Z", "nn.b(F)I",
            "bc.a(Lbc;)Lbc;"));

    /**
     * 1.2.5 methods whose override the bridge's helper calls by name: {@code IInventory.openChest},
     * {@code closeChest}, an item's display name and tooltip lines, which Beta's menu screens ask
     * ({@code api/era/Tooltips}), whether an item draws in passes and each pass's sprite
     * ({@code api/era/Layers}), the end of a timed item use ({@code api/era/Players}) and whether a
     * mob may walk through a block, which Beta's path finder asks, and a mob's most health, which a
     * built mod mob starts with and Beta's {@code heal} stops at ({@code api/era/Mobs}), and a menu's
     * {@code mergeItemStack}, which 1.2.5 calls from its menus' own shift-clicks only ({@code api/era/Menus}),
     * and a mod's own world view's biome, light, height and air, which a 1.2.5 class asks through the bridge's
     * helpers ({@code api/era/Worlds}, {@code Lights}, {@code Blocks}), and a fence's {@code canConnectFenceTo},
     * which Beta's fence drawing asks ({@code api/era/Blocks.fenceNeighbor}), and a mob's AI members, which Beta's
     * mob tick and the translated AI ask ({@code api/era/MobAi}, {@code MobTargets}), and an item's enchantability
     * and whether it is a tool ({@code api/era/Enchants}), a dimension's {@code isSurfaceWorld} ({@code api/era/Skies}),
     * the release of a timed use ({@code api/era/Players}), a menu's button click ({@code api/era/Menus}) and a mob's
     * armor, which a mod mob declaring it is given Beta's {@code applyDamage} to ask ({@code api/era/Mobs.armored}), and
     * a mob's creature type, which 1.2.5's smite and bane of arthropods ask ({@code api/era/Mobs.mobType}), and whether
     * a used ingredient's container leaves the crafting grid, which Beta's crafting asks ({@code api/era/Menus.leavesGrid}),
     * and an entity's parts and equality, a mob's death and attack, an entity's step sound and a mob renderer's
     * {@code renderModel}, which Beta's chunk, mob tick, move and mob renderer ask ({@code api/era/Mounts}), and a
     * menu's {@code retrySlotClick} and its screen's {@code handleMouseClick}, which Beta's menus ask
     * ({@code api/era/Menus}), and a hostile mob's answer whether the light suits it, which Beta's spawn test asks
     * ({@code api/era/Mobs.spawnLight}).
     */
    private static final Set<String> CALLED = new HashSet<>(Arrays.asList("io.e()V", "io.f()V",
            "yr.d(Laan;)Ljava/lang/String;", "yr.a(Laan;Ljava/util/List;)V", "yr.c()Z", "yr.a(II)I",
            "yr.b(Laan;Lxd;Lyw;)Laan;", "pb.b(Lali;III)Z", "acq.d()I", "dd.a(Laan;IIZ)Z", "ali.a(II)Labn;",
            "ali.b(IIII)I", "ali.b()I", "ali.i(III)Z", "ajw.i()Ljava/lang/String;", "abg.g(Lali;III)Z",
            "acq.b_()Z", "acq.s_()V", "acq.g()V", "acq.v()V", "acq.a(Lacq;)V", "yr.b()I", "yr.j(Laan;)Z", "alb.e()Z",
            "yr.a(Laan;Lxd;Lyw;I)V", "dd.a(Lyw;I)Z", "acq.au()I", "acq.s()Lbk;", "yr.i(Laan;)Z",
            "nn.Z()[Lnn;", "nn.a(Lnn;)Z", "acq.w_()V", "acq.c(Lnn;)Z", "nn.a(IIII)V", "fe.a(Lacq;FFFFFF)V",
            "dd.b(IIZLyw;)V", "gb.a(Lyu;IIZ)V", "yy.aa()Z"));

    private OverrideAdapters() {
    }

    /**
     * Whether Beta reaches a mod class's override of this 1.2.5 method, or does not need to. A mod's own player (a
     * fake player that runs its machines, Tube Stuff's) is never a player of the world: what 1.2.5's world alone
     * asks of a player (experience, hunger, a timed use, enchanting) is never asked of it on Beta, nor of any player.
     */
    static boolean covered(Era125Names names, String type, String name, String desc) {
        String member = name + desc;
        return adapter(names, type, member) != null || DamageOverrides.covers(names, type, member)
                || names.inArchive(type) && Era125Members.descends(names, type, "yw", 0)
                || member.equals("b(II)V") && Era125Members.descends(names, type, Era125Members.TILE_ENTITY, 0)
                || unused(names, type, member, 0);
    }

    private static String[] adapter(Era125Names names, String type, String member) {
        for (String[] row : ADAPTED) {
            if (row[1].equals(member) && Era125Members.descends(names, type, row[0], 0)) {
                return row;
            }
        }
        return null;
    }

    /** Whether a parent declares the member as one Beta does not need or a bridge helper calls by name. */
    private static boolean unused(Era125Names names, String type, String member, int depth) {
        if (UNUSED.contains(type + "." + member) || CALLED.contains(type + "." + member)) {
            return true;
        }
        for (String parent : depth > 64 ? java.util.Collections.<String>emptyList() : names.parents(type)) {
            if (unused(names, parent, member, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Wraps the remapped class's writer: for each adapted 1.2.5 method the class declares, the Beta
     * method that calls it. {@code bytes} is the class in 1.2.5 names.
     */
    static ClassVisitor wrap(Era125Names names, byte[] bytes, ClassVisitor next) {
        String self = new ClassReader(bytes).getClassName();
        ClassVisitor out = SubtypeOverrides.wrap(names, bytes, DamageOverrides.wrap(names, bytes,
                BlockEntityOverrides.wrap(names, bytes, next)));
        if (Era125Members.descends(names, self, Era125Members.MOB, 0) && RuntimeMembers.declares(bytes, "au", "()I", true)) {
            String parent = names.runtimeClass(new ClassReader(bytes).getSuperName());
            out = MobArmor.wrap(parent, names.runtime(new Era125Names.Member(U + "C_74425583", "m_38176589", "(I)V"),
                    true), names.runtimeClass(Era125Members.MOB), out);
        }
        for (String[] row : ADAPTED) {
            int paren = row[1].indexOf('(');
            String name = row[1].substring(0, paren);
            String desc = row[1].substring(paren);
            if (Era125Members.descends(names, self, row[0], 0) && RuntimeMembers.declares(bytes, name, desc, true)) {
                out = adapt(names.runtimeClass(self), names.runtime(names.resolve(self, name, desc, true), true),
                        names.runtime(new Era125Names.Member(row[2], row[3], row[4]), true), row[5], out);
            }
        }
        if (Era125Members.descends(names, self, "pb", 0) && !RuntimeMembers.declares(bytes, "a", "(Lxd;IIIIFI)V", true)) {
            for (String hook : DROP_HOOKS) {
                int paren = hook.indexOf('(');
                if (RuntimeMembers.declares(bytes, hook.substring(0, paren), hook.substring(paren), true)) {
                    String[] beta = names.runtime(new Era125Names.Member(U + "C_81592558", "m_86108397",
                            "(L" + U + "C_64041439;IIIIF)V"), true);
                    return drops(beta, out);
                }
            }
        }
        return out;
    }

    /**
     * Adds Beta's {@code dropItems(world, x, y, z, metadata, chance)} calling
     * {@code Drops.dropAll(this, ...)}, which drops the stacks of the class's Forge hooks.
     */
    private static ClassVisitor drops(String[] beta, ClassVisitor next) {
        return new ClassVisitor(Opcodes.ASM9, next) {
            private boolean declared;

            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] ex) {
                declared |= name.equals(beta[1]) && desc.equals(beta[2]);
                return super.visitMethod(access, name, desc, signature, ex);
            }

            @Override
            public void visitEnd() {
                if (!declared) {
                    MethodVisitor m = super.visitMethod(Opcodes.ACC_PUBLIC, beta[1], beta[2], null, null);
                    m.visitCode();
                    m.visitVarInsn(Opcodes.ALOAD, 0);
                    m.visitVarInsn(Opcodes.ALOAD, 1);
                    for (int local = 2; local <= 5; local++) {
                        m.visitVarInsn(Opcodes.ILOAD, local);
                    }
                    m.visitVarInsn(Opcodes.FLOAD, 6);
                    m.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Drops", "dropAll",
                            "(L" + beta[0] + ";" + beta[2].substring(1), false);
                    m.visitInsn(Opcodes.RETURN);
                    m.visitMaxs(7, 7);
                    m.visitEnd();
                }
                super.visitEnd();
            }
        };
    }

    /** Adds Beta's method {@code beta} calling the mod's {@code target} with its own arguments and the filled ones. */
    private static ClassVisitor adapt(String self, String[] target, String[] beta, String fill, ClassVisitor next) {
        return new ClassVisitor(Opcodes.ASM9, next) {
            private boolean declared;

            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] ex) {
                declared |= name.equals(beta[1]) && desc.equals(beta[2]);
                return super.visitMethod(access, name, desc, signature, ex);
            }

            @Override
            public void visitEnd() {
                if (declared) { // the class has a method of that name already: Beta calls that one
                    super.visitEnd();
                    return;
                }
                MethodVisitor m = super.visitMethod(Opcodes.ACC_PUBLIC, beta[1], beta[2], null, null);
                m.visitCode();
                m.visitVarInsn(Opcodes.ALOAD, 0);
                if (fill.equals("zeroFirst")) {
                    m.visitInsn(Opcodes.ICONST_0);
                } else if (fill.equals("entityFirst")) {
                    m.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "EntityModels", "entity",
                            "()" + Type.getArgumentTypes(target[2])[0].getDescriptor(), false);
                }
                int local = 1;
                for (Type arg : Type.getArgumentTypes(beta[2])) {
                    m.visitVarInsn(arg.getOpcode(Opcodes.ILOAD), local);
                    local += arg.getSize();
                }
                if (fill.equals("mouse")) {
                    m.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Screens", "mouseX", "()I", false);
                    m.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Screens", "mouseY", "()I", false);
                } else if (fill.equals("pass")) {
                    m.visitMethodInsn(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "Layers", "pass", "()I", false);
                } else if (fill.equals("zero")) {
                    m.visitInsn(Opcodes.ICONST_0);
                } else if (fill.equals("hitNoLooting")) { // Beta's dead mob drops as one a player hit, with no looting
                    m.visitInsn(Opcodes.ICONST_1);
                    m.visitInsn(Opcodes.ICONST_0);
                }
                m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, self, target[1], target[2], false);
                if (fill.equals("positive")) { // a 1.2.5 render pass number: Beta draws the pass when it is above 0
                    m.visitInsn(Opcodes.INEG);
                    m.visitIntInsn(Opcodes.BIPUSH, 31);
                    m.visitInsn(Opcodes.IUSHR);
                }
                m.visitInsn(Type.getReturnType(beta[2]).getOpcode(Opcodes.IRETURN));
                m.visitMaxs(local + 2, local);
                m.visitEnd();
                super.visitEnd();
            }
        };
    }
}
