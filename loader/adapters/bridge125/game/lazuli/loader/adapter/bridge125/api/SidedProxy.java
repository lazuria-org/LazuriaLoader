package lazuli.loader.adapter.bridge125.api;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Forge 1.2.5's {@code SidedProxy}, relocated: a static field of a mod class holding it gets a new
 * instance of {@code clientSide} once the mod is constructed and before its {@code load()}
 * ({@link Mods}); the bridge runs on the client only.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface SidedProxy {
    String clientSide() default "";

    String serverSide() default "";
}
