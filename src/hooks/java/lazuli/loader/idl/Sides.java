package lazuli.loader.idl;

/** The resolver for each side: server-only and shared members resolve on the server JAR. */
final class Sides {
    private final Resolver server;
    private final Resolver client;

    Sides(Resolver server, Resolver client) {
        this.server = server;
        this.client = client;
    }

    Resolver of(String side) {
        return side.equals("client") ? client : server;
    }
}
