package lazuria.multiplayer;

import java.io.BufferedReader;
import java.io.StringReader;
import java.net.InetAddress;
import java.net.ServerSocket;

public final class AcmeStatusTests {
    private AcmeStatusTests() { }

    public static void testCachedOrdersAreNotExternalProof() throws Exception {
        String start = "time=now level=INFO msg=\"http01: Trying to solve HTTP-01.\" domain=example.org\n";
        String end = "time=now level=INFO msg=\"The server validated our request.\" domain=example.org\n";
        for (String text : new String[] {"", start, end, end + start, start + end.replace("example.org", "else.test")}) {
            if (AcmeStatus.validated(new BufferedReader(new StringReader(text)), "example.org")) throw new AssertionError();
        }
        if (!AcmeStatus.validated(new BufferedReader(new StringReader(start + end)), "example.org")) throw new AssertionError();
    }

    public static void testLocalRouteRequiresExactReplyAndReleasesThePort() throws Exception {
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        int port;
        try (ServerSocket occupied = new ServerSocket(0, 1, loopback)) {
            port = occupied.getLocalPort();
            if (!AcmeStatus.route("127.0.0.1", port, port).contains("unavailable")) throw new AssertionError("port busy");
        }
        String report = AcmeStatus.route("127.0.0.1", port, port);
        if (!report.contains("verified from this server")) throw new AssertionError(report);
        try (ServerSocket test = new ServerSocket()) {
            test.setReuseAddress(true);
            test.bind(new java.net.InetSocketAddress(loopback, port));
        }
    }
}
