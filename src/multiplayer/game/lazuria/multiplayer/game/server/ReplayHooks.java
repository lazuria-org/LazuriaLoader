package lazuria.multiplayer.game.server;

import lazuria.multiplayer.HostHooks;
import lazuria.multiplayer.game.modcode.GuestReplay;

/** What a guest's replay of a mod's tick keeps of its work in the world ({@link GuestReplay}), of the host's hooks. */
abstract class ReplayHooks implements HostHooks {
    @Override
    public void overlay() {
        lazuria.multiplayer.game.joined.PlayerList.draw(lazuria.multiplayer.game.joined.GuestSync.minecraft);
    }

    @Override
    public boolean replayMuted() {
        return GuestReplay.muted();
    }

    @Override
    public boolean replaySpawn(Object entity) {
        return GuestReplay.spawnMuted(entity);
    }

    @Override
    public boolean replayRemove(Object entity) {
        return GuestReplay.removeMuted(entity);
    }

    @Override
    public boolean replaySound(Object entity, Object name, float volume, float pitch) {
        return GuestReplay.entitySound(entity, (String) name, volume, pitch);
    }

    @Override
    public void replayStep(Object entity, boolean on) {
        GuestReplay.stepKept(entity, on);
    }

    @Override
    public void replayCollide(Object player, boolean on) {
        GuestReplay.collideKept(player, on);
    }
}
