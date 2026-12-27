package lazuria.multiplayer.game.console;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import lazuria.api.AdapterContext;
import lazuria.hooks.b173.Access;
import lazuria.multiplayer.HostAdapter;
import lazuria.multiplayer.console.ChatCommandScan;
import lazuria.multiplayer.game.server.Host;

/**
 * The commands mods answer in chat: the scan ({@link ChatCommandScan}) started at the local
 * player's chat method, in runtime names. A class the game itself ships owns no command; a mod's
 * replacement of one is followed to the mod's own classes.
 */
public final class ChatCommands {
    private static String[] chat;
    private static AdapterContext context;

    private ChatCommands() {
    }

    public static void start(AdapterContext adapter) {
        context = adapter;
        String[] ref = Access.client_send_chat_ref;
        chat = new String[] {adapter.mappings().mapClass("intermediary", ref[0]),
            adapter.mappings().mapMethod("intermediary", ref[0], ref[1], ref[2]),
            adapter.mappings().mapDescriptor("intermediary", ref[2])};
    }

    private static boolean vanilla(String runtimeName) {
        try {
            return context.gameClassBytes(runtimeName) != null && !runtimeName.contains("$");
        } catch (UnsupportedOperationException error) {
            return false;
        }
    }

    /** Owner {@code mod:<class>} to the names it answers, from the running player's class down. */
    static Map<String, Set<String>> declared(Host host) {
        ChatCommandScan scan = HostAdapter.chatScan();
        if (scan == null || chat == null || host.mc.player == null) {
            return Collections.emptyMap();
        }
        String start = host.mc.player.getClass().getName().replace('.', '/');
        return scan.owners(start, chat[1], chat[2], ChatCommands::vanilla);
    }

    static boolean chatMods() {
        ChatCommandScan scan = HostAdapter.chatScan();
        return scan != null && chat != null && scan.overridden(chat[0], chat[1], chat[2], ChatCommands::vanilla);
    }
}
