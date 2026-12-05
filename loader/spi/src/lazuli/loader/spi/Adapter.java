package lazuli.loader.spi;

/**
 * One mod ecosystem taught to the lazuli-loader core. Implementations are listed in
 * {@code META-INF/services/lazuli.loader.spi.Adapter}. See {@code loader/docs/ADAPTER_SPI.md}.
 */
public interface Adapter {
    /** The SPI version this interface describes; the core refuses any other. */
    int SPI_VERSION = 1;

    /** A unique id, {@code [a-z0-9-]+}: {@code jarmod}, {@code modloader}, ... */
    String id();

    /** The SPI version the adapter was compiled against. */
    default int spiVersion() {
        return SPI_VERSION;
    }

    /** Discovery and configuration order between adapters; lower goes first. */
    int priority();

    /** Whether this adapter owns the archive. Must depend on the archive and environment only. */
    Claim classify(Archive archive, Environment environment);

    /** Registers transforms, remaps, class path entries and listeners for the claimed archives. */
    void configure(AdapterContext context);
}
