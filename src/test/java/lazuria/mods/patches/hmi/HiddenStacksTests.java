package lazuria.mods.patches.hmi;

/** How many kinds of an item How Many Items lists. */
public final class HiddenStacksTests {
    private HiddenStacksTests() {
    }

    /** An item stack whose item tells its kinds: 7 has five and one name for all others, 8 none past its third, 9 only itself. */
    public static final class Stack {
        private final int item;
        private final int damage;

        public Stack(int item, int size, int damage) {
            this.item = item;
            this.damage = damage;
        }

        public String key() {
            if (item == 8 && damage > 2) {
                throw new IndexOutOfBoundsException("no such kind");
            }
            return item == 9 ? "tool" : item == 7 && damage > 4 ? "upgrade" : item + "." + damage % 1000;
        }
    }

    /** The count ends at an item's last kind, not after 32768 damages of one name. */
    public static void testACountEndsAtTheLastKind() {
        String stack = HiddenStacks.stack;
        String name = HiddenStacks.name;
        HiddenStacks.stack = Stack.class.getName();
        HiddenStacks.name = "key";
        try {
            int[][] cases = {{7, 5}, {8, 2}, {9, 0}, {10, 32767}};
            for (int[] c : cases) {
                if (HiddenStacks.last(c[0]) != c[1]) {
                    throw new AssertionError("item " + c[0] + " has kinds up to " + c[1] + ", not " + HiddenStacks.last(c[0]));
                }
            }
        } finally {
            HiddenStacks.stack = stack;
            HiddenStacks.name = name;
        }
    }
}
