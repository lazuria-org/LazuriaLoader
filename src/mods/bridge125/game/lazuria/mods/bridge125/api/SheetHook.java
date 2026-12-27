package lazuria.mods.bridge125.api;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import lazuria.mods.bridge125.api.era.Models;
import lazuria.mods.bridge125.api.era.Textures;
import net.minecraft.block.Block;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.item.Item;

/**
 * 1.2.5's texture files where a classic pack's InfSprites draws items and chunks itself. Its renderers stand in for the
 * game's, which the loader's patches ({@code TextureSites}) are in, and bind their own sheets, so each 1.2.5 mod's item
 * and block showed a sprite of Beta's sheet. InfSprites asks each {@code IRenderHook} for another texture before it
 * draws an item or a block; this is one, made at run time, as the bridge is built without that mod.
 */
final class SheetHook {
    private static final String HOOK = "net.mine_diver.infsprites.api.IRenderHook";

    private SheetHook() {
    }

    /** Once every mod is there, before the first frame. */
    @SuppressWarnings("unchecked")
    static void add() {
        try {
            Class<?> hook = Class.forName(HOOK, true, SheetHook.class.getClassLoader());
            ((List<Object>) hook.getField("renderHooks").get(null)).add(Proxy.newProxyInstance(hook.getClassLoader(),
                    new Class<?>[] {hook}, SheetHook::hooked));
            Models.rebound = true;
        } catch (ClassNotFoundException absent) {
            return; // the game draws, with the loader's patches
        } catch (ReflectiveOperationException | LinkageError error) {
            ModLoader.getLogger().warning("1.2.5 bridge: InfSprites takes no render hook, so 1.2.5 mods' items and"
                    + " blocks show other sprites: " + error);
        }
    }

    private static Object hooked(Object hook, Method method, Object[] with) {
        switch (method.getName()) {
            case "overrideTexture":
                String file = with[0] instanceof Block ? Textures.block((Block) with[0])
                        : with[0] instanceof Item ? Textures.item((Item) with[0]) : Textures.TERRAIN;
                if (!Textures.TERRAIN.equals(file) && !Textures.ITEMS.equals(file)) {
                    Textures.bind(file);
                }
                return null;
            case "beforeBlockRender":
                turn((Block) with[0], true);
                return null;
            case "afterBlockRender":
                turn((Block) with[0], false);
                return null;
            case "canRenderInPass":
                return true;
            case "equals":
                return hook == with[0];
            case "hashCode":
                return System.identityHashCode(hook);
            case "toString":
                return "1.2.5 bridge's sheets";
            default:
                return null;
        }
    }

    /** Draws what the chunk has so far, then goes on under the block's own file, or the terrain's after it. */
    private static void turn(Block block, boolean own) {
        String file = Textures.block(block);
        if (!Textures.TERRAIN.equals(file)) {
            Tesselator tesselator = Tesselator.INSTANCE;
            tesselator.end();
            Textures.bind(own ? file : Textures.TERRAIN);
            tesselator.begin();
        }
    }
}
