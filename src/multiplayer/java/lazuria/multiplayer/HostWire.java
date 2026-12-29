package lazuria.multiplayer;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import lazuria.core.net.SideFrame;
import lazuria.multiplayer.rules.FieldValues;

/**
 * The host side channel's messages, as bytes: the one writer and reader of every kind, so the host,
 * the guest and the formats ({@code src/multiplayer/formats/host-*.format}) cannot drift apart. Each payload is
 * a {@link SideFrame}; the game-linked half wraps it in its packet ({@code host.packet}, 209) and
 * dispatches on the kind. A place is {@code int x, short y, int z}; save data is length-prefixed NBT.
 */
public final class HostWire {
    /** The id tables, first message on every connection ({@code host-hello.format}). */
    public static final int HELLO = 0;
    /** A block entity's save data ({@code host-block-entity.format}). */
    public static final int BLOCK_ENTITY = 1;
    /** An entity the original protocol has no spawn packet for, by its save data ({@code host-spawn.format}). */
    public static final int SPAWN = 2;
    /** The window id of a menu a mod opened, and the action that opened it ({@code host-menu.format}). */
    public static final int MENU = 3;
    /** A positional sound of the host's world ({@code host-sound.format}). */
    public static final int SOUND = 4;
    /** A block whose block entity's state changed ({@code host-redraw.format}). */
    public static final int REDRAW = 5;
    /** A block entity's changed plain fields ({@code host-fields.format}). */
    public static final int FIELDS = 6;
    /**
     * Either way: a mod's custom payload, its channel and data ({@code host-payload.format}),
     * only on a connection whose plan has the same 1.2.5 mod set on both sides, or that asked for it.
     */
    public static final int PAYLOAD = 7;
    /** The StationAPI block states of the block packet before it that are not the default ({@code host-states.format}). */
    public static final int STATES = 8;
    /** A menu's number that does not fit the original packet's short ({@code host-menu-data.format}). */
    public static final int MENU_DATA = 9;
    /** Host to guest: the data a menu's stacks carry ({@code host-stack-data.format}). */
    public static final int STACK_DATA = 10;
    /** The changed plain fields of a mod's entity it never registered ({@code host-entity-fields.format}). */
    public static final int ENTITY_FIELDS = 11;
    /** Host to guest: who is online ({@code host-roster.format}). */
    public static final int ROSTER = 12;
    /** Guest to host: the menu class the guest's client has open ({@code host-declare.format}). */
    public static final int DECLARE = 16;
    /** The hello's version; a guest refuses any other. */
    /** Guest to host: a click, a key or the closing of a mod's screen ({@code host-screen.format}). */
    public static final int SCREEN = 17;
    public static final int VERSION = 1;

    /** A LAN announcement as a joining client reads it: group 1 the text, group 2 the port ({@code lan-announce.format}). */
    public static final java.util.regex.Pattern ANNOUNCEMENT =
            java.util.regex.Pattern.compile("\\[MOTD\\](.*)\\[/MOTD\\]\\[AD\\](\\d+)\\[/AD\\]");

    private HostWire() {
    }

    /** The LAN announcement a host sends every 1.5 s, in the format later games' LAN lists read. */
    public static String announcement(String motd, int port) {
        return "[MOTD]" + motd + "[/MOTD][AD]" + port + "[/AD]";
    }

    /** The names, a comma and a space between two, and the host's places. */
    public static byte[] roster(String names, int places) throws IOException {
        return SideFrame.deflate(ROSTER, out -> {
            SideFrame.writeBytes(out, names.getBytes(StandardCharsets.UTF_8));
            out.writeInt(places);
        });
    }

    public static String readRoster(DataInputStream in) throws IOException {
        return new String(SideFrame.readBytes(in, "who is online"), StandardCharsets.UTF_8);
    }

    public static byte[] hello(String registry) throws IOException {
        return SideFrame.deflate(HELLO, out -> {
            out.writeInt(VERSION);
            SideFrame.writeBytes(out, registry.getBytes(StandardCharsets.UTF_8));
        });
    }

    /** The host's id tables, after the kind byte; another version fails closed. */
    public static String readHello(DataInputStream in) throws IOException {
        int version = in.readInt();
        if (version != VERSION) {
            throw new IOException("host side channel version " + version + ", this client reads " + VERSION);
        }
        return new String(SideFrame.readBytes(in, "id tables"), StandardCharsets.UTF_8);
    }

    public static byte[] blockEntity(int x, int y, int z, byte[] nbt) throws IOException {
        return SideFrame.deflate(BLOCK_ENTITY, out -> {
            writePlace(out, x, y, z);
            SideFrame.writeBytes(out, nbt);
        });
    }

    public static byte[] spawn(int id, byte[] nbt) throws IOException {
        return entity(SPAWN, id, nbt);
    }

    public static byte[] entityFields(int id, byte[] nbt) throws IOException {
        return entity(ENTITY_FIELDS, id, nbt);
    }

    private static byte[] entity(int kind, int id, byte[] nbt) throws IOException {
        return SideFrame.deflate(kind, out -> {
            out.writeInt(id);
            SideFrame.writeBytes(out, nbt);
        });
    }

    /**
     * {@code use}: kind, then three ints (a block's place, an item slot, an entity id, or zeros); {@code forge}: the
     * Forge 1.2.5 menu the host opened ({mod class, id, x, y, z}), or null (an empty mod name).
     */
    public static byte[] menu(int windowId, String menuClass, int[] use, Object[] forge) throws IOException {
        return SideFrame.deflate(MENU, out -> {
            out.writeInt(windowId);
            out.writeUTF(menuClass);
            for (int i = 0; i < 4; i++) {
                out.writeInt(use[i]);
            }
            out.writeUTF(forge == null ? "" : (String) forge[0]);
            for (int i = 1; i < 5; i++) {
                out.writeInt(forge == null ? 0 : (Integer) forge[i]);
            }
        });
    }

    /** A menu message after the kind byte. */
    public static final class Menu {
        public final int windowId;
        public final String menuClass;
        public final int[] use;
        /** The Forge menu's mod class ({@code ""}: none), then its id and place. */
        public final String forgeMod;
        public final int[] forge;

        public Menu(DataInputStream in) throws IOException {
            windowId = in.readInt();
            menuClass = in.readUTF();
            use = new int[] {in.readInt(), in.readInt(), in.readInt(), in.readInt()};
            forgeMod = in.readUTF();
            forge = new int[] {in.readInt(), in.readInt(), in.readInt(), in.readInt()};
        }
    }

    /** A sound at a place, its coordinates in eighths of a block (floored). */
    public static byte[] sound(String name, double x, double y, double z, float volume, float pitch)
            throws IOException {
        return SideFrame.deflate(SOUND, out -> {
            out.writeUTF(name);
            out.writeInt((int) Math.floor(x * 8.0));
            out.writeInt((int) Math.floor(y * 8.0));
            out.writeInt((int) Math.floor(z * 8.0));
            out.writeFloat(volume);
            out.writeFloat(pitch);
        });
    }

    /** A sound message after the kind byte, its place back in blocks. */
    public static final class Sound {
        public final String name;
        public final double x;
        public final double y;
        public final double z;
        public final float volume;
        public final float pitch;

        public Sound(DataInputStream in) throws IOException {
            name = in.readUTF();
            x = in.readInt() / 8.0;
            y = in.readInt() / 8.0;
            z = in.readInt() / 8.0;
            volume = in.readFloat();
            pitch = in.readFloat();
        }
    }

    public static byte[] redraw(int x, int y, int z) throws IOException {
        return SideFrame.deflate(REDRAW, out -> writePlace(out, x, y, z));
    }

    /** A menu's number after the kind byte: the window, the number's id and its whole value. */
    public static void writeMenuData(DataOutputStream out, int window, int id, int value) throws IOException {
        out.writeInt(window);
        out.writeInt(id);
        out.writeInt(value);
    }

    /** The fields message's head; {@code count} pairs of {@code short index} and a {@link FieldValues} value follow. */
    /** {@code numbers}: the input's number, its three (a click's place and button, a key's character and number) and the screen's size. */
    public static void writeScreenInput(DataOutputStream out, String screenClass, int kind, int[] numbers)
            throws IOException {
        out.writeUTF(screenClass);
        out.writeByte(kind);
        for (int number : numbers) {
            out.writeInt(number);
        }
    }

    /** A screen input message after the kind byte. */
    public static final class ScreenInput {
        public final String screenClass;
        public final int kind;
        public final int number;
        public final int a;
        public final int b;
        public final int c;
        public final int width;
        public final int height;

        public ScreenInput(DataInputStream in) throws IOException {
            screenClass = in.readUTF();
            kind = in.readUnsignedByte();
            number = in.readInt();
            a = in.readInt();
            b = in.readInt();
            c = in.readInt();
            width = in.readInt();
            height = in.readInt();
        }
    }

    /** The save data of the stacks in {@code slots} of a window (-1: the cursor, slot -1). */
    public static void writeStackData(DataOutputStream out, int window, java.util.Map<Integer, byte[]> slots)
            throws IOException {
        out.writeInt(window);
        out.writeInt(slots.size());
        for (java.util.Map.Entry<Integer, byte[]> slot : slots.entrySet()) {
            out.writeInt(slot.getKey());
            SideFrame.writeBytes(out, slot.getValue());
        }
    }

    /** The slots of a stack data message after its window. */
    public static java.util.Map<Integer, byte[]> readStackData(DataInputStream in) throws IOException {
        java.util.Map<Integer, byte[]> slots = new java.util.LinkedHashMap<>();
        for (int left = in.readInt(); left > 0; left--) {
            slots.put(in.readInt(), readNbt(in));
        }
        return slots;
    }

    public static void writeFieldsHead(DataOutputStream out, int x, int y, int z, String type, int count)
            throws IOException {
        writePlace(out, x, y, z);
        out.writeUTF(type);
        out.writeShort(count);
    }

    public static byte[] declare(int windowId, String menuClass, int slots) throws IOException {
        return SideFrame.deflate(DECLARE, out -> {
            out.writeInt(windowId);
            out.writeUTF(menuClass);
            out.writeInt(slots);
        });
    }

    /** A declare message after the kind byte. */
    public static final class Declare {
        public final int windowId;
        public final String menuClass;
        public final int slots;

        public Declare(DataInputStream in) throws IOException {
            windowId = in.readInt();
            menuClass = in.readUTF();
            slots = in.readInt();
        }
    }

    /** A channel of 1 to 16 characters and at most 32767 bytes, as 1.2.5's custom payload packet has. */
    public static byte[] payload(String channel, byte[] data) throws IOException {
        checkPayload(channel, data);
        return SideFrame.deflate(PAYLOAD, out -> {
            out.writeUTF(channel);
            SideFrame.writeBytes(out, data);
        });
    }

    /** A payload message after the kind byte; one {@link #payload} would refuse fails. */
    public static final class Payload {
        public final String channel;
        public final byte[] data;

        public Payload(DataInputStream in) throws IOException {
            channel = in.readUTF();
            data = SideFrame.readBytes(in, "custom payload", Short.MAX_VALUE);
            checkPayload(channel, data);
        }
    }

    private static void checkPayload(String channel, byte[] data) throws IOException {
        if (channel.isEmpty() || channel.length() > 16 || data.length > Short.MAX_VALUE) {
            throw new IOException("custom payload on channel '" + channel + "' of " + data.length + " bytes");
        }
    }

    public static void writePlace(DataOutputStream out, int x, int y, int z) throws IOException {
        out.writeInt(x);
        out.writeShort(y);
        out.writeInt(z);
    }

    /** A place: {@code int x, short y, int z}. */
    public static int[] readPlace(DataInputStream in) throws IOException {
        return new int[] {in.readInt(), in.readShort(), in.readInt()};
    }

    /** Length-prefixed save data (NBT), at most {@link SideFrame#MAX} bytes. */
    public static byte[] readNbt(DataInputStream in) throws IOException {
        return SideFrame.readBytes(in, "nbt");
    }
}
