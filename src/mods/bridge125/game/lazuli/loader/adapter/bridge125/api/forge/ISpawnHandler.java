package lazuli.loader.adapter.bridge125.api.forge;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Forge 1.2.5's extra spawn data of a network entity. A Lazuli host spawns entities on guests as Beta's
 * server does, with Beta's spawn packet, so the data is never written nor read.
 */
public interface ISpawnHandler {
    void writeSpawnData(DataOutputStream data) throws IOException;

    void readSpawnData(DataInputStream data) throws IOException;
}
