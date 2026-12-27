import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.entity.mob.player.ServerPlayerEntity;

/** ModLoaderMP's own packets: the client's mod-check answer (type 0) and key presses (type 1). */
final class LazuriaModCheck {
    private LazuriaModCheck() {
    }

    /** Logs the client's mods; disconnects a client with a banned mod or missing a client-side mod. */
    static void response(Packet230ModLoader packet, ServerPlayerEntity player) {
        List<String> clientMods = new ArrayList<>();
        for (String entry : packet.dataString) {
            if (entry.lastIndexOf("mod_") != -1) {
                clientMods.add(entry.substring(entry.lastIndexOf("mod_")));
            }
        }
        ModLoaderMp.Log(player.name + " joined with "
                + (packet.dataString.length == 0 ? "no mods" : String.join(", ", clientMods)));
        List<String> banned = new ArrayList<>();
        for (String ban : ModLoaderMp.BANNED) {
            for (String mod : clientMods) {
                if (mod.startsWith(ban)) {
                    banned.add(mod);
                }
            }
        }
        List<String> missing = new ArrayList<>();
        for (BaseMod mod : ModLoader.getLoadedMods()) {
            String name = mod.toString();
            if (((BaseModMp) mod).hasClientSide() && name.lastIndexOf("mod_") != -1
                    && !clientMods.contains(name.substring(name.lastIndexOf("mod_")))) {
                missing.add(name.substring(name.lastIndexOf("mod_")));
            }
        }
        if (!banned.isEmpty()) {
            ModLoaderMp.Log(player.name + " kicked for having " + String.join(", ", banned));
            player.networkHandler.disconnect("The following mods are banned on this server:" + lines(banned));
        } else if (!missing.isEmpty()) {
            player.networkHandler.disconnect("You are missing the following mods:" + lines(missing));
        }
    }

    static void sendKey(Packet230ModLoader packet, ServerPlayerEntity player) {
        if (packet.dataInt.length != 2) {
            System.out.println("SendKey packet received with missing data.");
            return;
        }
        for (BaseMod mod : ModLoader.getLoadedMods()) {
            if (mod instanceof BaseModMp && ((BaseModMp) mod).getId() == packet.dataInt[0]) {
                ((BaseModMp) mod).HandleSendKey(player, packet.dataInt[1]);
                return;
            }
        }
    }

    private static String lines(List<String> mods) {
        StringBuilder out = new StringBuilder();
        for (String mod : mods) {
            out.append('\n').append(mod);
        }
        return out.toString();
    }
}
