package lazuria.mods.stationapi.compat;

import lazuria.mods.stationapi.compat.screens.AchievementPages;
import lazuria.mods.stationapi.compat.textures.AtlasRenderers;
import lazuria.mods.stationapi.compat.textures.ClassicTextures;
import lazuria.mods.stationapi.compat.textures.OwnImages;
import lazuria.mods.stationapi.compat.textures.OwnSheets;
import lazuria.mods.stationapi.compat.textures.SheetQuad;
import lazuria.mods.stationapi.compat.textures.SheetSites;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** What classic mods draw under StationAPI's renderer keeps its texture. */
public final class SheetTests {
    private static final String TESSELLATOR = "net/minecraft/unmapped/C_96603444";
    private static final String MANAGER = "net/minecraft/unmapped/C_82920792";

    private SheetTests() {
    }

    /** RedPower's cover of cobblestone (index 16) lands on the atlas sprite of cobblestone. */
    public static void testAQuadOfOneSpriteMovesToItsAtlasSprite() {
        int[] quad = quad(0, 1 / 16F, 1 / 16F, 2 / 16F);
        check(SheetQuad.index(quad, 0, quad.length) == 16, "the sprite of the quad was not found");
        SheetQuad.move(quad, 0, quad.length, 16, new float[] {0.5F, 0.75F, 0.25F, 0.5F});
        check(near(quad[3], 0.5F) && near(quad[4], 0.25F), "the first corner is not the sprite's");
        check(near(quad[2 * 8 + 3], 0.75F) && near(quad[2 * 8 + 4], 0.5F), "the opposite corner is not the sprite's");
    }

    /** A quad over two sprites names none. */
    public static void testAQuadOverTwoSpritesStays() {
        int[] quad = quad(0, 0, 2 / 16F, 1 / 16F);
        check(SheetQuad.index(quad, 0, quad.length) == -1, "a quad over two sprites was given one");
    }

    /** A classic mod's vertices go through the place check; a class without any is left. */
    public static void testAClassicModsVerticesAreSeen() {
        ClassNode renderer = node("eloraam/core/RenderContext", "java/lang/Object");
        MethodNode draw = new MethodNode(Opcodes.ACC_PUBLIC, "draw", "()V", null, null);
        draw.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, TESSELLATOR, "m_75942980", "(DDDDD)V", false));
        draw.instructions.add(new InsnNode(Opcodes.RETURN));
        renderer.methods.add(draw);
        MethodInsnNode call = (MethodInsnNode) method(read(SheetSites.vertices(bytes(renderer))), "draw").instructions
                .getFirst();
        check(call.name.equals("vertex") && call.desc.equals("(Ljava/lang/Object;DDDDD)V"), "the vertex was not seen");
        check(SheetSites.vertices(bytes(node("a/B", "java/lang/Object"))) == null, "a class that draws nothing changed");
    }

    /** StationAPI's handler asks whether a mod's file is bound and then gives the game's coordinate back. */
    public static void testAStationHandlerGivesTheGamesCoordinateBack() {
        ClassNode blocks = node(SheetSites.BLOCKS, "java/lang/Object");
        MethodNode handler = new MethodNode(Opcodes.ACC_PRIVATE, "constant$stationapi_block_modAtlasWidth", "(D)D", null,
                null);
        handler.instructions.add(new InsnNode(Opcodes.DCONST_1));
        handler.instructions.add(new InsnNode(Opcodes.DRETURN));
        AnnotationNode merged = new AnnotationNode("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;");
        merged.visit("mixin", "net.modificationstation.stationapi.mixin.arsenic.client.block.BlockRenderManagerMixin");
        handler.visibleAnnotations = new java.util.ArrayList<>(java.util.Collections.singletonList(merged));
        blocks.methods.add(handler);
        MethodNode own = new MethodNode(Opcodes.ACC_PUBLIC, "own", "(D)D", null, null);
        own.instructions.add(new VarInsnNode(Opcodes.DLOAD, 1));
        own.instructions.add(new InsnNode(Opcodes.DRETURN));
        blocks.methods.add(own);
        ClassNode out = read(SheetSites.blocks(bytes(blocks)));
        check(((MethodInsnNode) method(out, handler.name).instructions.getFirst()).name.equals("sheet"),
                "the handler does not ask");
        check(method(out, "own").instructions.size() == 2, "the game's own method changed");
    }

    /** InfSprites' copy of a game method leaves its subclass; a method the mod named itself stays. */
    public static void testInfSpritesCopiesOfTheGameLeave() {
        String name = "net/mine_diver/infsprites/proxy/RenderGlobalProxy";
        ClassNode proxy = node(name, "net/minecraft/unmapped/C_85125467");
        proxy.methods.add(empty("m_12345678"));
        proxy.methods.add(empty("pages"));
        ClassNode out = read(AtlasRenderers.patch(name, bytes(proxy)));
        check(out.methods.size() == 1 && out.methods.get(0).name.equals("pages"), "the copy stayed or its own left");
        check(AtlasRenderers.patch(name, bytes(node(name, "java/lang/Object"))) == null, "a class of its own changed");
    }

    /**
     * A mod that draws an index past 256 asks InfSprites for that sheet (Portal Gun's blocks): it gets the game's
     * tessellator and image, and the coordinates it gives next name sprites of the sheet, until the next block.
     */
    public static void testInfSpritesSheetsAreTheAtlas() {
        String name = "net/mine_diver/infsprites/render/Tessellators";
        ClassNode tessellators = node(name, "java/lang/Object");
        MethodNode world = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "getWorldTessellator",
                "(I)L" + TESSELLATOR + ";", null, null);
        world.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        world.instructions.add(new InsnNode(Opcodes.ARETURN));
        tessellators.methods.add(world);
        MethodNode out = method(read(AtlasRenderers.patch(name, bytes(tessellators))), world.name);
        check(calls(out, "furtherSheet") == 1, "the sheet asked for was lost");
        check(out.instructions.getLast().getPrevious().getOpcode() == Opcodes.GETSTATIC, "not the game's tessellator");

        name = "net/mine_diver/infsprites/render/TextureManager";
        ClassNode images = node(name, "java/lang/Object");
        MethodNode terrain = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "getTerrain", "(I)I", null, null);
        terrain.instructions.add(new VarInsnNode(Opcodes.ILOAD, 0));
        terrain.instructions.add(new InsnNode(Opcodes.IRETURN));
        images.methods.add(terrain);
        out = method(read(AtlasRenderers.patch(name, bytes(images))), terrain.name);
        check(out.instructions.getFirst().getOpcode() == Opcodes.ICONST_0, "an image of InfSprites was asked for");
        check(calls(out, "furtherSheet") == 1, "the sheet asked for was lost");

        OwnSheets.furtherSheet(2);
        check(OwnSheets.further() == 2, "the sheet is not kept");
        OwnSheets.requested("/terrain.png");
        check(OwnSheets.further() == 0, "the game's own sheet asked for, and the mod's stayed");
        ClassNode blocks = node(SheetSites.BLOCKS, "java/lang/Object");
        MethodNode block = new MethodNode(Opcodes.ACC_PUBLIC, "m_99270071", "(L" + MANAGER + ";III)Z", null, null);
        block.instructions.add(new InsnNode(Opcodes.ICONST_1));
        block.instructions.add(new InsnNode(Opcodes.IRETURN));
        blocks.methods.add(block);
        check(calls(method(read(SheetSites.blocks(bytes(blocks))), block.name), "furtherSheet") == 1,
                "the next block keeps the mod's sheet");
    }

    /** Coordinates below the sheet name the sprites past 256, as a mod works them out of such an index. */
    public static void testAQuadBelowTheSheetNamesAFurtherSprite() {
        int[] quad = quad(2 / 16F, 18 / 16F, 3 / 16F, 19 / 16F);
        check(SheetQuad.index(quad, 0, quad.length) == 18 * 16 + 2, "the sprite past 256 was not found");
    }

    /** The achievements background draws its blocks from the atlas; the screen's other pieces stay. */
    public static void testTheAchievementsBackgroundDrawsFromTheAtlas() {
        ClassNode screen = node(AchievementPages.SCREEN, "java/lang/Object");
        MethodNode draw = new MethodNode(Opcodes.ACC_PUBLIC, "m_91083575", "(IIF)V", null, null);
        draw.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "ACPage", "bgGetSprite",
                "(Ljava/util/Random;II)I", false));
        draw.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, screen.name, "m_66359748", "(IIIIII)V", false));
        draw.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, screen.name, "m_66359748", "(IIIIII)V", false));
        draw.instructions.add(new InsnNode(Opcodes.RETURN));
        screen.methods.add(draw);
        MethodNode out = method(read(AchievementPages.patch(bytes(screen))), draw.name);
        check(calls(out, "backgroundTile") == 1 && calls(out, "m_66359748") == 1, "not the background's blit alone");
    }

    private static int calls(MethodNode method, String name) {
        int calls = 0;
        for (org.objectweb.asm.tree.AbstractInsnNode insn : method.instructions.toArray()) {
            calls += insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals(name) ? 1 : 0;
        }
        return calls;
    }

    /** A binder that binds an image of its own is no terrain binder. */
    public static void testABinderOfItsOwnImageKeepsIt() {
        ClassNode binder = node("forestry/LiquidFX", ClassicTextures.BINDER);
        check(!OwnImages.replacesBind(binder), "a terrain binder was taken for one with its own image");
        binder.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "m_84964034", "(L" + MANAGER + ";)V", null, null));
        check(OwnImages.replacesBind(binder), "the binder's own image was not seen");
    }

    private static int[] quad(float left, float top, float right, float bottom) {
        int[] buffer = new int[4 * 8];
        float[] u = {left, left, right, right};
        float[] v = {top, bottom, bottom, top};
        for (int i = 0; i < 4; i++) {
            buffer[i * 8 + 3] = Float.floatToRawIntBits(u[i]);
            buffer[i * 8 + 4] = Float.floatToRawIntBits(v[i]);
        }
        return buffer;
    }

    private static boolean near(int bits, float value) {
        return Math.abs(Float.intBitsToFloat(bits) - value) < 1e-5F;
    }

    private static MethodNode empty(String name) {
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, name, "()V", null, null);
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        return method;
    }

    private static ClassNode node(String name, String superName) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V1_8;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = name;
        node.superName = superName;
        return node;
    }

    private static byte[] bytes(ClassNode node) {
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_FRAMES);
        return node;
    }

    private static MethodNode method(ClassNode node, String name) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(name)) {
                return method;
            }
        }
        throw new AssertionError("no method " + name);
    }

    private static void check(boolean holds, String message) {
        if (!holds) {
            throw new AssertionError(message);
        }
    }
}
