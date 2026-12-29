package lazuria.multiplayer.rules;

/**
 * A connection still logging in, as the original server's login handler counts and names it: it waits
 * {@link #TICKS} ticks and is dropped on the tick after them, before that tick's packets are read; until
 * its login packet it is named by its address alone, then by that packet's name and its address.
 */
public final class LoginWait {
    /** The ticks a login may take. */
    public static final int TICKS = 600;

    private final String address;
    private String name;
    private int ticks;

    /** {@code address}: the connection's remote socket address as Java writes it ({@code /127.0.0.1:50123}). */
    public LoginWait(String address) {
        this.address = address;
    }

    /** One tick of the wait; true on the tick that drops it, which reads no packet. */
    public boolean expired() {
        return ticks++ == TICKS;
    }

    /** The name the login packet carries, read before its version is checked. */
    public void named(String loginName) {
        this.name = PlainText.logged(loginName);
    }

    /** How the log names the connection. */
    public String id() {
        return name == null ? address : name + " [" + address + "]";
    }

    /** The line of a refusal or a drop: {@code reason} is what the client is told. */
    public String disconnecting(String reason) {
        return "Disconnecting " + id() + ": " + reason;
    }

    /** The line of a connection that ended on its own (an end of stream, a read timeout) while it waited. */
    public String lost() {
        return id() + " lost connection";
    }
}
