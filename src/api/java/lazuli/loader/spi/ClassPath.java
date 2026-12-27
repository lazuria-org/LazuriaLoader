package lazuli.loader.spi;

/** Makes archives loadable by the game's class loader. */
public interface ClassPath {
    /**
     * Adds an archive after every archive added before it. Its classes are {@code MOD} classes:
     * they pass the pipeline's {@code MOD} and {@code ANY} transforms when they load. A class that
     * the game already defines is never taken from an added archive; replace game classes with a
     * {@code REPLACE} transform instead.
     */
    void add(Archive archive);

    /** The class loader that defines game classes and added archives' classes. */
    ClassLoader gameLoader();
}
