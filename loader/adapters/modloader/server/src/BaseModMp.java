import net.minecraft.command.handler.CommandHandler;
import net.minecraft.command.source.CommandSource;
import net.minecraft.server.entity.mob.player.ServerPlayerEntity;

/** ModLoaderMP's mod base class (server API). */
public abstract class BaseModMp extends BaseMod {
    /** The mod id carried by its packets: the hash of {@link #toString()}. */
    public final int getId() {
        return toString().hashCode();
    }

    @Override
    public void ModsLoaded() {
        ModLoaderMp.InitModLoaderMp();
    }

    public void HandlePacket(Packet230ModLoader packet, ServerPlayerEntity player) {
    }

    public void HandleLogin(ServerPlayerEntity player) {
    }

    public void HandleSendKey(ServerPlayerEntity player, int key) {
    }

    public void GetCommandInfo(CommandSource source) {
    }

    public boolean HandleCommand(String command, String sender, CommandSource source, CommandHandler handler) {
        return false;
    }

    public boolean hasClientSide() {
        return true;
    }
}
