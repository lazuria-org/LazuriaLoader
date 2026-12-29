package lazuria.multiplayer.game.joined;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.InetAddress;
import java.net.MulticastSocket;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lazuria.api.Severity;
import lazuria.multiplayer.game.server.HostNet;
import lazuria.multiplayer.game.server.HostSettings;
import net.minecraft.client.Minecraft;

/**
 * A joining client's LAN listener ({@code host.discover=on}): logs every host it hears, and puts
 * the first one in the multiplayer screen's address field when that is empty. Beta has no LAN list.
 */
public final class LanDiscovery {
    private static final Pattern AD = lazuria.multiplayer.HostWire.ANNOUNCEMENT;

    private LanDiscovery() {
    }

    public static void start(HostSettings settings, Minecraft mc) {
        if (!settings.discover) {
            return;
        }
        Thread listen = new Thread(() -> listen(settings, mc), "Host LAN discovery");
        listen.setDaemon(true);
        listen.start();
    }

    private static void listen(HostSettings settings, Minecraft mc) {
        try (MulticastSocket socket = new MulticastSocket(HostNet.PORT)) {
            socket.setSoTimeout(0);
            socket.joinGroup(InetAddress.getByName(HostNet.GROUP));
            java.util.Set<String> seen = new java.util.HashSet<>();
            byte[] buffer = new byte[1024];
            while (true) {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);
                Matcher m = AD.matcher(new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8));
                String address = packet.getAddress().getHostAddress() + ":" + (m.find() ? m.group(2) : "?");
                if (seen.size() < 100 && seen.add(address)) {
                    settings.diagnostics.log(Severity.INFO, "LAN host " + address + " \"" + (m.find(0) ? lazuria.multiplayer.rules.PlainText.logged(m.group(1)) : "") + "\"");
                    System.out.println("[host] found LAN host " + address);
                    if (mc.options != null && (mc.options.lastServer == null || mc.options.lastServer.isEmpty())) {
                        mc.options.lastServer = address.replace(':', '_');
                    }
                }
            }
        } catch (IOException error) {
            settings.diagnostics.log(Severity.WARNING, "LAN discovery stopped: " + error);
        }
    }
}
