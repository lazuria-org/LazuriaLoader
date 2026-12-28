package lazuria.tests.accept.guest.together;

import java.lang.reflect.Field;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.nbt.NbtCompound;

/** One value of what a block entity saves, as a mod keeps it: {@code b:mode} a byte, {@code a:cols} a byte array. */
final class Saved {
    private Saved() {
    }

    static String value(BlockEntity entity, String key) {
        if (entity == null) {
            return "none";
        }
        NbtCompound data = new NbtCompound();
        entity.writeNbt(data);
        String name = key.substring(2);
        if (key.charAt(0) == 'b') {
            return String.valueOf(data.getByte(name));
        }
        StringBuilder hex = new StringBuilder();
        for (byte each : data.getByteArray(name)) {
            hex.append(Character.forDigit(each >> 4 & 15, 16)).append(Character.forDigit(each & 15, 16));
        }
        return hex.toString();
    }

    /** The block entity a mod's open screen draws from, which need not be the one the world holds now; null for none. */
    static BlockEntity drawn(Screen screen) {
        for (Class<?> type = screen == null ? null : screen.getClass(); type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                field.setAccessible(true);
                try {
                    Object held = field.get(screen);
                    if (held instanceof BlockEntity) {
                        return (BlockEntity) held;
                    }
                } catch (IllegalAccessException error) {
                    throw new IllegalStateException(error);
                }
            }
        }
        return null;
    }

    /** The newest three lines of the chat, newest first. */
    static String chat(net.minecraft.client.gui.GameGui gui) {
        for (java.lang.reflect.Field field : net.minecraft.client.gui.GameGui.class.getDeclaredFields()) {
            if (field.getType() == java.util.List.class) {
                try {
                    field.setAccessible(true);
                    return ((java.util.List<?>) field.get(gui)).stream().limit(3)
                            .map(line -> ((net.minecraft.client.gui.ChatMessage) line).text)
                            .collect(java.util.stream.Collectors.joining(" | "));
                } catch (IllegalAccessException unread) {
                    return "unread: " + unread;
                }
            }
        }
        return "";
    }

    /** The slots of a store, "none" for a block entity that is none, and what it throws when it cannot say. */
    static String size(net.minecraft.block.entity.BlockEntity entity) {
        if (!(entity instanceof net.minecraft.inventory.Inventory)) {
            return "none";
        }
        try {
            return String.valueOf(((net.minecraft.inventory.Inventory) entity).getSize());
        } catch (RuntimeException | LinkageError error) {
            return error.toString().replace('\n', ' ');
        }
    }

    /** The blueprints a library's screen lists, by their files' names. */
    static String library(Object screen) {
        StringBuilder out = new StringBuilder();
        try {
            if (screen != null && screen.getClass().getSimpleName().equals("GuiBlueprintLibrary")) {
                java.lang.reflect.Field held = screen.getClass().getDeclaredField("container");
                held.setAccessible(true);
                Object menu = held.get(screen);
                java.lang.reflect.Field list = menu.getClass().getDeclaredField("contents");
                list.setAccessible(true);
                for (Object each : (java.util.List<?>) list.get(menu)) {
                    out.append(((java.io.File) each.getClass().getField("file").get(each)).getName()).append(' ');
                }
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
        return out.toString();
    }
}
