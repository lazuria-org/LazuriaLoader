/**
 * A minimal 1.2.5 ModLoader mod, written for the bridge's tests in the 1.2.5 client's official
 * names: a block, an item, a shaped, a shapeless and a smelting recipe, and their names. A ruby
 * burns in the furnace for 1600 ticks; the mod counts what is taken from a furnace.
 */
public class mod_LazuriaRuby extends BaseMod {
    public static pb rubyBlock;
    public static yr ruby;
    public static int smelted;

    @Override
    public String getVersion() {
        return "1.2.5-test";
    }

    @Override
    public void load() {
        rubyBlock = new LazuriaRubyBlock(200);
        ruby = new LazuriaRubyItem(3100);
        ModLoader.registerBlock(rubyBlock);
        ModLoader.addName(rubyBlock, "Ruby Block");
        ModLoader.addName(ruby, "Ruby");
        ModLoader.addRecipe(new aan(rubyBlock), "###", "###", "###", '#', ruby);
        ModLoader.addShapelessRecipe(new aan(ruby, 9), rubyBlock);
        ModLoader.addSmelting(ruby.bQ, new aan(yr.n));
    }

    @Override
    public int addFuel(int id, int damage) {
        return id == ruby.bQ ? 1600 : 0;
    }

    @Override
    public void takenFromFurnace(yw player, aan stack) {
        smelted++;
    }
}
