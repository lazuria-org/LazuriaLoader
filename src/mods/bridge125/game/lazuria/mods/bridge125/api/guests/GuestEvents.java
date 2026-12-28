package lazuria.mods.bridge125.api.guests;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import lazuria.mods.bridge125.api.ModLoader;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * What an IC2 machine, cable or tool does at a moment, told by a host to the guests that see it: its server build sends
 * these, the client build a host runs only plays them where it is, for nobody. A machine starts or is cut off, a cable
 * burns with smoke, a teleporter sparks, a laser fires; and a machine's own field changes while its save data does not
 * (its power is out). The mod's patch asks at the head of each of its {@code NetworkManager}'s methods.
 */
public final class GuestEvents {
    public static final String CHANNEL = "Lazuria125Event";
    private static final int BLOCK_ENTITY = 0;
    private static final int ITEM = 1;
    private static final boolean DEDICATED = "dedicated".equals(System.getProperty("lazuria.host.mode"));

    private GuestEvents() {
    }

    /** A block entity's named field changed: its fields go to the guests. The mod goes on here in any case. */
    public static void field(BlockEntity entity) throws IOException, ReflectiveOperationException {
        Object[] fields = entity.world == null || entity.world.isMultiplayer ? null : NetworkFields.payload(entity);
        if (fields != null) {
            near(entity.world, entity.x, entity.z, (String) fields[0], (byte[]) fields[1]);
        }
    }

    /** A block entity's event; true when nobody plays here, so the mod need not. */
    public static boolean blockEntity(BlockEntity entity, int event) throws IOException {
        if (entity.world == null || entity.world.isMultiplayer) {
            return false;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(BLOCK_ENTITY);
        out.writeInt(entity.x);
        out.writeInt(entity.y);
        out.writeInt(entity.z);
        out.writeInt(event);
        return near(entity.world, entity.x, entity.z, CHANNEL, bytes.toByteArray()) && DEDICATED;
    }

    /** The event of a player's item, likewise. */
    public static boolean item(PlayerEntity player, ItemStack stack, int event) throws IOException {
        if (player.world.isMultiplayer) {
            return false;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(ITEM);
        out.writeUTF(player.name);
        out.writeInt(stack.id);
        out.writeInt(stack.getMetadata());
        out.writeInt(event);
        return near(player.world, (int) Math.floor(player.x), (int) Math.floor(player.z), CHANNEL, bytes.toByteArray())
                && DEDICATED;
    }

    private static boolean near(World world, int x, int z, String channel, byte[] data) {
        return Boolean.TRUE.equals(lazuria.core.Hooks.fire("hosting.payload-near", world, x, z, channel, data).result());
    }

    /** On a guest: the block entity, or the item of the player of that name, does it here. */
    public static void received(byte[] data) throws IOException {
        World world = ModLoader.getMinecraftInstance().world;
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        if (world == null) {
            return;
        }
        if (in.readByte() == BLOCK_ENTITY) {
            BlockEntity entity = world.getBlockEntity(in.readInt(), in.readInt(), in.readInt());
            GuestActs.tell(entity, "onNetworkEvent", in.readInt());
            return;
        }
        String name = in.readUTF();
        for (Object player : world.players) {
            if (((PlayerEntity) player).name.equals(name)) {
                GuestActs.itemEvent(player, in.readInt(), in.readInt(), in.readInt());
                return;
            }
        }
    }
}
