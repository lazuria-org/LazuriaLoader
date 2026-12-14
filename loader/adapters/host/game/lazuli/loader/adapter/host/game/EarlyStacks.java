package lazuli.loader.adapter.host.game;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import lazuli.loader.hooks.b173.Access;
import net.minecraft.client.network.handler.ClientNetworkHandler;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.Packet;

/**
 * Rule {@code ids.host-numbered-stacks} (loader/docs/HOST_CONTRACT.md): the item stacks a guest read from the host
 * keep the host's numbers. The client's reader thread builds a packet's item stacks when it reads the packet, and the
 * game handles the packet later; the host's id tables arrive first, but the inventory read right behind them is
 * already built when the tables are handled. Taking the host's numbering (StationAPI's remap) renumbers every item
 * stack the process holds from its own numbers to the host's, those too, which were the host's already: a guest's
 * StationAPI items numbered apart in the two processes (Microblocks') came back as other items, each rejoin another.
 * The stacks held by packets read but not handled yet keep the numbers they were read with.
 */
final class EarlyStacks {
    private EarlyStacks() {
    }

    /**
     * Takes the host's numbering ({@code take}'s result is returned) with the stacks read already kept as read. The
     * read queue is a synchronized list, which locks on itself: the reader thread waits to add a packet while the
     * stacks are taken from the queue and renumbered, so none is added halfway (a guest stopped on a
     * {@code ConcurrentModificationException} when the inventory arrived right then).
     */
    static Object kept(ClientNetworkHandler client, java.util.function.Supplier<Object> take) {
        Object connection = Access.client_handler_connection(client);
        List<?> queue = connection == null ? null : (List<?>) Access.connection_read_queue(connection);
        if (queue == null) {
            return take.get();
        }
        synchronized (queue) {
            Map<ItemStack, Integer> early = readNotHandled(queue);
            Object result = take.get();
            restore(early);
            return result;
        }
    }

    /** The item stacks the packets read but not handled yet hold, with their numbers now; the queue's lock held. */
    private static Map<ItemStack, Integer> readNotHandled(List<?> queue) {
        Map<ItemStack, Integer> out = new IdentityHashMap<>();
        for (Object packet : queue) {
            collect(packet, out);
        }
        return out;
    }

    /** Gives each stack back the number it had. */
    private static void restore(Map<ItemStack, Integer> numbers) {
        for (Map.Entry<ItemStack, Integer> e : numbers.entrySet()) {
            e.getKey().id = e.getValue();
        }
    }

    /** The packet's own item stack fields and item stack array fields. */
    private static void collect(Object packet, Map<ItemStack, Integer> out) {
        for (Class<?> c = packet.getClass(); c != null && c != Packet.class; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())
                        || field.getType() != ItemStack.class && field.getType() != ItemStack[].class) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(packet);
                    for (Object stack : value instanceof ItemStack[] ? (ItemStack[]) value : new Object[] {value}) {
                        if (stack instanceof ItemStack) {
                            out.put((ItemStack) stack, ((ItemStack) stack).id);
                        }
                    }
                } catch (IllegalAccessException | RuntimeException error) {
                    // a packet field the game does not let us read holds no stack we can keep
                }
            }
        }
    }
}
