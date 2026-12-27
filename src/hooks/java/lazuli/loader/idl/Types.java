package lazuli.loader.idl;

import java.util.ArrayList;
import java.util.List;

/** JVM descriptor helpers for the generators. */
final class Types {
    private Types() {
    }

    /** The parameter type descriptors of a method descriptor. */
    static List<String> params(String descriptor) {
        List<String> out = new ArrayList<>();
        int i = 1;
        while (descriptor.charAt(i) != ')') {
            int start = i;
            while (descriptor.charAt(i) == '[') {
                i++;
            }
            i = descriptor.charAt(i) == 'L' ? descriptor.indexOf(';', i) + 1 : i + 1;
            out.add(descriptor.substring(start, i));
        }
        return out;
    }

    static String returnType(String descriptor) {
        return descriptor.substring(descriptor.indexOf(')') + 1);
    }

    /** The dispatcher's view of a type: primitives stay, every reference is {@code Object}. */
    static String erased(String type) {
        return type.length() == 1 ? type : "Ljava/lang/Object;";
    }

    /** The Java source spelling of an erased type. */
    static String java(String type) {
        switch (type) {
            case "I": return "int";
            case "Z": return "boolean";
            case "F": return "float";
            case "D": return "double";
            case "J": return "long";
            case "B": return "byte";
            case "S": return "short";
            case "C": return "char";
            case "Ljava/lang/Class;": return "Class<?>";
            case "Ljava/lang/String;": return "String";
            default: return "Object";
        }
    }

    /** The Java spelling of the internal name of the type a reference descriptor names. */
    static String internal(String type) {
        return type.startsWith("L") ? type.substring(1, type.length() - 1) : type;
    }
}
