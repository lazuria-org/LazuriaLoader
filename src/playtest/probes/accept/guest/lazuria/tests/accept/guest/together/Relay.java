package lazuria.tests.accept.guest.together;

import java.util.List;
import java.util.function.LongSupplier;
import lazuria.tests.accept.guest.scenario.Game;

/** A {@link Game} that passes each question and act on to another; a subclass answers the ones it does its own way. */
abstract class Relay implements Game {
    final Game base;

    Relay(Game base) {
        this.base = base;
    }

    @Override
    public String biome(int x, int z) {
        return base.biome(x, z);
    }

    @Override
    public void setBlock(int x, int y, int z, int id, int meta) {
        base.setBlock(x, y, z, id, meta);
    }

    @Override
    public int block(int x, int y, int z) {
        return base.block(x, y, z);
    }

    @Override
    public int meta(int x, int y, int z) {
        return base.meta(x, y, z);
    }

    @Override
    public String blockName(int id) {
        return base.blockName(id);
    }

    @Override
    public String itemName(int id, int damage) {
        return base.itemName(id, damage);
    }

    @Override
    public byte[] blockEntity(int x, int y, int z) {
        return base.blockEntity(x, y, z);
    }

    @Override
    public boolean put(int x, int y, int z, int slot, int[] stack) {
        return base.put(x, y, z, slot, stack);
    }

    @Override
    public List<byte[]> entities(int x0, int y0, int z0, int x1, int y1, int z1) {
        return base.entities(x0, y0, z0, x1, y1, z1);
    }

    @Override
    public void drop(double x, double y, double z, int[] stack) {
        base.drop(x, y, z, stack);
    }

    @Override
    public boolean spawn(String id, double x, double y, double z) {
        return base.spawn(id, x, y, z);
    }

    @Override
    public boolean push(double x, double y, double z, double vx, double vy, double vz) {
        return base.push(x, y, z, vx, vy, vz);
    }

    @Override
    public void calm() {
        base.calm();
    }

    @Override
    public void rain() {
        base.rain();
    }

    @Override
    public void seed(long seed) {
        base.seed(seed);
    }

    @Override
    public void seedBlockEntities(int x, int y, int z, LongSupplier seeds) {
        base.seedBlockEntities(x, y, z, seeds);
    }

    @Override
    public void setTime(long time) {
        base.setTime(time);
    }

    @Override
    public void difficulty(int level) {
        base.difficulty(level);
    }

    @Override
    public void speed(float times) {
        base.speed(times);
    }

    @Override
    public void print(String line) {
        base.print(line);
    }
}
