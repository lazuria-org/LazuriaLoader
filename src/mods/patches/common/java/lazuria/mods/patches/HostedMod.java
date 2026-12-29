package lazuria.mods.patches;

import java.util.Arrays;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.Severity;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

/** A version of a single-player mod whose code needs a change only on the machine serving the world. */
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

    protected final void patch(AdapterContext context, String sha256, Change change, String... targets) {
        patchAt(context, sha256, 1, change, targets);
    }

    /** A helper with an explicit victim can replace a local player read before the nearest-player rule. */
    protected final void patchAt(AdapterContext context, String sha256, int order, Change change, String... targets) {
        if (context.environment().property("host.mode", "off").equals("off") || !GuestMessages.plays(context, sha256)) {
            return;
        }
        context.transforms().register(id(), ClassTransform.Phase.PATCH, order, ClassTransform.Scope.MOD,
                Arrays.asList(targets), (name, bytes) -> {
                    ClassNode node = new ClassNode();
                    new ClassReader(bytes).accept(node, 0);
                    if (!change.apply(node)) {
                        context.diagnostics().log(Severity.WARNING, name + " differs, left unchanged");
                        return null;
                    }
                    ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                    node.accept(writer);
                    context.diagnostics().log(Severity.INFO, name + " changed for guests by " + id());
                    return writer.toByteArray();
                });
    }
}
