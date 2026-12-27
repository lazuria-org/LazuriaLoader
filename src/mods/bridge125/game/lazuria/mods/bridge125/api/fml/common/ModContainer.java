package lazuria.mods.bridge125.api.fml.common;

/** Forge ModLoader's record of a loaded mod: its name, version and descriptive metadata. */
public interface ModContainer {
    String getName();

    String getVersion();

    ModMetadata getMetadata();
}
