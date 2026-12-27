package lazuli.loader.adapter.bridge125.api;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * ModLoader 1.2.5's {@code MLProp}, relocated: a mod class's static field holding it is a setting of the mod's
 * {@code config/<mod class>.cfg}, read before the mod is constructed ({@link ModProps}).
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface MLProp {
    String name() default "";

    String info() default "";

    double min() default Double.NEGATIVE_INFINITY;

    double max() default Double.POSITIVE_INFINITY;
}
