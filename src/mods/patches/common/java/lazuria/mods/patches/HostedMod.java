package lazuria.mods.patches;

import java.util.Arrays;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Diagnostics;
import lazuria.api.Environment;
import lazuria.api.Severity;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

/** A version of a single-player mod whose code needs a change on a host or in every world. */
public abstract class HostedMod implements Adapter {
    @Override
    public int priority() {
        return 900;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    protected interface Change {
        boolean apply(ClassNode node);
    }

    /** An overlay or an earlier edit can move a known site without changing the archive hash. */
    public static byte[] missed(Diagnostics log, String id, String name) {
        log.log(Severity.WARNING, id + " missed " + name + ", left unchanged");
        return null;
    }

    protected final void patch(AdapterContext context, String sha256, Change change, String... targets) {
        patchAt(context, sha256, 1, change, targets);
    }

    /** A helper with an explicit victim can replace a local player read before the nearest-player rule. */
    protected final void patchAt(AdapterContext context, String sha256, int order, Change change, String... targets) {
        if (!context.environment().property("host.mode", "off").equals("off")) {
            inWorld(context, sha256, order, change, targets);
        }
    }

    /** A save method can run in a local world, a hosted one or for a copy on the client. */
    protected final void inWorld(AdapterContext context, String sha256, int order, Change change, String... targets) {
        if (!GuestMessages.plays(context, sha256)) {
            return;
        }
        context.transforms().register(id(), ClassTransform.Phase.PATCH, order, ClassTransform.Scope.MOD,
                Arrays.asList(targets), (name, bytes) -> {
                    ClassNode node = new ClassNode();
                    new ClassReader(bytes).accept(node, 0);
                    if (!change.apply(node)) {
                        return missed(context.diagnostics(), id(), name);
                    }
                    ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                    node.accept(writer);
                    context.diagnostics().log(Severity.INFO, name + " changed by " + id());
                    return writer.toByteArray();
                });
    }
}
