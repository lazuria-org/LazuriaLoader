package lazuli.loader.spi;

import java.util.Collection;

/** The registration side of the class transform pipeline. */
public interface Transforms {
    /**
     * Adds a transform.
     *
     * @param id a name unique within the adapter, recorded in the report
     * @param targets internal names the transform may change, or {@code null} for every class; a
     *     {@code GAME} or {@code ANY} transform with {@code null} targets must use
     *     {@link ClassTransform.Phase#OBSERVE}
     * @throws LoaderException after the core sealed the game target set, for a transform that can
     *     change game classes
     */
    void register(String id, ClassTransform.Phase phase, int priority, ClassTransform.Scope scope,
            Collection<String> targets, ClassTransform transform);
}
