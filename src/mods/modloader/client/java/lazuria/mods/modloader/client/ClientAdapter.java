package lazuria.mods.modloader.client;

import java.util.ArrayList;
import java.util.List;
import lazuria.mods.modloader.ModArchives;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.Environment;
import lazuria.api.Severity;
import lazuria.api.Side;

/**
 * ModLoader and ModLoaderMP mods on the client: archives in {@code mods/} with a Beta {@code mod_*}
 * class at their root. The client API is the player's own ModLoader and ModLoaderMP, passed through
 * as jar-mods by the {@code jarmod} adapter; this adapter only puts the mod archives on the class
 * path in runtime names, where that ModLoader finds them by name. Nothing is reimplemented.
 */
public final class ClientAdapter implements Adapter {
    @Override
    public String id() {
        return "modloader";
    }

    @Override
    public int priority() {
        return 200;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        boolean client = environment.side() == Side.CLIENT && environment.gameVersion().equals("b1.7.3");
        return client && archive.origin() == Archive.Origin.MODS && !ModArchives.modClasses(archive).isEmpty()
                ? Claim.own("modloader-mod") : Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        if (context.environment().side() != Side.CLIENT || context.claimed().isEmpty()) {
            return;
        }
        if (!ModArchives.originalModLoader(context.archives())) {
            context.diagnostics().report(Severity.WARNING, "modloader.no-modloader", "mods",
                    "ModLoader mods are present but no jar-mod carries ModLoader; nothing will load them");
        }
        List<Archive> claimed = new ArrayList<>(context.claimed());
        ModArchives.passThrough(context, claimed);
        for (Archive archive : claimed) {
            context.diagnostics().log(Severity.INFO, "pass-through " + archive.fileName() + " "
                    + ModArchives.modClasses(archive));
        }
    }
}
