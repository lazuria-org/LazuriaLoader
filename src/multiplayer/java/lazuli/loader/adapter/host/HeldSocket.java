package lazuli.loader.adapter.host;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CountDownLatch;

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
    private final CountDownLatch built = new CountDownLatch(1);

    private HeldSocket() {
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

    /** The connection over {@code socket} is built: its reader may read now. */
    public static void markBuilt(Socket socket) {
        if (socket instanceof HeldSocket) {
            ((HeldSocket) socket).built.countDown();
        }
    }

    @Override
    public InputStream getInputStream() throws IOException {
        return new FilterInputStream(super.getInputStream()) {
            @Override
            public int read() throws IOException {
                waitBuilt();
                return super.read();
            }

            @Override
            public int read(byte[] bytes, int offset, int length) throws IOException {
                waitBuilt();
                return super.read(bytes, offset, length);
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
