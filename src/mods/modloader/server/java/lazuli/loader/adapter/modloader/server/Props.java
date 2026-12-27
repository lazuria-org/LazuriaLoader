package lazuli.loader.adapter.modloader.server;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Properties;

/**
 * ModLoader's configuration: {@code config/ModLoader.cfg} (a mod set to {@code no} or {@code off}
 * is skipped) and each mod's {@code config/<class>.cfg}, filled from its public static
 * {@code MLProp} fields.
 */
public final class Props {
    private Props() {
    }

    public static void loadLoaderConfig(File gameDir, Properties props) throws IOException {
        File file = new File(new File(gameDir, "config"), "ModLoader.cfg");
        file.getParentFile().mkdirs();
        if ((file.exists() || file.createNewFile()) && file.canRead()) {
            try (InputStream in = new FileInputStream(file)) {
                props.load(in);
            }
        }
    }

    public static void saveLoaderConfig(File gameDir, Properties props) throws IOException {
        File file = new File(new File(gameDir, "config"), "ModLoader.cfg");
        file.getParentFile().mkdirs();
        try (OutputStream out = new FileOutputStream(file)) {
            props.store(out, "ModLoader Config");
        }
    }

    public static boolean disabled(Properties props, String modClass) {
        String value = props.getProperty(modClass);
        return value != null && (value.equalsIgnoreCase("no") || value.equalsIgnoreCase("off"));
    }

    /**
     * Applies the mod's settings file to its {@code MLProp} fields; a value outside {@code min..max}
     * is ignored. Missing settings are written back with the field's current value.
     */
    public static void setup(Class<?> mod, File configDir, Class<? extends Annotation> mlprop)
            throws IOException, ReflectiveOperationException {
        Properties settings = new Properties();
        File file = new File(configDir, mod.getName() + ".cfg");
        if (file.exists() && file.canRead()) {
            try (InputStream in = new FileInputStream(file)) {
                settings.load(in);
            }
        }
        StringBuilder comment = new StringBuilder();
        for (Field field : mod.getFields()) {
            Annotation prop = field.getAnnotation(mlprop);
            if (!Modifier.isStatic(field.getModifiers()) || prop == null) {
                continue;
            }
            String name = (String) value(prop, "name");
            String key = name.isEmpty() ? field.getName() : name;
            double min = (Double) value(prop, "min");
            double max = (Double) value(prop, "max");
            String info = (String) value(prop, "info");
            Object current = field.get(null);
            comment.append(String.format("%s (%s:%s%s)%s\n", key, field.getType().getName(), current,
                    (min != Double.NEGATIVE_INFINITY ? String.format(",>=%.1f", min) : "")
                            + (max != Double.POSITIVE_INFINITY ? String.format(",<=%.1f", max) : ""),
                    info.isEmpty() ? "" : " -- " + info));
            if (!settings.containsKey(key)) {
                settings.setProperty(key, String.valueOf(current));
                continue;
            }
            Object parsed = parse(field.getType(), settings.getProperty(key));
            if (parsed == null || outOfRange(parsed, min, max)) {
                continue;
            }
            if (!parsed.equals(current)) {
                field.set(null, parsed);
            }
        }
        if (!settings.isEmpty() && (file.exists() || file.createNewFile()) && file.canWrite()) {
            try (OutputStream out = new FileOutputStream(file)) {
                settings.store(out, comment.toString());
            }
        }
    }

    private static boolean outOfRange(Object value, double min, double max) {
        if (!(value instanceof Number)) {
            return false;
        }
        double number = ((Number) value).doubleValue();
        return (min != Double.NEGATIVE_INFINITY && number < min) || (max != Double.POSITIVE_INFINITY && number > max);
    }

    private static Object parse(Class<?> type, String text) {
        if (type.isAssignableFrom(String.class)) {
            return text;
        } else if (type == int.class) {
            return Integer.parseInt(text);
        } else if (type == short.class) {
            return Short.parseShort(text);
        } else if (type == byte.class) {
            return Byte.parseByte(text);
        } else if (type == boolean.class) {
            return Boolean.parseBoolean(text);
        } else if (type == float.class) {
            return Float.parseFloat(text);
        } else if (type == double.class) {
            return Double.parseDouble(text);
        }
        return null;
    }

    private static Object value(Annotation annotation, String member) throws ReflectiveOperationException {
        return annotation.annotationType().getMethod(member).invoke(annotation);
    }
}
