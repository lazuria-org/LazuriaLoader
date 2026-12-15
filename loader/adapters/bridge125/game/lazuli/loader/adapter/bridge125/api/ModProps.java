package lazuli.loader.adapter.bridge125.api;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Properties;

/**
 * ModLoader 1.2.5's settings of a mod class ({@link MLProp}): before the mod is constructed, each static field with
 * the annotation takes its value from {@code config/<mod class>.cfg} in the game's folder when the file has one within
 * the field's bounds; the file is then written with each setting's value, as ModLoader writes it.
 */
final class ModProps {
    private ModProps() {
    }

    static void setup(Class<?> mod) throws IOException, IllegalAccessException {
        boolean settings = false;
        for (Field field : mod.getDeclaredFields()) {
            settings |= field.isAnnotationPresent(MLProp.class) && Modifier.isStatic(field.getModifiers());
        }
        if (!settings) {
            return;
        }
        File config = new File(lazuli.loader.adapter.bridge125.api.era.Worlds.runDirectory(), "config");
        File file = new File(config, mod.getSimpleName() + ".cfg");
        Properties props = new Properties();
        if (file.exists()) {
            try (InputStream in = new FileInputStream(file)) {
                props.load(in);
            }
        }
        for (Field field : mod.getDeclaredFields()) {
            MLProp prop = field.getAnnotation(MLProp.class);
            if (prop == null || !Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            field.setAccessible(true);
            String key = prop.name().isEmpty() ? field.getName() : prop.name();
            String text = props.getProperty(key);
            Object value = text == null ? null : parse(field.getType(), text);
            if (value != null && within(value, prop)) {
                field.set(null, value);
            }
            props.setProperty(key, String.valueOf(field.get(null)));
        }
        config.mkdirs();
        try (OutputStream out = new FileOutputStream(file)) {
            props.store(out, "");
        }
    }

    private static Object parse(Class<?> type, String text) {
        try {
            if (type == String.class) {
                return text;
            } else if (type == int.class || type == Integer.class) {
                return Integer.parseInt(text);
            } else if (type == short.class || type == Short.class) {
                return Short.parseShort(text);
            } else if (type == byte.class || type == Byte.class) {
                return Byte.parseByte(text);
            } else if (type == boolean.class || type == Boolean.class) {
                return Boolean.parseBoolean(text);
            } else if (type == float.class || type == Float.class) {
                return Float.parseFloat(text);
            } else if (type == double.class || type == Double.class) {
                return Double.parseDouble(text);
            }
        } catch (NumberFormatException error) {
            return null;
        }
        return null;
    }

    private static boolean within(Object value, MLProp prop) {
        if (!(value instanceof Number)) {
            return true;
        }
        double number = ((Number) value).doubleValue();
        return number >= prop.min() && number <= prop.max();
    }
}
