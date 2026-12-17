package github.kasuminova.stellarcore.asm;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** ASM pass over Mixin's validated, remapped HEAD calls. Mixin computes final frames. */
final class HeadInjectionOptimizer {
    private static final String CI = "org/spongepowered/asm/mixin/injection/callback/CallbackInfo";
    private static final String CIR = CI + "Returnable";
    private static final String MARKER = Type.getDescriptor(InlineHead.class);
    private static final String MERGED = "Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;";

    private HeadInjectionOptimizer() {
    }

    static int inline(final ClassNode owner, final String mixin) {
        final List<MethodNode> handlers = new ArrayList<>();
        for (final MethodNode method : owner.methods) {
            if (annotation(method.invisibleAnnotations, MARKER) != null
                    && mixin.equals(value(annotation(method.visibleAnnotations, MERGED), "mixin"))) {
                handlers.add(method);
            }
        }
        // Prepare all changes on copies. An unsupported callback shape must never leave
        // a partially edited target if an optional mixin's postApply is rejected.
        final Map<MethodNode, MethodNode> validated = new IdentityHashMap<>();
        final Map<MethodNode, Set<AbstractInsnNode>> loads = new IdentityHashMap<>();
        int count = 0;
        for (final MethodNode handler : handlers) {
            final Set<AbstractInsnNode> callbackLoads = callbackLoads(owner.name, handler);
            loads.put(handler, callbackLoads);
            for (final MethodNode original : owner.methods) {
                if (handlers.contains(original)) continue;
                MethodNode target = validated.get(original);
                if (target == null) {
                    // Most methods contain no call to this handler. Do not clone
                    // whole unrelated method bodies just to discover that fact.
                    boolean found = false;
                    for (AbstractInsnNode insn : original.instructions.toArray())
                        if (matches(insn, owner.name, handler)) { found = true; break; }
                    if (!found) continue;
                    target = new MethodNode(Opcodes.ASM5, original.access, original.name, original.desc,
                            original.signature, original.exceptions.toArray(new String[0]));
                    original.accept(target);
                }
                boolean changed = false;
                for (final AbstractInsnNode insn : target.instructions.toArray()) {
                    if (matches(insn, owner.name, handler)) {
                        inlineCall(target, (MethodInsnNode) insn, handler, callbackLoads);
                        changed = true;
                        count++;
                    }
                }
                if (changed) validated.put(original, target);
            }
        }
        // All shapes have now passed validation. Replay those local edits in the
        // same order against the real methods. MixinExtras late injectors retain
        // references to original instruction nodes: replacing the whole InsnList
        // silently detached their pending WrapOperation/Sugar injection targets.
        for (final MethodNode handler : handlers) {
            for (final MethodNode original : owner.methods) {
                if (!validated.containsKey(original)) continue;
                for (final AbstractInsnNode insn : original.instructions.toArray())
                    if (matches(insn, owner.name, handler))
                        inlineCall(original, (MethodInsnNode) insn, handler, loads.get(handler));
            }
        }
        owner.methods.removeAll(handlers);
        return count;
    }

    private static boolean matches(final AbstractInsnNode insn, final String owner, final MethodNode handler) {
        if (!(insn instanceof MethodInsnNode)) return false;
        final MethodInsnNode call = (MethodInsnNode) insn;
        return call.owner.equals(owner) && call.name.equals(handler.name) && call.desc.equals(handler.desc);
    }

    private static Set<AbstractInsnNode> callbackLoads(final String owner, final MethodNode handler) {
        require((handler.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)) != 0, "Handler must be private or static", handler);
        require(Type.getReturnType(handler.desc).equals(Type.VOID_TYPE), "Handler must return void", handler);
        final Type[] args = Type.getArgumentTypes(handler.desc);
        require(args.length > 0 && isCallback(args[args.length - 1].getInternalName()), "Callback must be the last argument", handler);
        int callbackSlot = (handler.access & Opcodes.ACC_STATIC) == 0 ? 1 : 0;
        for (int i = 0; i < args.length - 1; i++) callbackSlot += args[i].getSize();
        final Set<AbstractInsnNode> loads = new HashSet<>();
        final Set<AbstractInsnNode> receivers = new HashSet<>();
        final Frame<SourceValue>[] frames;
        try {
            frames = new Analyzer<>(new SourceInterpreter()).analyze(owner, handler);
        } catch (AnalyzerException e) {
            throw new IllegalStateException("Cannot analyze @InlineHead " + handler.name, e);
        }
        final AbstractInsnNode[] instructions = handler.instructions.toArray();
        for (int i = 0; i < instructions.length; i++) {
            final AbstractInsnNode insn = instructions[i];
            if (insn instanceof VarInsnNode && ((VarInsnNode) insn).var == callbackSlot) {
                require(insn.getOpcode() == Opcodes.ALOAD, "Callback cannot be reassigned", handler);
                loads.add(insn);
            }
            if (!(insn instanceof MethodInsnNode)) continue;
            final MethodInsnNode call = (MethodInsnNode) insn;
            require(!(call.owner.equals(owner) && call.name.equals(handler.name)), "Recursive handler", handler);
            if (!isCallback(call.owner)) {
                require(!call.desc.contains(CI), "Callback cannot escape to another method", handler);
                continue;
            }
            require(call.getOpcode() == Opcodes.INVOKEVIRTUAL && (call.name.equals("cancel") && call.desc.equals("()V")
                    || call.name.equals("setReturnValue") && call.desc.equals("(Ljava/lang/Object;)V")),
                    "Only cancel/setReturnValue are supported", handler);
            final Frame<SourceValue> frame = frames[i];
            require(frame != null, "Unreachable callback operation", handler);
            final SourceValue receiver = frame.getStack(frame.getStackSize() - Type.getArgumentTypes(call.desc).length - 1);
            require(receiver.insns.size() == 1, "Callback receiver must be a direct load", handler);
            final AbstractInsnNode load = receiver.insns.iterator().next();
            require(load instanceof VarInsnNode && load.getOpcode() == Opcodes.ALOAD
                    && ((VarInsnNode) load).var == callbackSlot, "Unexpected callback receiver", handler);
            receivers.add(load);
        }
        require(loads.equals(receivers), "Callback cannot escape or be inspected", handler);
        return loads;
    }

    private static void inlineCall(final MethodNode target, final MethodInsnNode call,
                                   final MethodNode handler, final Set<AbstractInsnNode> callbackLoads) {
        require(!target.name.startsWith("<"), "Constructor/clinit HEAD is not supported", handler);
        final AbstractInsnNode callbackArg = previous(call);
        AbstractInsnNode allocationStart = null;
        AbstractInsnNode allocationEnd = null;
        int callbackVar = -1;
        if (callbackArg instanceof VarInsnNode && callbackArg.getOpcode() == Opcodes.ALOAD) {
            callbackVar = ((VarInsnNode) callbackArg).var;
            for (AbstractInsnNode insn = callbackArg.getPrevious(); insn != null; insn = insn.getPrevious()) {
                if (insn instanceof VarInsnNode && insn.getOpcode() == Opcodes.ASTORE && ((VarInsnNode) insn).var == callbackVar) {
                    allocationEnd = previous(insn);
                    break;
                }
            }
        } else if (callbackArg instanceof MethodInsnNode) {
            allocationEnd = callbackArg;
        } else {
            require(callbackArg != null && callbackArg.getOpcode() == Opcodes.ACONST_NULL && callbackLoads.isEmpty(),
                    "Unexpected callback argument", handler);
        }
        if (allocationEnd != null) {
            require(allocationEnd instanceof MethodInsnNode, "Missing callback constructor", handler);
            final MethodInsnNode ctor = (MethodInsnNode) allocationEnd;
            require(ctor.getOpcode() == Opcodes.INVOKESPECIAL && isCallback(ctor.owner)
                    && ctor.name.equals("<init>") && ctor.desc.equals("(Ljava/lang/String;Z)V"), "Unexpected callback constructor", handler);
            final AbstractInsnNode cancellable = previous(ctor);
            final AbstractInsnNode id = previous(cancellable);
            final AbstractInsnNode dup = previous(id);
            allocationStart = previous(dup);
            require(cancellable != null && (cancellable.getOpcode() == Opcodes.ICONST_0 || cancellable.getOpcode() == Opcodes.ICONST_1)
                    && id instanceof LdcInsnNode && dup != null && dup.getOpcode() == Opcodes.DUP
                    && allocationStart instanceof TypeInsnNode && allocationStart.getOpcode() == Opcodes.NEW
                    && ((TypeInsnNode) allocationStart).desc.equals(ctor.owner), "Unexpected callback allocation", handler);
        } else {
            require(callbackLoads.isEmpty(), "Missing callback allocation", handler);
        }

        LabelNode continueTarget = null;
        final AbstractInsnNode wrapperStart = call.getNext();
        if (!callbackLoads.isEmpty()) {
            final AbstractInsnNode load = next(call);
            final AbstractInsnNode test = next(load);
            final AbstractInsnNode branch = next(test);
            require(load instanceof VarInsnNode && load.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) load).var == callbackVar
                    && test instanceof MethodInsnNode && isCallback(((MethodInsnNode) test).owner)
                    && ((MethodInsnNode) test).name.equals("isCancelled")
                    && branch instanceof JumpInsnNode && branch.getOpcode() == Opcodes.IFEQ, "Unexpected cancellation test", handler);
            continueTarget = ((JumpInsnNode) branch).label;
            // Validate the generated return wrapper before replacing any instructions.
            final List<Integer> opcodes = new ArrayList<>();
            for (AbstractInsnNode insn = branch.getNext(); insn != continueTarget; insn = insn == null ? null : insn.getNext()) {
                require(insn != null, "Missing cancellation continuation", handler);
                if (insn.getOpcode() >= 0) opcodes.add(insn.getOpcode());
            }
            final Type ret = Type.getReturnType(target.desc);
            require(ret.equals(Type.VOID_TYPE) ? opcodes.equals(java.util.Arrays.asList(Opcodes.RETURN))
                    : opcodes.equals(java.util.Arrays.asList(Opcodes.ALOAD, Opcodes.INVOKEVIRTUAL, ret.getOpcode(Opcodes.IRETURN)))
                    || ret.getSort() >= Type.ARRAY && opcodes.equals(java.util.Arrays.asList(Opcodes.ALOAD, Opcodes.INVOKEVIRTUAL,
                    Opcodes.CHECKCAST, Opcodes.ARETURN)), "Unexpected cancellation return", handler);
        }

        final int base = target.maxLocals;
        final int cancelled = base + handler.maxLocals;
        final int returned = cancelled + 1;
        final InsnList body = new InsnList();
        // Preserve pass-by-value: handler assignments must not change target arguments.
        body.add(new InsnNode(Opcodes.POP)); // null CallbackInfo template argument
        final Type[] args = Type.getArgumentTypes(handler.desc);
        int slot = (handler.access & Opcodes.ACC_STATIC) == 0 ? 1 : 0;
        for (int i = 0; i < args.length - 1; i++) slot += args[i].getSize();
        for (int i = args.length - 2; i >= 0; i--) {
            slot -= args[i].getSize();
            body.add(new VarInsnNode(args[i].getOpcode(Opcodes.ISTORE), base + slot));
        }
        if ((handler.access & Opcodes.ACC_STATIC) == 0) body.add(new VarInsnNode(Opcodes.ASTORE, base));
        body.add(new InsnNode(Opcodes.ICONST_0));
        body.add(new VarInsnNode(Opcodes.ISTORE, cancelled));
        body.add(new InsnNode(Opcodes.ACONST_NULL));
        body.add(new VarInsnNode(Opcodes.ASTORE, returned));
        final Map<LabelNode, LabelNode> labels = new HashMap<>();
        for (final AbstractInsnNode insn : handler.instructions.toArray()) {
            if (insn instanceof LabelNode) labels.put((LabelNode) insn, new LabelNode());
        }
        final LabelNode finished = new LabelNode();
        for (final AbstractInsnNode insn : handler.instructions.toArray()) {
            if (insn instanceof FrameNode || insn instanceof LineNumberNode || callbackLoads.contains(insn)) continue;
            if (insn.getOpcode() == Opcodes.RETURN) {
                body.add(new JumpInsnNode(Opcodes.GOTO, finished));
            } else if (insn instanceof MethodInsnNode && isCallback(((MethodInsnNode) insn).owner)) {
                if (((MethodInsnNode) insn).name.equals("setReturnValue")) body.add(new VarInsnNode(Opcodes.ASTORE, returned));
                body.add(new InsnNode(Opcodes.ICONST_1));
                body.add(new VarInsnNode(Opcodes.ISTORE, cancelled));
            } else {
                final AbstractInsnNode clone = insn.clone(labels);
                if (clone instanceof VarInsnNode) ((VarInsnNode) clone).var += base;
                if (clone instanceof IincInsnNode) ((IincInsnNode) clone).var += base;
                body.add(clone);
            }
        }
        body.add(finished);
        final List<TryCatchBlockNode> catches = new ArrayList<>();
        for (final TryCatchBlockNode block : handler.tryCatchBlocks) {
            catches.add(new TryCatchBlockNode(labels.get(block.start), labels.get(block.end), labels.get(block.handler), block.type));
        }
        target.tryCatchBlocks.addAll(0, catches);
        target.maxLocals = returned + 1;
        target.maxStack = Math.max(target.maxStack, handler.maxStack + 2);
        if (allocationStart != null) {
            target.instructions.insertBefore(allocationStart, new InsnNode(Opcodes.ACONST_NULL));
            remove(target.instructions, allocationStart, allocationEnd.getNext());
        }
        target.instructions.insertBefore(call, body);
        target.instructions.remove(call);
        if (continueTarget != null) {
            final InsnList check = new InsnList();
            check.add(new VarInsnNode(Opcodes.ILOAD, cancelled));
            check.add(new JumpInsnNode(Opcodes.IFEQ, continueTarget));
            returnValue(check, Type.getReturnType(target.desc), returned);
            target.instructions.insertBefore(wrapperStart, check);
            remove(target.instructions, wrapperStart, continueTarget);
        }
    }

    private static void returnValue(final InsnList code, final Type type, final int returned) {
        if (type.equals(Type.VOID_TYPE)) {
            code.add(new InsnNode(Opcodes.RETURN));
            return;
        }
        code.add(new VarInsnNode(Opcodes.ALOAD, returned));
        if (type.getSort() >= Type.ARRAY) {
            code.add(new TypeInsnNode(Opcodes.CHECKCAST, type.getInternalName()));
        } else {
            // CallbackInfoReturnable's primitive accessors return zero for null.
            final LabelNode present = new LabelNode();
            final LabelNode ready = new LabelNode();
            code.add(new InsnNode(Opcodes.DUP));
            code.add(new JumpInsnNode(Opcodes.IFNONNULL, present));
            code.add(new InsnNode(Opcodes.POP));
            code.add(new InsnNode(type.getSort() == Type.LONG ? Opcodes.LCONST_0 : type.getSort() == Type.DOUBLE ? Opcodes.DCONST_0
                    : type.getSort() == Type.FLOAT ? Opcodes.FCONST_0 : Opcodes.ICONST_0));
            code.add(new JumpInsnNode(Opcodes.GOTO, ready));
            code.add(present);
            final String[] wrappers = {null, "Boolean", "Character", "Byte", "Short", "Integer", "Float", "Long", "Double"};
            final String wrapper = "java/lang/" + wrappers[type.getSort()];
            code.add(new TypeInsnNode(Opcodes.CHECKCAST, wrapper));
            code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, wrapper, type.getClassName() + "Value", "()" + type.getDescriptor(), false));
            code.add(ready);
        }
        code.add(new InsnNode(type.getOpcode(Opcodes.IRETURN)));
    }

    private static void remove(final InsnList instructions, final AbstractInsnNode first, final AbstractInsnNode exclusiveEnd) {
        for (AbstractInsnNode insn = first; insn != exclusiveEnd;) {
            final AbstractInsnNode next = insn.getNext();
            instructions.remove(insn);
            insn = next;
        }
    }

    private static AbstractInsnNode previous(final AbstractInsnNode node) {
        AbstractInsnNode insn = node == null ? null : node.getPrevious();
        while (insn != null && insn.getOpcode() < 0) insn = insn.getPrevious();
        return insn;
    }

    private static AbstractInsnNode next(final AbstractInsnNode node) {
        AbstractInsnNode insn = node == null ? null : node.getNext();
        while (insn != null && insn.getOpcode() < 0) insn = insn.getNext();
        return insn;
    }

    private static boolean isCallback(final String owner) {
        return CI.equals(owner) || CIR.equals(owner);
    }

    private static AnnotationNode annotation(final List<AnnotationNode> annotations, final String descriptor) {
        if (annotations != null) for (final AnnotationNode annotation : annotations) if (annotation.desc.equals(descriptor)) return annotation;
        return null;
    }

    private static Object value(final AnnotationNode annotation, final String key) {
        if (annotation != null && annotation.values != null) {
            for (int i = 0; i < annotation.values.size(); i += 2) if (annotation.values.get(i).equals(key)) return annotation.values.get(i + 1);
        }
        return null;
    }

    private static void require(final boolean condition, final String message, final MethodNode handler) {
        if (!condition) throw new IllegalStateException(message + ": @InlineHead " + handler.name + handler.desc);
    }
}
