package lazuria.mods.patches.portal;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.core.Hooks;
import lazuria.mods.patches.GuestMessages;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The mod sends a swap followed by a shot for one press. The host needs the button once, with its own held gun. */
public final class PortalInputPatch implements Adapter, Opcodes {
    private static final String CHANNEL = "LazuriaPortal";
    private static final String SELF = "lazuria/mods/patches/portal/PortalInputPatch";
    private static final String MOD = "mod_PortalGun";
    private static final String USE = "lazuria$control";
    private static final int SWAP = 2;
    private static final int RESET = 3;

    @Override
    public String id() {
        return "mod-patch.portal-input";
    }

    @Override
    public int priority() {
        return 900;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        if (!GuestMessages.plays(context, PlatePatch.SHA) && !GuestMessages.plays(context, PlatePatch.OVERLAY)) {
            return;
        }
        context.transforms().register("portal-input", ClassTransform.Phase.PATCH, -5, ClassTransform.Scope.MOD,
                Collections.singletonList(MOD), (name, bytes) -> {
                    ClassNode node = new ClassNode();
                    new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG | ClassReader.EXPAND_FRAMES);
                    if (!route(node)) {
                        return HostedMod.missed(context.diagnostics(), "portal-input", name);
                    }
                    ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                    node.accept(out);
                    return out.toByteArray();
                });
        GuestMessages.on(context, CHANNEL, (player, in) -> {
            if (in.available() == 1) {
                int button = in.readUnsignedByte();
                if (button <= RESET) {
                    try {
                        GuestMessages.type(MOD).getMethod(USE, int.class).invoke(null, button);
                    } catch (ReflectiveOperationException error) {
                        throw new IllegalStateException("portal control", error);
                    }
                }
            }
        });
    }

    public static boolean sent(int button) {
        return Boolean.TRUE.equals(Hooks.fire("hosting.payload-send", CHANNEL, new byte[] {(byte) button}).result());
    }

    public static boolean pressed(int requested, int button) {
        return requested == button;
    }

    static boolean route(ClassNode node) {
        for (MethodNode tick : node.methods) {
            if (tick.name.equals("PortalGunTick")) {
                return controls(node, tick);
            }
        }
        return false;
    }

    /** Only the leading screen-closed input block. Replaying the rest would tick the portals twice. */
    private static boolean controls(ClassNode node, MethodNode tick) {
        Map<LabelNode, LabelNode> labels = new HashMap<>();
        LabelNode end = null;
        for (AbstractInsnNode i : tick.instructions) {
            if (i instanceof LabelNode) {
                labels.put((LabelNode) i, new LabelNode());
            } else if (end == null && i.getOpcode() == IFNONNULL) {
                end = ((JumpInsnNode) i).label;
            }
        }
        if (end == null) {
            return false;
        }
        MethodNode use = new MethodNode(ACC_PUBLIC | ACC_STATIC | ACC_SYNTHETIC, USE, "(I)V", null, null);
        InsnList out = use.instructions;
        String game = Type.getArgumentTypes(tick.desc)[0].getDescriptor();
        out.add(new MethodInsnNode(INVOKESTATIC, "ModLoader", "getMinecraftInstance", "()" + game, false));
        out.add(new VarInsnNode(ASTORE, 1));
        int button = -1;
        int sends = 0;
        int mouse = 0;
        FrameNode frame = null;
        for (AbstractInsnNode i : tick.instructions.toArray()) {
            if (i == end) {
                break;
            }
            if (i instanceof FrameNode) {
                frame = (FrameNode) i;
                FrameNode copy = (FrameNode) frame.clone(labels);
                copy.local.set(0, INTEGER);
                out.add(copy);
            } else if (i instanceof VarInsnNode && ((VarInsnNode) i).var == 0) {
                if (i.getOpcode() != ALOAD) {
                    return false;
                }
                out.add(new InsnNode(ACONST_NULL)); // receiver of the client preview below
            } else if (i instanceof FieldInsnNode && ((FieldInsnNode) i).owner.equals(node.name)
                    && ((FieldInsnNode) i).name.endsWith("Down")) {
                String field = ((FieldInsnNode) i).name;
                if (i.getOpcode() == PUTSTATIC) {
                    out.add(new InsnNode(POP)); // never change the local player's edge detectors
                } else if (field.equals("leftMouseDown") || field.equals("rightMouseDown")) {
                    button = field.equals("leftMouseDown") ? 0 : 1;
                    out.add(new InsnNode(ICONST_0));
                } else {
                    button = field.equals("portalgunswapKeyDown") ? SWAP : RESET;
                    out.add(new InsnNode(ICONST_0 + button));
                    match(out);
                }
            } else if (i instanceof MethodInsnNode) {
                MethodInsnNode call = (MethodInsnNode) i;
                if (call.name.equals("portalPlacementStatus")) {
                    out.add(new InsnNode(POP2));
                    out.add(new InsnNode(POP));
                } else if (call.name.equals("isButtonDown") || call.name.equals("buttonDown")) {
                    match(out);
                    mouse++;
                } else if (call.name.equals("isKeyDown") || call.name.equals("keyDown")) {
                    out.add(new InsnNode(POP)); // key actions run on release
                    out.add(new InsnNode(ICONST_0));
                } else {
                    if (call.name.equals("sendPacket") && call.desc.equals("(I)V")) {
                        if (button < 0) {
                            return false;
                        }
                        AbstractInsnNode first = i.getPrevious();
                        if (first.getOpcode() != ICONST_2 || button == SWAP) {
                            if (first.getPrevious() instanceof MethodInsnNode
                                    && ((MethodInsnNode) first.getPrevious()).name.equals("sendPacket")
                                    && first.getPrevious().getPrevious().getOpcode() == ICONST_2) {
                                first = first.getPrevious().getPrevious();
                            }
                            LabelNode done;
                            if (i.getNext() instanceof LabelNode && i.getNext().getNext() instanceof FrameNode) {
                                done = (LabelNode) i.getNext();
                            } else {
                                done = new LabelNode();
                                tick.instructions.insert(i, done);
                                if (frame != null) {
                                    if (!frame.stack.isEmpty()) {
                                        return false;
                                    }
                                    tick.instructions.insert(done, frame.clone(labels));
                                }
                            }
                            InsnList ask = new InsnList();
                            ask.add(new InsnNode(ICONST_0 + button));
                            ask.add(new MethodInsnNode(INVOKESTATIC, SELF, "sent", "(I)Z", false));
                            ask.add(new JumpInsnNode(IFNE, done));
                            tick.instructions.insertBefore(first, ask);
                            sends++;
                        }
                    }
                    out.add(i.clone(labels));
                }
            } else {
                out.add(i.clone(labels));
            }
        }
        out.add(labels.get(end));
        if (frame != null) {
            out.add(new FrameNode(F_NEW, 2, new Object[] {INTEGER, Type.getType(game).getInternalName()}, 0, null));
        }
        out.add(new InsnNode(RETURN));
        node.methods.add(use);
        return sends == 8 && mouse == 8;
    }

    private static void match(InsnList code) {
        code.add(new VarInsnNode(ILOAD, 0));
        code.add(new MethodInsnNode(INVOKESTATIC, SELF, "pressed", "(II)Z", false));
    }
}
