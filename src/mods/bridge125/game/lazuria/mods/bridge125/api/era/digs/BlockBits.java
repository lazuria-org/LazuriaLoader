package lazuria.mods.bridge125.api.era.digs;

import java.lang.reflect.Field;
import lazuria.mods.bridge125.api.era.Textures;
import net.minecraft.block.Block;
import net.minecraft.client.entity.particle.BlockParticle;
import net.minecraft.client.entity.particle.Particle;
import net.minecraft.client.render.vertex.Tesselator;

/**
 * The bits of a block that fly as it is dug, broken, run over or fallen on, from the block's own texture file, as Forge
 * 1.2.5 draws them ({@code ParticleSites}). Beta draws all of them from its terrain: a Thaumcraft log threw bits of
 * whatever Beta has at that place of its own sheet. Bits of one file after another share a batch.
 */
public final class BlockBits {
    /** The file of the batch being drawn. */
    private static String drawn = Textures.TERRAIN;
    private static final Field OF = of();

    private BlockBits() {
    }

    /** One particle of the terrain's layer; the batch is that of its file from here on. */
    public static void draw(Particle particle, Tesselator tesselator, float partialTick, float yawX, float pitch, float yawZ,
            float x, float z) {
        String file = file(particle);
        if (!file.equals(drawn)) {
            tesselator.end();
            Textures.bind(file);
            tesselator.begin();
            drawn = file;
        }
        particle.render(tesselator, partialTick, yawX, pitch, yawZ, x, z);
    }

    /** The layer is drawn: the next begins with the picture the game binds for it. */
    public static void end(Tesselator tesselator) {
        tesselator.end();
        drawn = Textures.TERRAIN;
    }

    /** The file a particle's picture is in: a block's own for a bit of one; the terrain for any other of its layer. */
    public static String file(Particle particle) {
        if (particle.getAtlasType() != 1) {
            return drawn; // the layers of particles.png and items.png are bound as the game has it
        }
        if (!(particle instanceof BlockParticle)) {
            return Textures.TERRAIN;
        }
        try {
            Block block = (Block) OF.get(particle);
            return block == null ? Textures.TERRAIN : Textures.block(block);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    /** The block the game's particle keeps to itself. */
    private static Field of() {
        for (Field field : BlockParticle.class.getDeclaredFields()) {
            if (field.getType() == Block.class) {
                field.setAccessible(true);
                return field;
            }
        }
        throw new IllegalStateException("1.2.5 bridge: a block's particle keeps no block");
    }
}
