package lazuli.loader.accept.guest.scenario;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.widget.ButtonWidget;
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

    public NamedGame(Minecraft mc) {
        this.mc = mc;
    }

    @Override
    public String biome(int x, int z) {
        return mc.world.getBiomeSource().getBiome(x, z).name;
    }

    @Override
    public void setBlock(int x, int y, int z, int id, int meta) {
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

    private static byte[] bytes(NbtCompound data) {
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
    public void hold(int[] stack) {
        mc.player.inventory.items[mc.player.inventory.selectedSlot] = stack(stack);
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
        mc.interactionManager.startMiningBlock(x, y, z, side);
    }

    @Override
    public boolean mining(int x, int y, int z, int side) {
        if (mc.world.getBlock(x, y, z) == 0) {
            return true;
        }
        mc.interactionManager.tickBlockMining(x, y, z, side);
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
        if (mc.screen == null) {
            return false;
        }
        try {
            for (java.lang.reflect.Field field : net.minecraft.client.gui.screen.Screen.class.getDeclaredFields()) {
                if (field.getType() == List.class) {
                    field.setAccessible(true);
                    for (Object o : (List<?>) field.get(mc.screen)) {
                        if (o instanceof ButtonWidget && ((ButtonWidget) o).id == id) {
                            return press((ButtonWidget) o);
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
        return false;
    }

    /** The screen's own button handler, which 1.2.5 keeps protected: the nearest class of the screen that has one. */
    private boolean press(ButtonWidget button) throws ReflectiveOperationException {
        for (Class<?> type = mc.screen.getClass(); type != null; type = type.getSuperclass()) {
            for (java.lang.reflect.Method method : type.getDeclaredMethods()) {
                if (method.getParameterTypes().length == 1 && method.getParameterTypes()[0] == ButtonWidget.class
                        && method.getReturnType() == void.class) {
                    method.setAccessible(true);
                    method.invoke(mc.screen, button);
                    return true;
                }
            }
        }
        return false;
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
        List<byte[]> out = new ArrayList<byte[]>();
        for (Object o : mc.world.entities) {
            Entity e = (Entity) o;
            if (e != mc.player && e.x >= x0 && e.x < x1 && e.y >= y0 && e.y < y1 && e.z >= z0 && e.z < z1) {
                NbtCompound data = new NbtCompound();
                if (!e.writeNbt(data)) {
                    data.putString("id", e.getClass().getName());
                    e.writeNbtWithoutId(data);
                }
                out.add(bytes(data));
            }
        }
        return out;
    }

    @Override
    public boolean push(double x, double y, double z, double vx, double vy, double vz) {
        Entity nearest = null;
        for (Object o : mc.world.entities) {
            Entity e = (Entity) o;
            double d = (e.x - x) * (e.x - x) + (e.y - y) * (e.y - y) + (e.z - z) * (e.z - z);
            if (e != mc.player && d < 9.0 && (nearest == null || d < (nearest.x - x) * (nearest.x - x)
                    + (nearest.y - y) * (nearest.y - y) + (nearest.z - z) * (nearest.z - z))) {
                nearest = e;
            }
        }
        if (nearest == null) {
            return false;
        }
        nearest.velocityX += vx;
        nearest.velocityY += vy;
        nearest.velocityZ += vz;
        return true;
    }

    @Override
    public void calm() {
        mc.world.getData().setRaining(false);
        mc.world.getData().setThundering(false);
        mc.world.getData().setRainTime(12000);
        mc.world.getData().setThunderTime(12000);
    }

    @Override
    public void seed(long seed) {
        mc.world.random.setSeed(seed);
    }

    @Override
    public void setTime(long time) {
        mc.world.setTime(time);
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
        return stack == null ? null : new ItemStack(stack[0], stack[2], stack[1]);
    }

    private static int[] triple(ItemStack stack) {
        return stack == null ? null : new int[] {stack.id, stack.getMetadata(), stack.size};
    }
}
