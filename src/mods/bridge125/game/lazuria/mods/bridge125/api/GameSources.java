package lazuria.mods.bridge125.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import lazuria.mods.bridge125.api.era.Grass;
import lazuria.mods.bridge125.api.era.Vanilla;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.monster.GhastEntity;
import net.minecraft.entity.mob.monster.MonsterEntity;
import net.minecraft.entity.mob.monster.SpiderEntity;
import net.minecraft.entity.mob.monster.ZombiePigmanEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.CraftingInventory;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.item.ItemStack;

/**
 * Where a player gets the 1.2.5 game's own blocks and items the mods' recipes ask for ({@link Vanilla} builds them),
 * with {@code bridge125.sources} on (docs/reference/bridge-125.md, "Where 1.2.5's own items come from"): 1.2.5's
 * crafting recipes for them, what 1.2.5's ghasts, zombie pigmen and spiders drop, and, for what 1.2.5 gives by a mob or
 * a place Beta does not have, a source Beta has. A recipe or drop of an item no mod reads is left out: the item is not
 * built.
 */
public final class GameSources {
    /**
     * A result with its count, the rows of the grid (or {@code -}: without shape), then what each letter is: a Beta
     * number or the name of an item built from 1.2.5. A line after {@code |} stands in for the one above it when another
     * mod's recipe has that grid already, and the game would never reach this one.
     */
    private static final String[] RECIPES = {
        "tile.fenceIron*16 III III I=265",
        "tile.thinGlass*16 GGG GGG G=20",
        "tile.fenceGate*1 SWS SWS S=280 W=5",
        "tile.stonebricksmooth*4 SS SS S=1",
        "| tile.stonebricksmooth*6 SSS SSS S=1",
        "tile.stairsBrick*4 B__ BB_ BBB B=45",
        "tile.stairsStoneBrickSmooth*4 B__ BB_ BBB B=tile.stonebricksmooth",
        "tile.stairsNetherBrick*4 B__ BB_ BBB B=tile.netherBrick",
        "tile.netherFence*6 BBB BBB B=tile.netherBrick",
        "tile.melon*1 MMM MMM MMM M=item.melon",
        "item.seeds_melon*1 - M=item.melon",
        "item.seeds_pumpkin*4 - P=86",
        "tile.redstoneLight*1 _R_ RGR _R_ R=331 G=89",
        "item.glassBottle*3 G_G _G_ G=20",
        "item.cauldron*1 I_I I_I III I=265",
        "item.goldNugget*9 - G=266",
        "| item.goldNugget*18 - G=266 H=266",
        "266*1 NNN NNN NNN N=item.goldNugget",
        "item.blazePowder*2 - B=item.blazeRod",
        "item.magmaCream*1 - B=item.blazePowder S=341",
        "item.speckledMelon*1 - M=item.melon N=item.goldNugget",
        "item.fermentedSpiderEye*1 - E=item.spiderEye M=39 S=353",
        // 1.2.5's fortresses are built of it; Beta's Nether has none
        "tile.netherBrick*4 NB BN N=87 B=336",
    };
    /** One night monster in this many that a player kills drops an ender pearl: Beta has no enderman. */
    private static final int PEARL = 25;
    private static final Random RANDOM = new Random();
    private static boolean on;

    private GameSources() {
    }

    /** After the 1.2.5 constants are built, before the first mod loads, as 1.2.5's own recipes are there first. */
    public static void add() {
        on = true;
        boolean taken = false;
        for (String line : RECIPES) {
            boolean other = line.startsWith("| ");
            if (other && !taken) {
                continue;
            }
            String[] part = (other ? line.substring(2) : line).split(" ");
            String[] made = part[0].split("\\*");
            ItemStack result = stack(made[0], Integer.parseInt(made[1]));
            List<Object> recipe = new ArrayList<>();
            int first = 1;
            boolean shaped = !part[1].equals("-");
            for (; first < part.length && part[first].indexOf('=') < 0; first++) {
                if (shaped) {
                    recipe.add(part[first].replace('_', ' '));
                }
            }
            boolean whole = result != null;
            CraftingInventory grid = new CraftingInventory(new Grid(), 3, 3);
            for (int i = first; i < part.length; i++) {
                ItemStack used = stack(part[i].substring(2), 1);
                whole &= used != null;
                lay(grid, part, shaped, first, i, used);
                if (shaped) {
                    recipe.add(part[i].charAt(0));
                }
                recipe.add(used);
            }
            ItemStack there = whole ? CraftingManager.getInstance().getResult(grid) : null;
            taken = there != null && there.id != result.id;
            if (taken) {
                ModLoader.getLogger().info("1.2.5 bridge: the grid of " + line + " makes " + there + " by another mod's recipe");
            }
            if (whole && shaped) {
                ModLoader.addRecipe(result, recipe.toArray());
            } else if (whole) {
                ModLoader.addShapelessRecipe(result, recipe.toArray());
            }
        }
        ItemStack melon = stack("item.seeds_melon", 1);
        if (melon != null) { // 1.2.5 keeps them in its mineshafts' chests
            Grass.addSeed(melon.id, 0, 1, 1);
        }
    }

    /** Puts the item where the recipe's rows name its letter, or each of a shapeless recipe's in a place of its own. */
    private static void lay(CraftingInventory grid, String[] part, boolean shaped, int first, int which, ItemStack used) {
        if (!shaped) {
            grid.setItem(which - first, used);
            return;
        }
        for (int row = 1; row < first; row++) {
            for (int column = 0; column < part[row].length(); column++) {
                if (part[row].charAt(column) == part[which].charAt(0)) {
                    grid.setItem((row - 1) * 3 + column, used);
                }
            }
        }
    }

    /** A menu for a grid no player has open. */
    private static final class Grid extends InventoryMenu {
        @Override
        public void onContentsChanged(net.minecraft.inventory.Inventory inventory) {
            // no result slot to fill
        }

        @Override
        public boolean isValid(PlayerEntity player) {
            return false;
        }
    }

    /** A Beta number, or the item 1.2.5 names so; null when no mod reads it. */
    private static ItemStack stack(String name, int count) {
        int id = Character.isDigit(name.charAt(0)) ? Integer.parseInt(name) : Vanilla.number(name);
        return id <= 0 ? null : new ItemStack(id, count, 0);
    }

    /** A mob a player killed has dropped Beta's items: what 1.2.5 gives beside them. */
    public static void died(MobEntity mob, Entity killer) {
        if (!on || mob.world.isMultiplayer || !(killer instanceof PlayerEntity)) {
            return;
        }
        if (mob instanceof GhastEntity) {
            drop(mob, "item.ghastTear", 2);
            drop(mob, "item.blazeRod", 2); // 1.2.5's blazes drop it
        } else if (mob instanceof ZombiePigmanEntity) {
            drop(mob, "item.goldNugget", 2);
            drop(mob, "item.blazeRod", 8);
            drop(mob, "item.netherStalkSeeds", 4); // grows in 1.2.5's fortresses
        } else if (mob instanceof MonsterEntity) {
            if (mob instanceof SpiderEntity) {
                drop(mob, "item.spiderEye", 3);
            }
            if (mob.world.dimension.id == 0) {
                drop(mob, "item.enderPearl", PEARL);
            }
        }
    }

    /** One of the item, one time in {@code of}. */
    private static void drop(MobEntity mob, String name, int of) {
        int id = Vanilla.number(name);
        if (id > 0 && RANDOM.nextInt(of) == 0) {
            mob.dropItem(id, 1);
        }
    }
}
