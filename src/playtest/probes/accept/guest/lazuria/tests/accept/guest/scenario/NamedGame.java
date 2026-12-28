package lazuria.tests.accept.guest.scenario;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;

/**
 * {@link Game} on a single-player client, in Feather names. Beta 1.7.3 and 1.2.5 share every name it uses, so
 * this one source compiles against either named client and is remapped to each one's official names: the oracle
 * and the bridge run the same driver code, not two that could drift.
 */
public final class NamedGame implements Game {
    private final Minecraft mc;
    private int mined;

    public NamedGame(Minecraft mc) {
        this.mc = mc;
    }

    @Override
    public String biome(int x, int z) {
        return mc.world.getBiomeSource().getBiome(x, z).name;
    }

    @Override
    public void setBlock(int x, int y, int z, int id, int meta) {
        if (id != 0 && net.minecraft.block.Block.BY_ID[id] == null) {
            throw new IllegalArgumentException("no block " + id + " in this game");
        }
        mc.world.setBlockWithMetadata(x, y, z, id, meta);
    }

    @Override
    public int block(int x, int y, int z) {
        return mc.world.getBlock(x, y, z);
    }

    @Override
    public int meta(int x, int y, int z) {
        return mc.world.getBlockMetadata(x, y, z);
    }

    @Override
    public String blockName(int id) {
        Block block = id >= 0 && id < Block.BY_ID.length ? Block.BY_ID[id] : null;
        return block == null ? "#" + id : block.getTranslationKey();
    }

    @Override
    public String itemName(int id, int damage) {
        Item item = id >= 0 && id < Item.BY_ID.length ? Item.BY_ID[id] : null;
        if (item == null) {
            return "#" + id;
        }
        try {
            return item.getTranslationKey(new ItemStack(id, 1, damage));
        } catch (RuntimeException error) {
            return item.getTranslationKey() + "!" + error.getClass().getSimpleName();
        }
    }

    @Override
    public byte[] blockEntity(int x, int y, int z) {
        BlockEntity entity = mc.world.getBlock(x, y, z) == 0 ? null : mc.world.getBlockEntity(x, y, z);
        if (entity == null) {
            return null;
        }
        NbtCompound data = new NbtCompound();
        entity.writeNbt(data);
        return bytes(data);
    }

    static byte[] bytes(NbtCompound data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            NbtElement.serialize(data, new DataOutputStream(out));
        } catch (RuntimeException error) {
            return new byte[] {10, 0, 0, 0};
        }
        return out.toByteArray();
    }

    @Override
    public void teleport(double x, double y, double z, float yaw, float pitch) {
        mc.player.setPositionAndAngles(x, y + mc.player.eyeHeight, z, yaw, pitch);
        mc.player.velocityX = 0.0;
        mc.player.velocityY = 0.0;
        mc.player.velocityZ = 0.0;
    }

    @Override
    public void aim(double x, double y, double z) {
        double dx = x - mc.player.x;
        double dy = y - mc.player.y; // a client's own player counts its height at the eyes
        double dz = z - mc.player.z;
        mc.player.yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        mc.player.pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        mc.player.lastYaw = mc.player.yaw;
        mc.player.lastPitch = mc.player.pitch;
    }

    @Override
    public void hold(int[] stack) {
        mc.player.inventory.items[mc.player.inventory.selectedSlot] = stack(stack);
    }

    @Override
    public void enchant(int slot, int id, int level) {
        enchant(slot < 36 ? mc.player.inventory.items[slot] : mc.player.inventory.armor[slot - 36], id, level);
    }

    /** The stack saved, given one more enchantment and read again: both games keep them in the tag's {@code ench}. */
    public static void enchant(ItemStack stack, int id, int level) {
        net.minecraft.nbt.NbtCompound data = new net.minecraft.nbt.NbtCompound();
        stack.writeNbt(data);
        net.minecraft.nbt.NbtCompound tag = data.contains("tag") ? data.getCompound("tag") : new net.minecraft.nbt.NbtCompound();
        net.minecraft.nbt.NbtList all = tag.contains("ench") ? tag.getList("ench") : new net.minecraft.nbt.NbtList();
        net.minecraft.nbt.NbtCompound one = new net.minecraft.nbt.NbtCompound();
        one.putShort("id", (short) id);
        one.putShort("lvl", (short) level);
        all.addElement(one);
        tag.put("ench", all);
        data.put("tag", tag);
        stack.readNbt(data);
    }

    @Override
    public void select(int slot) {
        mc.player.inventory.selectedSlot = slot;
    }

    @Override
    public boolean use(int x, int y, int z, int side) {
        ItemStack held = mc.player.inventory.getSelectedItem();
        boolean answer = mc.interactionManager.useBlock(mc.player, mc.world, held, x, y, z, side);
        if (held != null && held.size <= 0) {
            mc.player.inventory.items[mc.player.inventory.selectedSlot] = null;
        }
        return answer;
    }

    @Override
    public void useItem() {
        ItemStack held = mc.player.inventory.getSelectedItem();
        if (held != null) {
            mc.interactionManager.useItem(mc.player, mc.world, held);
        }
    }

    @Override
    public void startMining(int x, int y, int z, int side) {
        mined = 0;
        mc.interactionManager.startMiningBlock(x, y, z, side);
    }

    @Override
    public void stopMining() {
        mc.interactionManager.stopMiningBlock();
    }

    @Override
    public boolean mining(int x, int y, int z, int side) {
        if (mc.world.getBlock(x, y, z) == 0) {
            return true;
        }
        // with no mouse button down the game's own tick ends the mining, so single player takes all its ticks again
        for (int again = mc.world.isMultiplayer ? 0 : mined++; again >= 0; again--) {
            mc.interactionManager.tickBlockMining(x, y, z, side);
        }
        return mc.world.getBlock(x, y, z) == 0;
    }

    @Override
    public boolean put(int x, int y, int z, int slot, int[] stack) {
        BlockEntity entity = mc.world.getBlockEntity(x, y, z);
        if (!(entity instanceof Inventory)) {
            return false;
        }
        ((Inventory) entity).setItem(slot, stack(stack));
        ((Inventory) entity).markDirty();
        return true;
    }

    @Override
    public void give(int slot, int[] stack) {
        if (slot < 36) {
            mc.player.inventory.items[slot] = stack(stack);
        } else {
            mc.player.inventory.armor[slot - 36] = stack(stack);
        }
    }

    @Override
    public void cursor(int[] stack) {
        mc.player.inventory.setCursorItem(stack(stack));
    }

    @Override
    public void click(int slot, int button, boolean shift) {
        mc.interactionManager.clickSlot(mc.player.menu.networkId, slot, button, shift, mc.player);
    }

    @Override
    public void closeScreen() {
        if (mc.screen != null) {
            mc.player.closeMenu();
        }
        mc.openScreen(null);
    }

    @Override
    public boolean button(int id) {
        return NamedScreens.button(mc, id);
    }

    @Override
    public boolean mouse(int fromMiddleX, int fromMiddleY, int button) {
        return NamedScreens.mouse(mc, fromMiddleX, fromMiddleY, button);
    }

    @Override
    public boolean typeKey(int code, char typed) {
        return NamedScreens.key(mc, code, typed);
    }

    @Override
    public String screen() {
        return mc.screen == null ? null : mc.screen.getClass().getName();
    }

    @Override
    public List<int[]> menu() {
        List<int[]> out = new ArrayList<int[]>();
        for (Object slot : mc.player.menu.slots) {
            out.add(triple(((InventorySlot) slot).getItem()));
        }
        return out;
    }

    @Override
    public List<int[]> inventory() {
        List<int[]> out = new ArrayList<int[]>();
        for (ItemStack stack : mc.player.inventory.items) {
            out.add(triple(stack));
        }
        for (ItemStack stack : mc.player.inventory.armor) {
            out.add(triple(stack));
        }
        return out;
    }

    @Override
    public int[] cursorStack() {
        return triple(mc.player.inventory.getCursorItem());
    }

    @Override
    public List<byte[]> entities(int x0, int y0, int z0, int x1, int y1, int z1) {
        return NamedEntities.within(mc, x0, y0, z0, x1, y1, z1);
    }

    @Override
    public void drop(double x, double y, double z, int[] stack) {
        NamedEntities.drop(mc, x, y, z, stack(stack));
    }

    @Override
    public boolean spawn(String id, double x, double y, double z) {
        return NamedEntities.spawn(mc, id, x, y, z);
    }

    @Override
    public boolean push(double x, double y, double z, double vx, double vy, double vz) {
        return NamedEntities.push(mc, x, y, z, vx, vy, vz);
    }

    @Override
    public boolean interact(double x, double y, double z) {
        return NamedEntities.interact(mc, x, y, z);
    }

    @Override
    public void sneak(boolean down) {
        mc.player.input.sneaking = down;
    }

    @Override
    public void key(int code, boolean down) {
        if (code < 0) { // a mouse button, as the game's key bindings number them: -100 the left, -99 the right
            try {
                Class.forName("org.lwjgl.input.Mouse").getMethod("worldlinePush", int.class, boolean.class, int.class,
                        int.class, int.class).invoke(null, code + 100, down, 0, 0, 0);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
            return;
        }
        try { // the headless client's keyboard; LWJGL's own has no way to press a key
            Class.forName("org.lwjgl.input.Keyboard").getMethod("worldlinePush", int.class, boolean.class)
                    .invoke(null, code, down);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    @Override
    public void wheel(int notches) {
        try { // the headless client's mouse, as the keyboard above
            Class.forName("org.lwjgl.input.Mouse").getMethod("worldlinePush", int.class, boolean.class, int.class,
                    int.class, int.class).invoke(null, -1, false, notches * 120, 0, 0);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    @Override
    public boolean attack(double x, double y, double z) {
        return NamedEntities.attack(mc, x, y, z);
    }

    @Override
    public void heal(int amount) {
        mc.player.heal(amount);
    }

    @Override
    public byte[] player() {
        NbtCompound data = new NbtCompound();
        mc.player.writeNbtWithoutId(data);
        return bytes(data);
    }

    @Override
    public double[] feet() {
        return new double[] {mc.player.x, mc.player.shape.minY, mc.player.z};
    }

    @Override
    public byte[] carried(int slot) {
        ItemStack stack = slot < 36 ? mc.player.inventory.items[slot] : mc.player.inventory.armor[slot - 36];
        return stack == null ? null : bytes(stack.writeNbt(new NbtCompound()));
    }

    @Override
    public void calm() {
        mc.world.getData().setRaining(false);
        mc.world.getData().setThundering(false);
        mc.world.getData().setRainTime(12000);
        mc.world.getData().setThunderTime(12000);
    }

    @Override
    public void rain() {
        mc.world.getData().setRaining(true);
        mc.world.getData().setThundering(false);
        mc.world.getData().setRainTime(12000);
        mc.world.getData().setThunderTime(12000);
    }

    @Override
    public void seed(long seed) {
        mc.world.random.setSeed(seed);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void seedBlockEntities(int x, int y, int z, java.util.function.LongSupplier seeds) {
        Seeder seeder = new Seeder(seeds);
        seeder.world = mc.world;
        seeder.x = x;
        seeder.y = y;
        seeder.z = z;
        mc.world.blockEntities.add(0, seeder);
    }

    /** No block's entity: it only reseeds the world's random when the block entities tick, first of them. */
    private static final class Seeder extends BlockEntity {
        private final java.util.function.LongSupplier seeds;

        Seeder(java.util.function.LongSupplier seeds) {
            this.seeds = seeds;
        }

        @Override
        public void tick() {
            world.random.setSeed(seeds.getAsLong());
        }
    }

    @Override
    public void setTime(long time) {
        mc.world.setTime(time);
    }

    @Override
    public void difficulty(int level) {
        mc.options.difficulty = level;
        mc.world.difficulty = level;
    }

    @Override
    public void speed(float times) {
        for (java.lang.reflect.Field field : Minecraft.class.getDeclaredFields()) {
            if (field.getType() == net.minecraft.client.TickTimer.class) {
                field.setAccessible(true);
                try {
                    ((net.minecraft.client.TickTimer) field.get(mc)).tpsScale = times;
                } catch (IllegalAccessException error) {
                    throw new IllegalStateException(error);
                }
            }
        }
    }

    @Override
    public void print(String line) {
        System.out.println(line);
        System.out.flush();
    }

    private static ItemStack stack(int[] stack) {
        if (stack != null && net.minecraft.item.Item.BY_ID[stack[0]] == null) { // held, it stops the world's tick
            throw new IllegalArgumentException("no item " + stack[0] + " in this game");
        }
        return stack == null ? null : new ItemStack(stack[0], stack[2], stack[1]);
    }

    private static int[] triple(ItemStack stack) {
        return stack == null ? null : new int[] {stack.id, stack.getMetadata(), stack.size};
    }
}
