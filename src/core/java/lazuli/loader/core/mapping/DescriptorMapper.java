package lazuli.loader.core.mapping;

import java.util.function.UnaryOperator;

/** Renames the class names inside a field or method descriptor. */
public final class DescriptorMapper {
    private DescriptorMapper() {
    }

    public static String map(String descriptor, UnaryOperator<String> classNames) {
        StringBuilder out = new StringBuilder(descriptor.length());
        int i = 0;
        while (i < descriptor.length()) {
            char c = descriptor.charAt(i);
            if (c == 'L') {
                int end = descriptor.indexOf(';', i);
                out.append('L').append(classNames.apply(descriptor.substring(i + 1, end))).append(';');
                i = end + 1;
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }
}
