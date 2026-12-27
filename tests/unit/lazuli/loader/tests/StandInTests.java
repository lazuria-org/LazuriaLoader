package lazuli.loader.tests;

import static lazuli.loader.tests.RunTests.check;

import lazuli.loader.tool.worldkit.StandIns;

/**
 * The world kit's stand-in test: an entity whose renderer draws without reading the place it is given
 * is drawn at the camera, so the kit never puts one in a world (the Mango City pens drew a mod's
 * render-only entity on every nearby player's head, in single player as in multiplayer).
 */
public final class StandInTests {
    private StandInTests() {
    }

    /** The entity class the renderers take. */
    static class Thing {
        double x;
    }

    /** Calls out of a renderer's class: what drawing looks like to the analysis. */
    static final class Gl {
        private Gl() {
        }

        static void push() {
        }

        static void translate(float x, float y, float z) {
        }
    }

    abstract static class Renderer {
        abstract void render(Thing e, double x, double y, double z, float yaw, float delta);

        void bind(String texture) {
            check(texture != null, "texture");
        }
    }

    static class InPlace extends Renderer {
        @Override
        void render(Thing e, double x, double y, double z, float yaw, float delta) {
            bind("/mob.png");
            Gl.push();
            Gl.translate((float) x, (float) y, (float) z);
        }
    }

    static final class Inherited extends InPlace {
    }

    /** Hands the place to its own method, which never reads it (the mod's renderer did this). */
    static final class AtCamera extends Renderer {
        @Override
        void render(Thing e, double x, double y, double z, float yaw, float delta) {
            body(e, x, y, z);
        }

        void body(Thing e, double x, double y, double z) {
            bind("/base.png");
            Gl.push();
            Gl.translate(0F, -1.5F, 0F);
        }
    }

    /** Reads the place through its own method. */
    static final class ThroughItsOwnMethod extends Renderer {
        @Override
        void render(Thing e, double x, double y, double z, float yaw, float delta) {
            body(e, 0.0, x, z);
        }

        void body(Thing e, double unused, double x, double z) {
            Gl.translate((float) x, 0F, (float) z);
        }
    }

    /** Places itself from the entity's own fields. */
    static final class FromTheEntity extends Renderer {
        @Override
        void render(Thing e, double x, double y, double z, float yaw, float delta) {
            Gl.translate((float) e.x, 0F, 0F);
        }
    }

    /** Draws nothing: an invisible entity stays. */
    static final class Invisible extends Renderer {
        @Override
        void render(Thing e, double x, double y, double z, float yaw, float delta) {
        }
    }

    public static void testARendererThatIgnoresItsPlaceMarksAStandIn() {
        check(StandIns.drawnAwayFromItsPlace(AtCamera.class, Thing.class), "a renderer that drops x, y, z is a stand-in");
        check(!StandIns.drawnAwayFromItsPlace(InPlace.class, Thing.class), "a renderer that translates to x, y, z");
        check(!StandIns.drawnAwayFromItsPlace(Inherited.class, Thing.class), "an inherited render method");
        check(!StandIns.drawnAwayFromItsPlace(ThroughItsOwnMethod.class, Thing.class), "x and z read by its own method");
        check(!StandIns.drawnAwayFromItsPlace(FromTheEntity.class, Thing.class), "a place read from the entity");
        check(!StandIns.drawnAwayFromItsPlace(Invisible.class, Thing.class), "a renderer that draws nothing");
        check(!StandIns.drawnAwayFromItsPlace(Object.class, Thing.class), "no render method");
    }
}
