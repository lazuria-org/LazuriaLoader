/** Compile-only shape of the ModLoader 1.2.5 BaseMod. */
public abstract class BaseMod {
    public abstract String getVersion();

    public abstract void load();

    public int addFuel(int id, int damage) {
        return 0;
    }

    public void takenFromFurnace(yw player, aan stack) {
    }
}
