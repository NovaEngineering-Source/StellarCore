package github.kasuminova.stellarcore.client.animation;

import software.bernie.geckolib3.core.keyframe.AnimationPointQueue;
import software.bernie.geckolib3.core.keyframe.BoneAnimationQueue;
import software.bernie.geckolib3.core.processor.IBone;
import software.bernie.geckolib3.core.snapshot.DirtyTracker;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** SauriaLib uses GeckoLib's mod ID and packages but adds an opacity channel. */
final class SauriaLibCompat {
    private static final MethodHandle NEW_TRACKER;
    private static final MethodHandle SET_OPACITY_CHANGED;
    private static final MethodHandle OPACITY_QUEUE;

    static {
        final MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        MethodHandle constructor = null;
        MethodHandle setter = null;
        MethodHandle getter = null;
        try {
            constructor = lookup.findConstructor(DirtyTracker.class, MethodType.methodType(void.class,
                    boolean.class, boolean.class, boolean.class, boolean.class, IBone.class));
            setter = lookup.findSetter(DirtyTracker.class, "hasOpacityChanged", boolean.class);
            getter = lookup.findGetter(BoneAnimationQueue.class, "opacityQueue", AnimationPointQueue.class);
        } catch (NoSuchMethodException geckoLib) {
            // Original GeckoLib uses three flags and has no opacity queue.
        } catch (ReflectiveOperationException failure) {
            throw new ExceptionInInitializerError(failure);
        }
        NEW_TRACKER = constructor;
        SET_OPACITY_CHANGED = setter;
        OPACITY_QUEUE = getter;
    }

    private SauriaLibCompat() {
    }

    static boolean hasOpacity() {
        return OPACITY_QUEUE != null;
    }

    static DirtyTracker newTracker(final IBone bone) {
        if (NEW_TRACKER == null) return new DirtyTracker(false, false, false, bone);
        try {
            return (DirtyTracker) NEW_TRACKER.invokeExact(false, false, false, false, bone);
        } catch (Throwable failure) {
            throw accessFailure(failure);
        }
    }

    static void resetOpacity(final DirtyTracker tracker) {
        if (SET_OPACITY_CHANGED == null) return;
        try {
            SET_OPACITY_CHANGED.invokeExact(tracker, false);
        } catch (Throwable failure) {
            throw accessFailure(failure);
        }
    }

    static AnimationPointQueue opacityQueue(final BoneAnimationQueue queue) {
        if (OPACITY_QUEUE == null) return null;
        try {
            return (AnimationPointQueue) OPACITY_QUEUE.invokeExact(queue);
        } catch (Throwable failure) {
            throw accessFailure(failure);
        }
    }

    private static IllegalStateException accessFailure(final Throwable failure) {
        if (failure instanceof Error) throw (Error) failure;
        if (failure instanceof RuntimeException) throw (RuntimeException) failure;
        return new IllegalStateException("Unable to access SauriaLib animation state", failure);
    }
}
