package lazuli.loader.core.hooks;

import java.util.List;
import org.objectweb.asm.tree.ClassNode;

/** The generated hook patches of one game version ({@code lazuli.loader.hooks.<game>.SitePatches}). */
public interface SiteSet {
    String game();

    /** Every site, in spec order. */
    List<SiteInfo> sites();

    /** Patches the class that holds the site. Fails closed when an injection point is missing. */
    void apply(String id, ClassNode node);

    /** Calls the generated accessor with this id; fails for an unknown id. */
    Object access(String id, Object... args);
}
