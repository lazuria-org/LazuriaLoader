package lazuria.mods.patches.thaumcraft;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import lazuria.api.AdapterContext;
import lazuria.core.Hooks;
import lazuria.mods.patches.GuestMessages;
import lazuria.mods.patches.GuestTickPatch;

/**
 * Thaumcraft 2.1.6d for Minecraft 1.2.5 on a host. It was made for one player: its tick looks after the game's own
 * player alone, and a guest's client, whose world is a network's, did nothing of it. A guest's boots did not leap, its
 * goggles and detectors showed no aura, its mask hurt nobody and its enchanted tools did not mend. The host gives each
 * guest a turn of that tick, with the mod's notes about its player kept apart for each ({@link ThaumcraftNotes}); the
 * guest's client moves its own player and draws its gauges ({@link ThaumcraftClient}), from what the host tells it: the
 * aura where it stands, the places the mod lists (portals and monoliths) and what the world knows, its seals' runes too. Research is the
 * world's in this mod, saved with it, and an infuser asks for no player: every guest reads and uses it.
 */
public final class ThaumcraftGuestsPatch extends GuestTickPatch {
    private static final String SHA256 = "a6aa6cf8ea6b633ece8a8227b07a176c80199ecb403d886f398f6de9d769768c";
    private static final String EVENTS = "thaumcraft.ThaumCraftEvents";
    private static final String AURA = "thaumcraft.SIAuraChunk";
    private static final String PLACE = "thaumcraft.SISpecialTile";
    static final String[] AURA_NUMBERS = {"vis", "taint", "previousVis", "previousTaint", "goodVibes", "badVibes", "boost"};
    static final String[] PLACE_MARKS = {"rune", "dimension", "type"};
    private static final int METEOR = 2;
    private static final int MASK = 4;
    /** A stamp's rest in the mod is 50 ticks: one told sooner is no stamp of the mod's client. */
    private static final int REST = 45;
    private final ThaumcraftNotes notes = new ThaumcraftNotes();
    private final Map<Object, Told> told = Collections.synchronizedMap(new WeakHashMap<>());

    /** What a guest was last told, and its own count of ticks. */
    private static final class Told {
        private final byte[][] last = new byte[4][];
        private int ticks;
        private int stamped = -REST;
    }

    @Override
    public String id() {
        return "mod-patch.thaumcraft-guests";
    }

    @Override
    protected Map<String, String> targets() {
        return Collections.emptyMap(); // the archive is matched whole, before its translation
    }

    @Override
    protected String version() {
        return "Thaumcraft 2.1.6d";
    }

    @Override
    public void configure(AdapterContext context) {
        if (!GuestMessages.plays(context, SHA256)) {
            return;
        }
        super.configure(context);
        ThaumcraftCode.patch(context);
        ThaumcraftTaint.patch(context);
        ThaumcraftClient.listen(context);
        GuestMessages.on(context, Thaumcraft.CHANNEL, (player, in) -> {
            int kind = in.readByte();
            if (kind == Thaumcraft.STAMP) {
                stamp(player);
            } else if (kind == Thaumcraft.RISE) { // the carpet asks its rider's jump key
                Thaumcraft.bridge("jump", player, in.readByte() == 1);
            } else if (kind == Thaumcraft.BEGUN) {
                Arrays.fill(told.computeIfAbsent(player, key -> new Told()).last, null);
            }
        });
    }

    @Override
    protected void bind(ClassLoader game) throws ReflectiveOperationException {
        if (Thaumcraft.mod() == null) {
            throw new ClassNotFoundException(Thaumcraft.MOD + " is not among the loaded mods");
        }
    }

    @Override
    protected void guestTick(Object player, Object minecraft) {
        Told of = told.computeIfAbsent(player, key -> new Told());
        Object[] here = (Object[]) Thaumcraft.bridge("here");
        Object events = Thaumcraft.get(Thaumcraft.MOD, "events", Thaumcraft.mod());
        notes.turn(player, () -> {
            Thaumcraft.call(EVENTS, "pollAura", events, here);
            if (of.ticks % 20 == 0) {
                Thaumcraft.set(Thaumcraft.MOD, "inventory", null, Thaumcraft.call(EVENTS, "checkInventory", events, here));
                if (wearing(MASK) > 0) {
                    Thaumcraft.call("thaumcraft.arcana.ItemMaskCruelty", "handleMask", null, here);
                }
            }
            riding(player);
            Thaumcraft.bridge("turn", player, false, (Runnable) () -> {
                Thaumcraft.call(EVENTS, "handleBoots", events, player, Thaumcraft.get(Thaumcraft.MOD, "inventory", null));
                Thaumcraft.call(EVENTS, "handleEnchants", null, here);
            });
            if (of.ticks++ % 10 == 0) {
                tell(player, of);
            }
        });
    }

    private static short wearing(int what) {
        return ((short[]) Thaumcraft.get(Thaumcraft.MOD, "inventory", null))[what];
    }

    /** The mod asks of any carpet in the world whether somebody rides it; what counts is this player's own. */
    static void riding(Object player) {
        Thaumcraft.set(Thaumcraft.MOD, "carpetMounted", null, Thaumcraft.bridge("rides", player,
                GuestMessages.type("thaumcraft.arcana.EntityCarpet")));
    }

    /** The guest's client came down in boots of the meteor: the host's own stamp hurts and burns what stands there. */
    private void stamp(Object player) {
        Told of = told.computeIfAbsent(player, key -> new Told());
        if (of.ticks - of.stamped < REST) {
            return;
        }
        Object[] here = (Object[]) Thaumcraft.bridge("here");
        Object events = Thaumcraft.get(Thaumcraft.MOD, "events", Thaumcraft.mod());
        notes.turn(player, () -> {
            Object carries = Thaumcraft.call(EVENTS, "checkInventory", events, here);
            if (((short[]) carries)[1] != METEOR) {
                return;
            }
            of.stamped = of.ticks;
            Thaumcraft.set(EVENTS, "startedJump", events, true);
            Thaumcraft.set(EVENTS, "prevOnGround", events, false);
            Thaumcraft.set(EVENTS, "stompCooldown", events, 0);
            Thaumcraft.set(EVENTS, "fallCount", events, 9.0f); // the mod asks for a fall of three blocks, less a third here
            Thaumcraft.bridge("turn", player, true, (Runnable) () ->
                    Thaumcraft.call(EVENTS, "handleBoots", events, player, carries));
        });
    }

    private static void tell(Object player, Told of) {
        try {
            byte[][] now = {aura(), of.ticks % 20 == 1 ? places() : null, of.ticks % 20 == 1 ? research() : null,
                of.ticks % 20 == 1 ? runes() : null};
            for (int kind = 0; kind < now.length; kind++) {
                if (now[kind] != null && !Arrays.equals(now[kind], of.last[kind])) {
                    of.last[kind] = now[kind];
                    Hooks.fire("hosting.payload-near", player, 0, 0, Thaumcraft.CHANNEL, now[kind]);
                }
            }
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
    }

    private static byte[] aura() throws IOException {
        Object aura = Thaumcraft.get(Thaumcraft.MOD, "currentAura", null);
        if (aura == null) {
            return null;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(Thaumcraft.AURA);
        out.writeInt((Integer) Thaumcraft.get(AURA, "x", aura));
        out.writeInt((Integer) Thaumcraft.get(AURA, "z", aura));
        out.writeByte((Byte) Thaumcraft.get(AURA, "dimension", aura));
        for (String number : AURA_NUMBERS) {
            out.writeShort((Short) Thaumcraft.get(AURA, number, aura));
        }
        return bytes.toByteArray();
    }

    private static byte[] places() throws IOException {
        Collection<?> places = ((Map<?, ?>) Thaumcraft.get(Thaumcraft.MOD, "SpecialTileHM", null)).values();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(Thaumcraft.PLACES);
        out.writeInt(places.size());
        for (Object place : places) {
            for (String at : new String[] {"x", "y", "z"}) {
                out.writeInt((Integer) Thaumcraft.get(PLACE, at, place));
            }
            for (String mark : PLACE_MARKS) {
                out.writeByte((Byte) Thaumcraft.get(PLACE, mark, place));
            }
        }
        return bytes.toByteArray();
    }

    private static byte[] research() throws IOException {
        List<?> known = (List<?>) Thaumcraft.get("thaumcraft.api.ThaumCraftApi", "Research", null);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(Thaumcraft.RESEARCH);
        out.writeInt(known.size());
        for (Object project : known) {
            out.writeInt((Integer) project);
        }
        return bytes.toByteArray();
    }

    /** Null while no crystal ball was ever used in this world. */
    private static byte[] runes() throws IOException {
        Object read = Thaumcraft.bridge("saved", ((Object[]) Thaumcraft.bridge("here"))[0], GuestMessages.type(Thaumcraft.READ),
                Thaumcraft.READ_AS);
        if (read == null) {
            return null;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(Thaumcraft.RUNES);
        for (String rune : Thaumcraft.THREE) {
            byte[] each = (byte[]) Thaumcraft.get(Thaumcraft.READ, rune, read);
            out.writeInt(each.length);
            out.write(each);
        }
        return bytes.toByteArray();
    }
}
