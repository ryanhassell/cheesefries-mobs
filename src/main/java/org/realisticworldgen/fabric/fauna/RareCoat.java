package org.realisticworldgen.fabric.fauna;

import java.util.UUID;

/** A visual roll for species with a documented rare form. The lower 62 UUID bits are random
 * on naturally created mobs. Both clients and server already know this stable identity.
 * A change of age, world reload or a new observer never rolls a second time. */
public final class RareCoat {
    public static final int ODDS=1000;
    private RareCoat() {}

    private static long roll(UUID uuid) {
        return (uuid.getLeastSignificantBits()&0x3fff_ffff_ffff_ffffL)%ODDS;
    }
    public static boolean present(UUID uuid) {
        return roll(uuid)==0;
    }

    /** A lodge gives the body a fresh ID. Keep the stored coat without reusing a past resident's ID. */
    public static UUID forRelease(UUID fresh,boolean rare) {
        long roll=roll(fresh);
        if((roll==0)==rare) return fresh;
        // Change only the roll within this group of 1000, preserving the UUID version and variant.
        return new UUID(fresh.getMostSignificantBits(),fresh.getLeastSignificantBits()+(rare?-roll:1));
    }
}
