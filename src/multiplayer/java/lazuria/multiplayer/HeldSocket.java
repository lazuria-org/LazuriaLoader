package lazuria.multiplayer;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CountDownLatch;
import java.util.function.IntSupplier;

/**
 * A guest's socket whose stream reads nothing until the guest's connection is built (rule
 * {@code guests.built-before-read}). The game's connection starts its reader thread inside its
 * constructor, and a mod's code at the end of that constructor can replace the queue the reader
 * fills: a packet read in between lands in the dropped queue. The official server builds the
 * connection in its listener thread as it accepts, before the guest's first packet arrives; the host
 * builds it on its game thread, by when the guest's handshake is already waiting, so the reader
 * would win that race and the login would stall with neither side sending.
 */
public final class HeldSocket extends Socket {
    /** What may wait for the tick, in packets (twenty ticks' work) and in bytes (the most the game lets wait to be sent). */
    static final int PACKETS = 2000;
    static final int BYTES = 1 << 20;
    /** The largest frame of the side channel a host takes from a guest: a whole payload, which deflating may lengthen. */
    public static final int FRAME = 40_000;
    private static final int LOOK_AGAIN = 10;
    private final CountDownLatch built = new CountDownLatch(1);
    private volatile IntSupplier waiting = () -> 0;
    /** Read since no packet waited; the reader's thread alone counts. */
    private long unread;

    private final Socket transport;

    private HeldSocket() { this.transport = null; }
    private HeldSocket(Socket transport) { this.transport = transport; }
    static HeldSocket encrypted(javax.net.ssl.SSLSocket socket) { return new HeldSocket(socket); }

    @Override public java.net.InetAddress getInetAddress() {
        return transport == null ? super.getInetAddress() : transport.getInetAddress();
    }

    @Override public java.net.SocketAddress getRemoteSocketAddress() {
        return transport == null ? super.getRemoteSocketAddress() : transport.getRemoteSocketAddress();
    }

    @Override public java.io.OutputStream getOutputStream() throws IOException {
        return transport == null ? super.getOutputStream() : transport.getOutputStream();
    }

    @Override public void setTcpNoDelay(boolean on) throws java.net.SocketException {
        if (transport == null) super.setTcpNoDelay(on); else transport.setTcpNoDelay(on);
    }

    @Override public void setSoTimeout(int millis) throws java.net.SocketException {
        if (transport == null) super.setSoTimeout(millis); else transport.setSoTimeout(millis);
    }

    @Override public void setTrafficClass(int value) throws java.net.SocketException {
        if (transport == null) super.setTrafficClass(value); else transport.setTrafficClass(value);
    }

    @Override public boolean isClosed() { return transport == null ? super.isClosed() : transport.isClosed(); }
    @Override public boolean isConnected() { return transport == null ? super.isConnected() : transport.isConnected(); }
    @Override public int getPort() { return transport == null ? super.getPort() : transport.getPort(); }

    @Override public void close() throws IOException {
        if (transport != null) transport.close();
        super.close();
    }

    /** A listener whose accepted sockets are held until {@link #markBuilt}. */
    public static ServerSocket server() throws IOException {
        return new ServerSocket() {
            @Override
            public Socket accept() throws IOException {
                HeldSocket socket = new HeldSocket();
                implAccept(socket);
                return socket;
            }
        };
    }

    /**
     * The connection over {@code socket} is built: its reader may read now, as long as not too much of what it read waits
     * for the tick ({@code waiting}: the packets that do; rule {@code guests.read-ahead}). The game's reader takes all a
     * client sends as fast as it comes, and a tick handles a hundred packets: a client that sends more filled the memory.
     */
    public static void markBuilt(Socket socket, IntSupplier waiting) {
        if (socket instanceof HeldSocket) {
            ((HeldSocket) socket).waiting = waiting;
            ((HeldSocket) socket).built.countDown();
        }
    }

    /** Before a read: rests while too much waits. The client's own system then keeps what it sends. */
    private void rest() {
        boolean interrupted = false;
        for (int packets = waiting.getAsInt(); !isClosed(); packets = waiting.getAsInt()) {
            unread = packets == 0 ? 0 : unread;
            if (packets < PACKETS && unread < BYTES) {
                break;
            }
            try {
                Thread.sleep(LOOK_AGAIN);
            } catch (InterruptedException wakened) {
                interrupted = true; // the game wakes its reader each tick
            }
        }
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public InputStream getInputStream() throws IOException {
        return new FilterInputStream(transport == null ? super.getInputStream() : transport.getInputStream()) {
            @Override
            public int read() throws IOException {
                waitBuilt();
                rest();
                unread++;
                return super.read();
            }

            @Override
            public int read(byte[] bytes, int offset, int length) throws IOException {
                waitBuilt();
                rest();
                int read = super.read(bytes, offset, length);
                unread += Math.max(0, read);
                return read;
            }
        };
    }

    /** Waits for the connection to be built; an interrupt meanwhile stays set for the reader's own sleep. */
    private void waitBuilt() {
        boolean interrupted = false;
        while (built.getCount() > 0) {
            try {
                built.await();
            } catch (InterruptedException error) {
                interrupted = true;
            }
        }
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
