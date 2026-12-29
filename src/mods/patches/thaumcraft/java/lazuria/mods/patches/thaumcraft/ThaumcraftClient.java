package lazuria.mods.patches.thaumcraft;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import lazuria.api.AdapterContext;
import lazuria.core.Hooks;
import lazuria.mods.patches.GuestMessages;

/**
 * Thaumcraft on a guest's client: the part of its tick that is the player's own, which the mod leaves out in a network's
 * world ({@link ThaumcraftCode} calls {@link #tick} there). The boots move the player, the detector's and the carpet's
 * gauges are drawn, from the aura, the places and the research the host tells of ({@link ThaumcraftGuestsPatch}). Its
 * worn things mend on the host.
 */
public final class ThaumcraftClient {
    private static final String EVENTS = "thaumcraft.ThaumCraftEvents";
    private static final String AURA = "thaumcraft.SIAuraChunk";
    private static final String PLACE = "thaumcraft.SISpecialTile";
    private static final String API = "thaumcraft.api.ThaumCraftApi";
    private static final int CHARGE = 600;
    private static volatile boolean joined;
    private static long next;
    private static boolean rose;
    private static boolean begun;
    /** The runes read in the host's world, three rows; each world this client is given has none of its own. */
    private static byte[][] runes;

    private ThaumcraftClient() {
    }

    static void listen(AdapterContext context) {
        context.events().on("hosting.payload", -10, e -> {
            if (e.arg(1) == null && Thaumcraft.CHANNEL.equals(e.arg(2))) {
                try {
                    told(new DataInputStream(new ByteArrayInputStream((byte[]) e.arg(3))));
                } catch (IOException error) {
                    throw new IllegalStateException("the host's word of Thaumcraft", error);
                }
                e.result(Boolean.TRUE);
            }
        });
        context.events().on("world.sound", -10, e -> {
            if (ThaumcraftSights.shown() != null) {
                e.result(Boolean.TRUE);
            }
        });
        context.events().on("hosting.connected", -10, e -> {
            if (e.arg(1) == null) {
                joined = true;
                begin();
            }
        });
        context.events().on("hosting.disconnected", 10, e -> joined &= e.arg(1) != null);
    }

    /** Whether this client is a guest: the host keeps the mod's files. */
    public static boolean joined() {
        return joined;
    }

    /** Another world's aura, places and research are not this host's; none is read from a file here. */
    private static void begin() {
        for (String loaded : new String[] {"loadedAuras", "loadedSpecialTiles", "loadedResearch"}) {
            Thaumcraft.set(Thaumcraft.MOD, loaded, null, true);
        }
        Thaumcraft.set(Thaumcraft.MOD, "AuraHM", null, new java.util.HashMap<Object, Object>());
        Thaumcraft.set(Thaumcraft.MOD, "SpecialTileHM", null, new java.util.HashMap<Object, Object>());
        Thaumcraft.set(API, "Research", null, new java.util.ArrayList<Object>());
        Thaumcraft.set(Thaumcraft.MOD, "currentAura", null, null);
        runes = null;
        begun = true;
    }

    @SuppressWarnings("unchecked")
    private static void told(DataInputStream in) throws IOException {
        int kind = in.readByte();
        if (kind == Thaumcraft.AURA) {
            Object aura = blank(AURA);
            int x = in.readInt();
            int z = in.readInt();
            byte dimension = in.readByte();
            Thaumcraft.set(AURA, "x", aura, x);
            Thaumcraft.set(AURA, "z", aura, z);
            Thaumcraft.set(AURA, "dimension", aura, dimension);
            for (String number : ThaumcraftGuestsPatch.AURA_NUMBERS) {
                Thaumcraft.set(AURA, number, aura, in.readShort());
            }
            ((Map<Object, Object>) Thaumcraft.get(Thaumcraft.MOD, "AuraHM", null)).put(Arrays.asList(x, z, dimension), aura);
            Thaumcraft.set(Thaumcraft.MOD, "currentAura", null, aura);
        } else if (kind == Thaumcraft.PLACES) {
            Map<Object, Object> places = new java.util.HashMap<>();
            for (int i = in.readInt(); i > 0; i--) {
                Object place = blank(PLACE);
                Object[] at = {in.readInt(), in.readInt(), in.readInt()};
                Object[] marks = {in.readByte(), in.readByte(), in.readByte()};
                for (int a = 0; a < 3; a++) {
                    Thaumcraft.set(PLACE, new String[] {"x", "y", "z"}[a], place, at[a]);
                    Thaumcraft.set(PLACE, ThaumcraftGuestsPatch.PLACE_MARKS[a], place, marks[a]);
                }
                places.put(Arrays.asList(at[0], at[1], at[2], marks[1], marks[2]), place);
            }
            Thaumcraft.set(Thaumcraft.MOD, "SpecialTileHM", null, places);
        } else if (kind == Thaumcraft.RESEARCH) {
            List<Object> known = (List<Object>) Thaumcraft.get(API, "Research", null);
            for (int i = in.readInt(); i > 0; i--) {
                Object project = in.readInt();
                if (!known.contains(project)) {
                    Thaumcraft.call(API, "activateProjectRecipe", null, project);
                    known.add(project);
                }
            }
        } else if (kind == Thaumcraft.USES) {
            ThaumcraftSights.told(in);
        } else if (kind == Thaumcraft.RUNES) {
            byte[][] three = new byte[3][];
            for (int i = 0; i < 3; i++) {
                three[i] = new byte[in.readInt()];
                in.readFully(three[i]);
            }
            runes = three;
        }
    }

    /** The crystal ball looks into what is kept with the world: the one this client is in now has what the host told. */
    private static void read(Object world) {
        Object kept = runes == null ? null : Thaumcraft.bridge("saved", world, GuestMessages.type(Thaumcraft.READ), Thaumcraft.READ_AS);
        if (runes == null || kept != null && Thaumcraft.get(Thaumcraft.READ, Thaumcraft.THREE[0], kept) == runes[0]) {
            return;
        }
        try {
            kept = GuestMessages.type(Thaumcraft.READ).getConstructor(String.class).newInstance(Thaumcraft.READ_AS);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
        for (int i = 0; i < 3; i++) {
            Thaumcraft.set(Thaumcraft.READ, Thaumcraft.THREE[i], kept, runes[i]);
        }
        Thaumcraft.bridge("save", world, Thaumcraft.READ_AS, kept);
    }

    private static Object blank(String type) {
        try {
            return GuestMessages.type(type).getConstructor().newInstance();
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    /** In place of the mod's test for a network's world, at each frame as the mod's own tick; answers the test. */
    public static boolean tick(boolean network, Object mod) {
        Object[] here = network && joined ? (Object[]) Thaumcraft.bridge("here") : null;
        if (here == null || here[0] == null || here[1] == null) {
            return network;
        }
        if (begun) { // the host may have told it all before this client forgot what another world knew
            begun = false;
            Hooks.fire("hosting.payload-send", Thaumcraft.CHANNEL, new byte[] {Thaumcraft.BEGUN});
        }
        read(here[0]);
        Object events = Thaumcraft.get(Thaumcraft.MOD, "events", mod);
        if (System.currentTimeMillis() >= next) {
            next = System.currentTimeMillis() + 1000;
            Thaumcraft.set(Thaumcraft.MOD, "inventory", null, Thaumcraft.call(EVENTS, "checkInventory", events, here));
        }
        short[] carried = (short[]) Thaumcraft.get(Thaumcraft.MOD, "inventory", null);
        ThaumcraftGuestsPatch.riding(here[1]);
        int rest = (Integer) Thaumcraft.get(EVENTS, "stompCooldown", events);
        Thaumcraft.call(EVENTS, "handleBoots", events, here[1], carried);
        if ((Integer) Thaumcraft.get(EVENTS, "stompCooldown", events) > rest) {
            Hooks.fire("hosting.payload-send", Thaumcraft.CHANNEL, new byte[] {Thaumcraft.STAMP});
        }
        boolean rises = (Boolean) Thaumcraft.get(Thaumcraft.MOD, "carpetMounted", null)
                && (Boolean) Thaumcraft.bridge("jumps", here[1]);
        if (rises != rose) {
            rose = rises;
            Hooks.fire("hosting.payload-send", Thaumcraft.CHANNEL, new byte[] {Thaumcraft.RISE, (byte) (rises ? 1 : 0)});
        }
        Thaumcraft.set(EVENTS, "repairTimer", null, Long.MAX_VALUE);
        Thaumcraft.call(EVENTS, "handleEnchants", null, here);
        gauges(mod, carried);
        int shown = (Integer) Thaumcraft.get(Thaumcraft.MOD, "showLoadedChunks", null);
        Thaumcraft.set(Thaumcraft.MOD, "showLoadedChunks", null, Math.max(0, shown - 1));
        return true;
    }

    /** Before a portal draws its far side: the mod's own renderer has the world the game plays. */
    public static void view() {
        Thaumcraft.bridge("view", Thaumcraft.get(Thaumcraft.MOD, "RG", null));
    }

    private static void gauges(Object mod, short[] carried) {
        if (!(Boolean) Thaumcraft.bridge("gauges")) {
            return;
        }
        Object aura = Thaumcraft.get(Thaumcraft.MOD, "currentAura", null);
        if (carried[0] != -1 && aura != null) {
            Thaumcraft.call("thaumcraft.GuiVisDetector", "render", Thaumcraft.get(Thaumcraft.MOD, "GUIDetector", mod),
                    (int) carried[0], aura, carried[2] == 1);
        }
        if ((Boolean) Thaumcraft.get(Thaumcraft.MOD, "carpetMounted", null)) {
            Thaumcraft.call("thaumcraft.GuiCarpet", "render", Thaumcraft.get(Thaumcraft.MOD, "GUICarpet", mod),
                    CHARGE - (Integer) Thaumcraft.get(Thaumcraft.MOD, "carpetEndurance", null));
        }
    }
}
