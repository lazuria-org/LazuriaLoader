package lazuli.loader.host.ornithe;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InnerClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Copies a transformed class into the node Mixin owns. When the method list keeps its signatures,
 * each method node keeps its identity and only its body is replaced.
 */
final class NodeCopy {
    private NodeCopy() {
    }

    static void into(ClassNode from, ClassNode to) {
        to.version = from.version;
        to.access = from.access;
        to.signature = from.signature;
        to.superName = from.superName;
        to.interfaces = from.interfaces;
        to.sourceFile = from.sourceFile;
        to.sourceDebug = from.sourceDebug;
        to.outerClass = from.outerClass;
        to.outerMethod = from.outerMethod;
        to.outerMethodDesc = from.outerMethodDesc;
        to.visibleAnnotations = from.visibleAnnotations;
        to.invisibleAnnotations = from.invisibleAnnotations;
        to.attrs = from.attrs;
        to.innerClasses = from.innerClasses;
        to.fields = from.fields;
        if (sameSignatures(from, to)) {
            for (int i = 0; i < from.methods.size(); i++) {
                body(from.methods.get(i), to.methods.get(i));
            }
        } else {
            to.methods = from.methods;
        }
    }

    private static boolean sameSignatures(ClassNode a, ClassNode b) {
        if (a.methods.size() != b.methods.size()) {
            return false;
        }
        for (int i = 0; i < a.methods.size(); i++) {
            MethodNode x = a.methods.get(i);
            MethodNode y = b.methods.get(i);
            if (!x.name.equals(y.name) || !x.desc.equals(y.desc)) {
                return false;
            }
        }
        return true;
    }

    private static void body(MethodNode from, MethodNode to) {
        to.access = from.access;
        to.instructions = from.instructions;
        to.tryCatchBlocks = from.tryCatchBlocks;
        to.localVariables = from.localVariables;
        to.maxStack = from.maxStack;
        to.maxLocals = from.maxLocals;
        to.exceptions = from.exceptions;
        to.visibleAnnotations = from.visibleAnnotations;
        to.invisibleAnnotations = from.invisibleAnnotations;
    }

    /** Fabric's package-access widening: every member that is not private becomes public. */
    static void widen(ClassNode node) {
        node.access = widened(node.access);
        for (FieldNode field : node.fields) {
            field.access = widened(field.access);
        }
        for (MethodNode method : node.methods) {
            method.access = widened(method.access);
        }
        for (InnerClassNode inner : node.innerClasses) {
            inner.access = widened(inner.access);
        }
    }

    private static int widened(int access) {
        return (access & 7) == Opcodes.ACC_PRIVATE ? access : (access & ~7) | Opcodes.ACC_PUBLIC;
    }
}
