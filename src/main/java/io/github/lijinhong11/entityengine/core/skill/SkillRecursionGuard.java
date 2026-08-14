package io.github.lijinhong11.entityengine.core.skill;

/** Synchronous cross-engine recursion guard shared by both integration directions. */
public final class SkillRecursionGuard {
    public static final int MAX_DEPTH = 16;
    private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);

    private SkillRecursionGuard() { }

    public static boolean enter() {
        int depth = DEPTH.get();
        if (depth >= MAX_DEPTH) return false;
        DEPTH.set(depth + 1);
        return true;
    }

    public static void exit() {
        int depth = DEPTH.get() - 1;
        if (depth <= 0) DEPTH.remove();
        else DEPTH.set(depth);
    }

    public static int depth() { return DEPTH.get(); }
}
