package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.entity.Entity;

/**
 * Forge 1.2.5's thrown entity, whose thrower Forge's spawn packet carries to a client. The bridge
 * carries no Forge spawn packet (a Lazuli host spawns entities as Beta's server does), so it is the
 * interface only.
 */
public interface IThrowableEntity {
    Entity getThrower();

    void setThrower(Entity thrower);
}
