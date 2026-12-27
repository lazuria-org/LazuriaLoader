package lazuria.tools.worldkit.game;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;

/**
 * Pictures of everything the game has, in a windowed client ({@code worldkit.gallery=DIR}): first each item and
 * damage as its icon, in a menu the game draws itself, then each block an item places standing in the open
 * world, a page at a time. {@code icons.tsv} and {@code blocks.tsv} say which entry each place of a page shows, so an eye
 * finds what a picture shows wrong. It runs in the open world, whose sky over the player it fills and clears.
 */
final class Gallery {
    private static final int SIDE = 8;
    private static final int GAP = 2;
    /** Ticks after which nothing of the last page is drawn: a block entity is, until its chunk was built anew. */
    private static final int CLEARED = 20;
    private static final int SETTLE = 60;
    private final Path out;
    private final List<int[]> icons = new ArrayList<>();
    private final List<int[]> blocks = new ArrayList<>();
    private final List<String> iconRows = new ArrayList<>(Arrays.asList("page\tcolumn\trow\tid\tdamage\tname\tmod"));
    private final List<String> blockRows = new ArrayList<>(Arrays.asList("page\tcolumn\trow\tid\tmetadata\tname\tmod"));
    private int page;
    private int held;
    private int pageSize;
    private int[] corner;

    Gallery(Catalog catalog, Path out) throws IOException {
        this.out = out;
        Files.createDirectories(out);
        for (Catalog.ItemKind k : catalog.items) {
            for (int damage : k.damages) {
                icons.add(new int[] {k.id, damage});
                iconRows.add(k.id + "\t" + damage + "\t" + Survey.itemName(k.id, damage) + "\t" + Catalog.mod(k.owner));
            }
        }
        for (Catalog.ItemKind k : catalog.items) { // what a player can place: other metadata is no block to its mod
            int block = Catalog.placed(k.id, k.item);
            for (int damage : block > 0 ? k.damages : new ArrayList<Integer>()) {
                blocks.add(new int[] {block, damage});
                blockRows.add(block + "\t" + damage + "\t" + Survey.itemName(k.id, damage) + "\t" + Catalog.mod(k.owner));
            }
        }
        String only = System.getProperty("lazuria.worldkit.gallery-blocks");
        if (only != null) { // those another game shows too, page by page
            java.util.Set<String> kept = new java.util.HashSet<>(Files.readAllLines(java.nio.file.Paths.get(only),
                    StandardCharsets.UTF_8));
            for (int i = blocks.size() - 1; i >= 0; i--) {
                if (!kept.contains(blocks.get(i)[0] + " " + blocks.get(i)[1])) {
                    blocks.remove(i);
                    blockRows.remove(i + 1);
                }
            }
        }
        Files.write(out.resolve("icons.list"), listed(icons), StandardCharsets.UTF_8);
        Files.write(out.resolve("blocks.list"), listed(blocks), StandardCharsets.UTF_8);
    }

    private static List<String> listed(List<int[]> entries) {
        List<String> out = new ArrayList<>();
        for (int[] entry : entries) {
            out.add(entry[0] + " " + entry[1]);
        }
        return out;
    }

    /** One client tick; true once the last picture is saved. */
    boolean tick(Minecraft mc) throws IOException {
        if (corner == null) {
            corner = new int[] {(int) Math.floor(mc.player.x) - SIDE, 90, (int) Math.floor(mc.player.z) - SIDE};
        }
        int columns = Math.max(1, (mc.width / scale(mc) - 8) / 18);
        pageSize = columns * Math.max(1, (mc.height / scale(mc) - 8) / 18);
        int iconPages = (icons.size() + pageSize - 1) / pageSize;
        int blockPages = (blocks.size() + SIDE * SIDE - 1) / (SIDE * SIDE);
        if (page >= iconPages + blockPages) {
            Files.write(out.resolve("icons.tsv"), placed(iconRows, pageSize, columns), StandardCharsets.UTF_8);
            Files.write(out.resolve("blocks.tsv"), placed(blockRows, SIDE * SIDE, SIDE), StandardCharsets.UTF_8);
            return true;
        }
        mc.world.setTime(mc.world.getTime() / 24000 * 24000 + 6000);
        boolean icon = page < iconPages;
        if (held == 0 && icon) {
            mc.openScreen(new Page(mc, icons.subList(page * pageSize, Math.min(icons.size(), (page + 1) * pageSize)), columns));
        } else if (held == 0) {
            mc.openScreen(null);
            clear(mc);
        } else if (held == CLEARED && !icon) {
            stand(mc, page - iconPages);
        }
        if (!icon) {
            mc.options.hideGui = true;
            mc.focused = false;
            mc.player.setPositionAndAngles(corner[0] + SIDE - 0.5, corner[1] + 13, corner[2] + SIDE * GAP + 5, 180, 48);
            mc.player.velocityX = mc.player.velocityY = mc.player.velocityZ = 0;
            mc.player.fallDistance = 0;
        }
        if (++held >= SETTLE) {
            held = 0;
            Shots.save(mc, new File(out.toFile(), (icon ? "icons-" + page : "blocks-" + (page - iconPages)) + ".png"));
            page++;
        }
        return false;
    }

    private static int scale(Minecraft mc) {
        int scale = 1;
        while (scale < (mc.options.guiScale == 0 ? 1000 : mc.options.guiScale) && mc.width / (scale + 1) >= 320
                && mc.height / (scale + 1) >= 240) {
            scale++;
        }
        return scale;
    }

    /** A white floor with nothing on it. */
    private void clear(Minecraft mc) {
        for (int x = -2; x < SIDE * GAP + 2; x++) {
            for (int z = -2; z < SIDE * GAP + 2; z++) {
                for (int y = 4; y >= -1; y--) {
                    mc.world.setBlockWithMetadata(corner[0] + x, corner[1] + y, corner[2] + z, y < 0 ? 35 : 0, 0);
                }
            }
        }
    }

    /** A page's blocks on the floor, two apart. */
    private void stand(Minecraft mc, int number) {
        for (int i = 0; i < SIDE * SIDE && number * SIDE * SIDE + i < blocks.size(); i++) {
            int[] block = blocks.get(number * SIDE * SIDE + i);
            try {
                mc.world.setBlockWithMetadata(corner[0] + i % SIDE * GAP, corner[1], corner[2] + i / SIDE * GAP, block[0], block[1]);
            } catch (RuntimeException | LinkageError error) {
                System.out.println("[worldkit] gallery: block " + block[0] + ":" + block[1] + " threw " + error);
                mc.world.removeBlockEntity(corner[0] + i % SIDE * GAP, corner[1], corner[2] + i / SIDE * GAP); // it would throw each tick
                mc.world.setBlockWithMetadata(corner[0] + i % SIDE * GAP, corner[1], corner[2] + i / SIDE * GAP, 0, 0);
            }
        }
    }

    private static List<String> placed(List<String> rows, int size, int columns) {
        List<String> out = new ArrayList<>(rows.subList(0, 1));
        for (int i = 0; i < rows.size() - 1; i++) {
            out.add(i / size + "\t" + i % size % columns + "\t" + i % size / columns + "\t" + rows.get(i + 1));
        }
        return out;
    }

    /** A menu whose slots are the page's icons, over a plain ground. */
    private static final class Page extends net.minecraft.client.gui.screen.inventory.menu.InventoryMenuScreen {
        Page(Minecraft mc, List<int[]> icons, int columns) {
            super(new Icons(icons, columns));
            backgroundWidth = mc.width / scale(mc);
            backgroundHeight = mc.height / scale(mc);
        }

        /** An icon that throws is named and left empty from the next frame on: the page shows the others. */
        @Override
        public void render(int mouseX, int mouseY, float tickDelta) {
            try {
                super.render(mouseX, mouseY, tickDelta);
            } catch (RuntimeException | LinkageError error) {
                Icons shown = (Icons) menu;
                System.out.println("[worldkit] gallery: icon " + shown.asked.getItem() + " threw " + error + " at "
                        + error.getStackTrace()[0]);
                shown.asked.setItem(null);
            }
        }

        @Override
        public void renderMenuBackground(float tickDelta) {
            fill(0, 0, width, height, 0xFF9A9A9A);
        }
    }

    private static final class Icons extends InventoryMenu {
        /** The slot drawn last, which a throwing icon is in. */
        private InventorySlot asked;

        Icons(List<int[]> icons, int columns) {
            SimpleInventory shown = new SimpleInventory("Gallery", icons.size());
            for (int i = 0; i < icons.size(); i++) {
                shown.setItem(i, new ItemStack(icons.get(i)[0], 1, icons.get(i)[1]));
                addSlot(new InventorySlot(shown, i, 5 + i % columns * 18, 5 + i / columns * 18) {
                    @Override
                    public ItemStack getItem() {
                        asked = this;
                        return super.getItem();
                    }
                });
            }
        }

        @Override
        public boolean isValid(PlayerEntity player) {
            return true;
        }
    }
}
