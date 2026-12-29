package lazuria.mods.patches.craftingtable;

import java.io.InputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

public final class FavouritesTests extends ClassLoader {
    private FavouritesTests() {
        super(FavouritesTests.class.getClassLoader());
    }

    public static final class Table {
        public final Object thePlayer;
        public static final String[] favouriteRecipes = new String[8];

        public Table(Object owner) {
            thePlayer = owner;
        }

        private static void addFavouriteRecipe(String recipe) {
            for (int i = 0; i < 2; i++) {
                favouriteRecipes[i] = recipe;
            }
        }

        public void one() {
            addFavouriteRecipe("one");
        }

        public void many() {
            addFavouriteRecipe("many");
        }

        public String top() {
            return favouriteRecipes[0];
        }
    }

    public static void testRecipeHistoryFollowsThePlayerAcrossTableOpens() throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = Table.class.getResourceAsStream("FavouritesTests$Table.class")) {
            new ClassReader(in).accept(node, 0);
        }
        if (!FavouritesPatch.separate(node)) {
            throw new AssertionError("history missed");
        }
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(out);
        byte[] bytes = out.toByteArray();
        Class<?> table = new FavouritesTests().defineClass(null, bytes, 0, bytes.length);
        Object first = new Object();
        Object a = table.getConstructor(Object.class).newInstance(first);
        Object b = table.getConstructor(Object.class).newInstance(new Object());
        table.getMethod("one").invoke(a);
        table.getMethod("many").invoke(b);
        Object again = table.getConstructor(Object.class).newInstance(first);
        if (!"one".equals(table.getMethod("top").invoke(again)) || !"many".equals(table.getMethod("top").invoke(b))) {
            throw new AssertionError("shared history");
        }
    }
}
