package lazuli.loader.adapter.bridge125.api.era;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.render.model.Model;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.client.render.model.Polygon;
import net.minecraft.client.render.model.Vertex;
import net.minecraft.client.render.platform.MemoryTracker;
import net.minecraft.client.render.vertex.Tesselator;
import org.lwjgl.opengl.GL11;

/**
 * A 1.2.5 model part on Beta: what a 1.2.5 mod or translated 1.2.5 class builds with
 * {@code new ModelRenderer(...)}. Beta's part holds one box drawn from a 64x32 texture; 1.2.5's holds
 * any number of boxes, a texture of any size and child parts drawn with it. Each box takes the faces
 * Beta's own box has, through Beta's {@code Polygon}, with its texture coordinates scaled to the
 * part's texture size; rotation point, angles, mirroring and visibility are Beta's fields.
 */
public class ModelPiece extends ModelPart {
    private final List<Polygon[]> boxes = new ArrayList<>();
    private List<ModelPart> children;
    private int textureWidth = 64;
    private int textureHeight = 32;
    private int u;
    private int v;
    private int list = -1;

    public ModelPiece(int u, int v) {
        super(u, v);
        this.u = u;
        this.v = v;
    }

    /**
     * 1.2.5's {@code new ModelRenderer(model)}: the part takes the model's 1.2.5 texture size
     * ({@code EntityModels}); Beta's model keeps no part list.
     */
    public ModelPiece(Model model) {
        this(model, 0, 0);
    }

    public ModelPiece(Model model, int u, int v) {
        this(u, v);
        textureWidth = EntityModels.textureWidth(model);
        textureHeight = EntityModels.textureHeight(model);
    }

    /** The name only names 1.2.5's named boxes, whose texture offsets Beta's model does not keep. */
    public ModelPiece(Model model, String name) {
        this(model, 0, 0);
    }

    public ModelPiece setTextureSize(int width, int height) {
        textureWidth = width;
        textureHeight = height;
        return this;
    }

    public ModelPiece setTextureOffset(int u, int v) {
        this.u = u;
        this.v = v;
        return this;
    }

    public void addChild(ModelPart child) {
        if (children == null) {
            children = new ArrayList<>();
        }
        children.add(child);
    }

    /** Adds a box (Beta's part replaces its one box). */
    @Override
    public void addBox(float x, float y, float z, int w, int h, int d) {
        addBox(x, y, z, w, h, d, 0.0F);
    }

    @Override
    public void addBox(float x, float y, float z, int w, int h, int d, float grow) {
        float x2 = x + w + grow;
        float y2 = y + h + grow;
        float z2 = z + d + grow;
        float x1 = x - grow;
        if (flipped) {
            float swap = x2;
            x2 = x1;
            x1 = swap;
        }
        float y1 = y - grow;
        float z1 = z - grow;
        Vertex a = new Vertex(x1, y1, z1, 0, 0);
        Vertex b = new Vertex(x2, y1, z1, 0, 0);
        Vertex c = new Vertex(x2, y2, z1, 0, 0);
        Vertex e = new Vertex(x1, y2, z1, 0, 0);
        Vertex f = new Vertex(x1, y1, z2, 0, 0);
        Vertex g = new Vertex(x2, y1, z2, 0, 0);
        Vertex k = new Vertex(x2, y2, z2, 0, 0);
        Vertex m = new Vertex(x1, y2, z2, 0, 0);
        Polygon[] faces = {
            new Polygon(new Vertex[] {g, b, c, k}, u + d + w, v + d, u + d + w + d, v + d + h),
            new Polygon(new Vertex[] {a, f, m, e}, u, v + d, u + d, v + d + h),
            new Polygon(new Vertex[] {g, f, a, b}, u + d, v, u + d + w, v + d),
            new Polygon(new Vertex[] {c, e, m, k}, u + d + w, v, u + d + w + w, v + d),
            new Polygon(new Vertex[] {b, a, e, c}, u + d, v + d, u + d + w, v + d + h),
            new Polygon(new Vertex[] {f, g, k, m}, u + d + w + d, v + d, u + d + w + d + w, v + d + h)};
        for (Polygon face : faces) {
            for (Vertex corner : face.vertices) {
                corner.u = corner.u * 64.0F / textureWidth;
                corner.v = corner.v * 32.0F / textureHeight;
            }
            if (flipped) {
                face.flip();
            }
        }
        boxes.add(faces);
        list = -1;
    }

    @Override
    public void render(float scale) {
        if (invisible || !visible) {
            return;
        }
        boolean turned = rotationX != 0.0F || rotationY != 0.0F || rotationZ != 0.0F;
        boolean moved = x != 0.0F || y != 0.0F || z != 0.0F;
        if (turned) {
            GL11.glPushMatrix();
            turn(scale, false);
        } else if (moved) {
            GL11.glTranslatef(x * scale, y * scale, z * scale);
        }
        draw(scale);
        for (ModelPart child : children == null ? new ArrayList<ModelPart>() : children) {
            child.render(scale);
        }
        if (turned) {
            GL11.glPopMatrix();
        } else if (moved) {
            GL11.glTranslatef(-x * scale, -y * scale, -z * scale);
        }
    }

    @Override
    public void renderForceTransform(float scale) {
        if (invisible || !visible) {
            return;
        }
        GL11.glPushMatrix();
        turn(scale, true);
        draw(scale);
        GL11.glPopMatrix();
    }

    @Override
    public void transform(float scale) {
        if (invisible || !visible) {
            return;
        }
        if (rotationX != 0.0F || rotationY != 0.0F || rotationZ != 0.0F) {
            turn(scale, false);
        } else if (x != 0.0F || y != 0.0F || z != 0.0F) {
            GL11.glTranslatef(x * scale, y * scale, z * scale);
        }
    }

    /** Moves to the rotation point and turns: Z, Y, X, or Y, X, Z as Beta's forced transform does. */
    private void turn(float scale, boolean forced) {
        GL11.glTranslatef(x * scale, y * scale, z * scale);
        float degrees = 57.295776F;
        if (!forced && rotationZ != 0.0F) {
            GL11.glRotatef(rotationZ * degrees, 0.0F, 0.0F, 1.0F);
        }
        if (rotationY != 0.0F) {
            GL11.glRotatef(rotationY * degrees, 0.0F, 1.0F, 0.0F);
        }
        if (rotationX != 0.0F) {
            GL11.glRotatef(rotationX * degrees, 1.0F, 0.0F, 0.0F);
        }
        if (forced && rotationZ != 0.0F) {
            GL11.glRotatef(rotationZ * degrees, 0.0F, 0.0F, 1.0F);
        }
    }

    /** Draws the boxes from one display list, made the first time. */
    private void draw(float scale) {
        if (list < 0) {
            list = MemoryTracker.getLists(1);
            GL11.glNewList(list, GL11.GL_COMPILE);
            for (Polygon[] box : boxes) {
                for (Polygon face : box) {
                    face.compile(Tesselator.INSTANCE, scale);
                }
            }
            GL11.glEndList();
        }
        GL11.glCallList(list);
    }
}
