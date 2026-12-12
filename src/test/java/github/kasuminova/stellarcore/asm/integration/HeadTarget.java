package github.kasuminova.stellarcore.asm.integration;

public class HeadTarget {
    public static boolean enabled;
    public static int calls;
    public static int effects;

    public String value(final long amount, final double factor) {
        calls++;
        return "original";
    }

    public void tick(final boolean cancel) {
        calls++;
    }
}
