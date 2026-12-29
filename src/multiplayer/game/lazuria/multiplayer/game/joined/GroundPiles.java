package lazuria.multiplayer.game.joined;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.world.MultiplayerWorld;
import net.minecraft.entity.ItemEntity;
import net.minecraft.world.chunk.WorldChunk;

/**
 * Guest: a pile on the ground is as large as the host last said, and there until the host takes it away (rule
 * {@code guest.pile-kept}). A mod's machine runs in this client too, on its own copies: Thaumcraft's crucible melted the pile
 * here before the host's had, and it vanished while it still lay there. So such a machine finds no pile here: they are out
 * of their chunks, where it looks, from the first one's tick to the end of the client's. What another code took of one, a
 * mod's entity or a block it fell on, is put back.
 */
public final class GroundPiles {
    private static Map<ItemEntity, Integer> piles = new IdentityHashMap<>();
    private static final Map<ItemEntity, WorldChunk> HIDDEN = new IdentityHashMap<>();

    private GroundPiles() {
    }

    static void left() {
        piles.clear();
        HIDDEN.clear();
    }

    /** The host's word on how many lie there: as it shows the pile, and once a part of it is gone. */
    public static void told(ItemEntity pile, int count) {
        if (pile.item != null && count > 0) {
            pile.item.size = count;
            piles.put(pile, count);
        }
    }

    /** A mod's block entity is about to tick in this client. */
    public static void hide() {
        if (!HIDDEN.isEmpty()) {
            return;
        }
        for (ItemEntity pile : piles.keySet()) {
            if (pile.inChunk && !pile.removed) {
                WorldChunk chunk = pile.world.getChunkAt(pile.chunkX, pile.chunkZ);
                chunk.removeEntity(pile, pile.chunkY);
                HIDDEN.put(pile, chunk);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void show() {
        HIDDEN.forEach((pile, chunk) -> {
            if (!chunk.entities[pile.chunkY].contains(pile)) {
                chunk.entities[pile.chunkY].add(pile);
            }
        });
        HIDDEN.clear();
    }

    static void tick(MultiplayerWorld world) {
        show();
        Map<ItemEntity, Integer> still = new IdentityHashMap<>();
        piles.forEach((pile, count) -> {
            if (world.getEntity(pile.networkId) != pile || pile.item == null) {
                return;
            }
            still.put(pile, count);
            pile.item.size = count;
            if (pile.removed) {
                pile.removed = false;
                pile.age = 0; // one that lay too long here has the host's time left
                if (!world.entities.contains(pile)) {
                    world.addEntity(pile);
                }
            }
        });
        piles = still;
    }
}
