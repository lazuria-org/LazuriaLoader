package lazuria.mods.wideids;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import lazuria.hooks.b173.Access;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.EventBus;
import lazuria.api.Lifecycle;
import lazuria.api.Mappings;
import lazuria.api.Severity;
import lazuria.api.Side;

/**
 * Wide block ids ({@code ids.extend=on}; off by default, and then this adapter does nothing): block
 * ids up to {@link WideStorage#CAPACITY} on both sides, carried over the network only between
 * peers that both run it ({@link WideWire}). Where the game keeps one byte per block it widens the
 * game's block tables and gives chunks a high byte ({@link WideTransforms}, {@link WideStorage});
 * where the game's tables are wide already it leaves storage to the game. The block-id remap to
 * free Beta ids stays the fallback for packs that fit.
 */
public final class WideIdsAdapter implements Adapter {
    /**
     * The classes that take an item for a block by its number: a dropped item's and a menu slot's drawing, the item in
     * hand, a player's helmet and hand, a mob's hand, and the furnace's fuel.
     */
    static final List<String> ITEMS_AS_BLOCKS = Arrays.asList("net/minecraft/unmapped/C_84615110",
            "net/minecraft/unmapped/C_35412243", "net/minecraft/unmapped/C_34859172",
            "net/minecraft/unmapped/C_96556091", "net/minecraft/unmapped/C_53504297");

    /** Where the game reads a chunk's bytes for a block itself: the world's random tick, and the chunk's heights. */
    static final java.util.Map<String, String[][]> RAW_READS = new TreeMap<>();

    static {
        RAW_READS.put("net/minecraft/unmapped/C_64041439", new String[][] {{"m_82871853", "()V"}});
        RAW_READS.put("net/minecraft/unmapped/C_14917579", new String[][] {{"m_71750474", "()V"}, {"m_55482979", "()V"},
            {"m_05909487", "(III)V"}});
    }

    @Override
    public String id() {
        return "wide-ids";
    }

    @Override
    public int priority() {
        return 50;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        if (!"on".equals(context.environment().property("ids.extend", "off"))) {
            return;
        }
        if (!context.environment().gameVersion().equals("b1.7.3")) {
            throw context.diagnostics().fatal("wide-ids.game", context.environment().gameVersion(),
                    "wide block ids are written for b1.7.3");
        }
        WideWire.diagnostics = context.diagnostics();
        WideWire.packetId = Integer.parseInt(context.environment().property("ids.extend.packet", "208"));
        Mappings m = context.mappings();
        String block = m.mapClass("intermediary", Access.block_table_ref[0]);
        // ids.extend.storage: unset, the loader keeps the high bytes when it widened the game's tables, and a
        // jar-mod that widened them keeps its own; game, the game keeps them; loader, the loader keeps them in the
        // game's chunk class though another mod widened the tables (StationAPI, whose flattened chunks of its own
        // worlds keep their blocks themselves: the launch's resolver plan sets this)
        String storage = context.environment().property("ids.extend.storage", "");
        if (!"game".equals(storage)) {
            tables(context, m, block);
        }
        WideStorage.own |= "loader".equals(storage);
        if (context.environment().side() == Side.CLIENT) {
            numbers(context, m);
        }
        String chunk = m.mapClass("intermediary", Access.chunk_get_ref[0]);
        String[] get = runtime(m, Access.chunk_get_ref);
        String[] set = runtime(m, Access.chunk_set_ref);
        String[] plain = runtime(m, Access.chunk_set_plain_ref);
        String[] fill = runtime(m, Access.chunk_fill_ref);
        String[] light = {runtime(m, Access.chunk_get_metadata_ref)[0], runtime(m, Access.chunk_get_metadata_ref)[1],
            runtime(m, Access.chunk_light_ref)[0], runtime(m, Access.chunk_light_ref)[1], m.mapClass("intermediary", Access.light_type_default_ref[0]), m.mapField("intermediary",
            Access.light_type_default_ref[0], Access.light_type_default_ref[1], Access.light_type_default_ref[2])};
        String[] table = {block, m.mapField("intermediary", Access.block_table_ref[0], Access.block_table_ref[1],
            Access.block_table_ref[2]), m.mapDescriptor("intermediary", Access.block_table_ref[2])};
        context.transforms().register("chunk", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                Collections.singleton(chunk), (name, bytes) -> WideTransforms.chunk(bytes, get, set, plain, fill, light, table));
        TreeMap<String, byte[]> packet = new TreeMap<>();
        packet.put(WideTransforms.PACKET + ".class", WideTransforms.packet(m.mapClass("intermediary",
                Access.packet_read_ref[0]), runtime(m, Access.packet_read_ref), runtime(m, Access.packet_write_ref),
                runtime(m, Access.packet_handle_ref), runtime(m, Access.packet_size_ref)));
        context.classPath().add(context.derive("wide-ids-packet.jar", packet));
        WideWire.regions = new WideRegions(m);
        listen(context.events(), context.environment().side(), WideWire.regions);
        context.diagnostics().log(Severity.INFO, "wide block ids on, side channel packet " + WideWire.packetId);
    }

    /** Widens the game's block tables: the loader then keeps the high bytes ({@link WideStorage#own}). */
    private static void tables(AdapterContext context, Mappings m, String block) {
        Set<String> tables = new HashSet<>(Arrays.asList(block, m.mapClass("intermediary",
                Access.stats_blocks_mined_ref[0])));
        context.transforms().register("tables", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME, tables,
                (name, bytes) -> {
                    byte[] out = WideTransforms.widen(bytes);
                    WideStorage.own |= out != null && name.equals(block);
                    return out;
                });
    }

    /** The client's tables and numbers outside the chunks: fire's chances, the break event, a map's tally. */
    private static void numbers(AdapterContext context, Mappings m) {
        String[] owners = {Access.fire_flammable_ref[0], Access.mining_finish_ref[0], Access.world_renderer_textures_ref[0],
            Access.map_update_ref[0]};
        List<UnaryOperator<byte[]>> rewrites = Arrays.asList(WideTransforms::widen, NumberTransforms::breaks,
                NumberTransforms::broken, NumberTransforms::map);
        for (int i = 0; i < owners.length; i++) {
            UnaryOperator<byte[]> rewrite = rewrites.get(i);
            context.transforms().register("numbers-" + i, ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                    Collections.singleton(m.mapClass("intermediary", owners[i])), (name, bytes) -> rewrite.apply(bytes));
        }
        String chunk = m.mapClass("intermediary", Access.chunk_blocks_ref[0]);
        String blocks = m.mapField("intermediary", Access.chunk_blocks_ref[0], Access.chunk_blocks_ref[1], Access.chunk_blocks_ref[2]);
        for (String owner : RAW_READS.keySet()) {
            Set<String> methods = new HashSet<>();
            for (String[] method : RAW_READS.get(owner)) {
                methods.add(m.mapMethod("intermediary", owner, method[0], method[1]) + method[1]);
            }
            context.transforms().register("reads-" + owner, ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                    Collections.singleton(m.mapClass("intermediary", owner)),
                    (name, bytes) -> NumberTransforms.reads(bytes, chunk, blocks, methods));
        }
        Set<String> items = new HashSet<>();
        for (String owner : ITEMS_AS_BLOCKS) {
            items.add(m.mapClass("intermediary", owner));
        }
        context.transforms().register("items", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME, items,
                (name, bytes) -> NumberTransforms.items(bytes));
    }

    private static void listen(EventBus events, Side side, WideRegions regions) {
        events.on(Lifecycle.INIT, 0, event -> WideWire.register());
        events.on("world.chunk-read", 0, e -> WideStorage.read(e.arg(0), e.arg(1), (Integer) e.arg(2), (Integer) e.arg(3)));
        events.on("world.chunk-loaded", 0, e -> {
            if (e.arg(0) instanceof WideChunk) {
                WideStorage.loaded((WideChunk) e.arg(0));
            }
        });
        events.on("world.chunk-saved", 0, e -> {
            if (e.arg(1) instanceof WideChunk) {
                WideStorage.saved(e.arg(0), (WideChunk) e.arg(1));
            }
        });
        if (side == Side.CLIENT) {
            events.on("net.login-request", 0, e -> WideWire.requested(e.arg(0)));
            events.on("net.block-id", 0, e -> e.result(WideWire.arrived((Integer) e.arg(2), (Integer) e.arg(3), (Integer) e.arg(4),
                    (Integer) e.arg(0))));
            // StationAPI's own chunk on a guest keeps full ids itself: the stationapi adapter asks for them
            events.on("wide-ids.arriving", 0, e -> e.result(WideWire.arrived((Integer) e.arg(0), (Integer) e.arg(1),
                    (Integer) e.arg(2), (Integer) e.arg(3))));
            events.on("wide-ids.waiting", 0, e -> e.result(WideWire.latest().values()));
            events.on("net.chunk-received", 0, e -> {
                regions.clearStale(e.arg(0), e.arg(1));
                WideWire.applyPending(e.arg(0));
            });
            for (String received : new String[] {"net.block-received", "net.blocks-received"}) {
                events.on(received, 0, e -> WideWire.applyPending(e.arg(0)));
            }
            events.on("world.chunk-unpacked", 0, e -> {
                if (e.arg(0) instanceof WideChunk) {
                    WideStorage.clear((WideChunk) e.arg(0), (Integer) e.arg(1), (Integer) e.arg(2), (Integer) e.arg(3),
                            (Integer) e.arg(4), (Integer) e.arg(5), (Integer) e.arg(6));
                }
            });
            return;
        }
        events.on("net.login-accept", 0, e -> WideWire.accepted(e.arg(0), e.arg(1)));
        events.on("player.login", 100, e -> WideWire.joined(e.arg(0)));
        events.on("net.packet-sending", 0, e -> WideWire.sending(e.arg(0), e.arg(1)));
    }

    private static String[] runtime(Mappings m, String[] ref) {
        return new String[] {m.mapMethod("intermediary", ref[0], ref[1], ref[2]), m.mapDescriptor("intermediary", ref[2])};
    }
}
