import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;

/**
 * The ModLoader and ModLoaderMP fixture of the mixed-host acceptance, written as a single-player mod: a box
 * block (id 201) whose block entity holds one stack behind its own screen, and an in-game tick hook (on the
 * world clock) that builds a stone pad at the spawn on its first call, then advances the box's count up to 200.
 * The hook reads no player: on a host it must run once a world tick, whoever is connected. With
 * {@code -Dlzfix.close=N} it closes the world on its Nth call, as a mod that takes a crash back to the title.
 */
public class mod_LzMl extends BaseModMp {
    public static final int BOX_ID = 201;
    public static final int BOX_TICKS = 200;
    public static final int GUI_ID = 77;
    /** Half the pad's side: wider than the 10 blocks a joining player lands off the spawn. */
    public static final int PAD_RADIUS = 12;
    public static final Block BOX = new LzBoxBlock(BOX_ID).setStrength(1.0F).setKey("lzBox");
    private int calls;
    private int[] pad;
    private long boxStart;

    public mod_LzMl() {
        ModLoader.RegisterBlock(BOX);
        ModLoader.RegisterTileEntity(LzBox.class, "LzBox");
        ModLoader.AddName(BOX, "Lz Box");
        ModLoader.SetInGameHook(this, true, true);
        ModLoaderMp.RegisterGUI(this, GUI_ID);
    }

    @Override
    public String Version() {
        return "1.0";
    }

    @Override
    public Screen HandleGUI(int id) {
        return null;
    }

    @Override
    public boolean OnTickInGame(Minecraft mc) {
        World world = mc.world;
        if (world == null) {
            return true;
        }
        calls++;
        if (calls % 200 == 0) {
            System.out.println("LZFIX tick " + calls + " time " + world.getTime());
        }
        if (pad == null) {
            pad = buildPad(world);
        }
        if (calls == Integer.getInteger("lzfix.close", -1)) {
            System.out.println("LZFIX closes the world");
            mc.setWorld(null);
            mc.openScreen(new TitleScreen());
            return true;
        }
        BlockEntity found = world.getBlockEntity(pad[0] - 1, pad[1] + 1, pad[2]);
        if (found instanceof LzBox) {
            LzBox box = (LzBox) found;
            if (box.ticks == 0) {
                boxStart = world.getTime();
            }
            if (box.ticks < BOX_TICKS) {
                box.ticks++;
                if (box.ticks == BOX_TICKS) {
                    System.out.println("LZFIX box ticks " + BOX_TICKS + " in " + (world.getTime() - boxStart + 1)
                            + " world ticks");
                }
            }
        }
        return true;
    }

    /**
     * A stone floor at the spawn's top block, 12 blocks each way, with open sky above it. The spawn's chunks are
     * the ones a world keeps loaded, so the pad is built and saved wherever the game put the spawn.
     */
    private static int[] buildPad(World world) {
        Vec3i spawn = world.getSpawnPoint();
        int y = 63;
        while (y < 120 && !world.isAir(spawn.x, y + 1, spawn.z)) {
            y++;
        }
        for (int x = spawn.x - PAD_RADIUS; x <= spawn.x + PAD_RADIUS; x++) {
            for (int z = spawn.z - PAD_RADIUS; z <= spawn.z + PAD_RADIUS; z++) {
                world.setBlock(x, y, z, Block.STONE.id);
                for (int above = y + 1; above < 128; above++) {
                    world.setBlock(x, above, z, 0);
                }
            }
        }
        System.out.println("LZFIX pad " + spawn.x + " " + y + " " + spawn.z);
        return new int[] {spawn.x, y, spawn.z};
    }
}
