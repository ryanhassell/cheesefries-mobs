package org.realisticworldgen.fabric.fauna;

/** Shared timing for the left and right contacts in a chimpanzee's phrase. */
public final class DrumPattern {
    private DrumPattern() {}
    public static int stroke(int tick) {
        return switch(tick) {
            case 9,21,37 -> 1;
            case 14,31,42 -> -1;
            default -> 0;
        };
    }
}
