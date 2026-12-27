/** The fixture's block: stone material, its own strength, and another sprite on top. */
public final class LazuliRubyBlock extends pb {
    public LazuliRubyBlock(int id) {
        super(id, 22, acn.e);
        c(5.0F);
        b(10.0F);
        a("lazuliRubyBlock");
    }

    @Override
    public int a_(int side) {
        return side == 1 ? 23 : 22;
    }
}
