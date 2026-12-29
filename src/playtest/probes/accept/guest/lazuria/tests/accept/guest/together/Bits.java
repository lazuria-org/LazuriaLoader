package lazuria.tests.accept.guest.together;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleManager;
import net.minecraft.client.entity.particle.Particle;
import net.minecraft.client.render.texture.TextureManager;

/** The bits a client throws of a block it digs and breaks: which picture of which files they are drawn with. */
final class Bits {
    private Bits() {
    }

    /** {@code SPRITES FILES}, each with commas, of one block dug from above and broken. */
    static String of(Minecraft mc, int x, int y, int z) {
        List<String> files = new ArrayList<>();
        TextureManager game = mc.textureManager;
        TextureManager told = new TextureManager(mc.texturePacks, mc.options) {
            @Override
            public int load(String file) {
                files.add(file);
                return game.load(file);
            }
        };
        ParticleManager manager = new ParticleManager(mc.world, told);
        mc.textureManager = told;
        try {
            manager.handleBlockMining(x, y, z, 1);
            manager.handleBlockBreaking(x, y, z, mc.world.getBlock(x, y, z), mc.world.getBlockMetadata(x, y, z));
            manager.render(mc.player, 0.5F);
        } finally {
            mc.textureManager = game;
        }
        TreeSet<String> sprites = new TreeSet<>();
        for (Object each : bits(manager)) {
            sprites.add(String.valueOf(((Particle) each).sprite));
        }
        return String.join(",", sprites) + " " + String.join(",", files);
    }

    /** The picture of each side of the block there, from below, above and then around, as a chunk asks for them. */
    static String sides(Minecraft mc, int x, int y, int z) {
        net.minecraft.block.Block block = net.minecraft.block.Block.BY_ID[mc.world.getBlock(x, y, z)];
        List<String> sides = new ArrayList<>();
        for (int side = 0; block != null && side < 6; side++) {
            sides.add(String.valueOf(block.getSprite(mc.world, x, y, z, side)));
        }
        return String.join(",", sides);
    }

    private static List<?> bits(ParticleManager manager) {
        try {
            for (Field field : ParticleManager.class.getDeclaredFields()) {
                if (field.getType() == List[].class) {
                    field.setAccessible(true);
                    return ((List<?>[]) field.get(manager))[1];
                }
            }
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
        throw new IllegalStateException("no list of particles");
    }
}
