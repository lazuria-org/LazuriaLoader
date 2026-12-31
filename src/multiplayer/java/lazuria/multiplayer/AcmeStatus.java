package lazuria.multiplayer;

import java.io.BufferedReader;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import com.sun.net.httpserver.HttpServer;

/** The issuer's observation and a request originating on this machine answer different questions. */
final class AcmeStatus {
    private AcmeStatus() { }

    // The exact protocol messages belong to the pinned lego build. Other or reused authorizations prove nothing here.
    static boolean validated(BufferedReader output, String address) throws IOException {
        boolean challenge = false;
        String end = " domain=" + address;
        for (String line; (line = output.readLine()) != null;) {
            if (line.endsWith(" level=INFO msg=\"http01: Trying to solve HTTP-01.\"" + end)) challenge = true;
            if (challenge && line.endsWith(" level=INFO msg=\"The server validated our request.\"" + end)) return true;
        }
        return false;
    }

    static void record(Lego issuer, Path output) {
        try (BufferedReader lines = Files.newBufferedReader(output, StandardCharsets.UTF_8)) {
            if (!validated(lines, issuer.address)) return;
            Instant now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
            System.out.println("[host] HTTP-01 | External validation succeeded at " + now + " for " + issuer.address);
            Files.write(issuer.state.resolve("http01.last"), Arrays.asList(issuer.address,
                    Integer.toString(issuer.port), now.toString()), StandardCharsets.US_ASCII);
        } catch (IOException failure) {
            System.err.println("[host] HTTP-01 | Could not save the external validation time.");
        }
    }

    static String history(Lego issuer) {
        Path record = issuer.state.resolve("http01.last");
        try {
            if (Files.isRegularFile(record) && Files.size(record) < 512) {
                List<String> data = Files.readAllLines(record, StandardCharsets.US_ASCII);
                if (data.size() == 3 && data.get(0).equals(issuer.address) && data.get(1).equals(Integer.toString(issuer.port))) {
                    Instant when = Instant.parse(data.get(2));
                    if (!when.isAfter(Instant.now().plusSeconds(60))) return "last external HTTP-01 validation at " + when;
                }
            }
        } catch (IOException | java.time.DateTimeException invalid) {
            // Losing a status record does not invalidate a certificate.
        }
        return "no external HTTP-01 validation recorded for this route";
    }

    static String report(Lego issuer) {
        return "TCP 80 -> " + issuer.port + " | " + route(issuer.address, issuer.port, 80) + " | " + history(issuer);
    }

    /** A short, single-purpose HTTP responder. No file serving, redirects, proxies or third-party check services. */
    static String route(String address, int local, int external) {
        String path = "/.well-known/acme-challenge/" + UUID.randomUUID();
        byte[] expected = UUID.randomUUID().toString().getBytes(StandardCharsets.US_ASCII);
        HttpServer server = null;
        HttpURLConnection client = null;
        try {
            InetAddress destination = InetAddress.getByName(address);
            InetSocketAddress bind = destination.isLoopbackAddress() ? new InetSocketAddress(destination, local)
                    : new InetSocketAddress(local);
            server = HttpServer.create(bind, 2);
            server.createContext(path, exchange -> {
                try {
                    if ("GET".equals(exchange.getRequestMethod()) && path.equals(exchange.getRequestURI().toString())) {
                        exchange.getResponseHeaders().set("Cache-Control", "no-store");
                        exchange.sendResponseHeaders(200, expected.length);
                        exchange.getResponseBody().write(expected);
                    } else {
                        exchange.sendResponseHeaders(404, -1);
                    }
                } finally {
                    exchange.close();
                }
            });
            server.start();
            client = (HttpURLConnection) new URL("http", address, external, path).openConnection(Proxy.NO_PROXY);
            client.setInstanceFollowRedirects(false);
            client.setUseCaches(false);
            client.setConnectTimeout(2500);
            client.setReadTimeout(2500);
            if (client.getResponseCode() == 200) {
                try (java.io.InputStream in = client.getInputStream()) {
                    byte[] response = new byte[expected.length];
                    new java.io.DataInputStream(in).readFully(response);
                    if (Arrays.equals(expected, response)) return "HTTP route verified from this server";
                }
            }
        } catch (java.net.BindException busy) {
            return "local HTTP port unavailable. Check the port before renewal";
        } catch (IOException | RuntimeException inconclusive) {
            // NAT loopback may be unavailable even when external validation works.
        } finally {
            if (client != null) client.disconnect();
            if (server != null) server.stop(0);
        }
        return "local check inconclusive. Check port forwarding and NAT loopback";
    }
}
